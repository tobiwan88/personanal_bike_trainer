package io.github.tobiwan88.velopace.gatt

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Reads get no answer until the test gives one. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GattClientTest {
    private val range = readable(0x2AD8)
    private val otherRange = readable(0x2AD6)
    private val controlPoint = BluetoothGattCharacteristic(
        bluetoothUuid(0x2AD9),
        BluetoothGattCharacteristic.PROPERTY_WRITE,
        BluetoothGattCharacteristic.PERMISSION_WRITE,
    )
    private lateinit var gatt: BluetoothGatt
    private lateinit var callback: BluetoothGattCallback

    @Test
    fun `a failed read leaves the connection open`() = runTest {
        val client = connect()

        val read = async { runCatching { client.read(range) } }
        runCurrent()
        answer(range, byteArrayOf(), BluetoothGatt.GATT_FAILURE)

        assertIs<BluetoothException>(read.await().exceptionOrNull())
        client.write(controlPoint, byteArrayOf(0))
    }

    @Test
    fun `a late answer to an abandoned read completes nothing else`() = runTest {
        val client = connect()
        assertNull(withTimeoutOrNull(1.seconds) { client.read(range) })
        answer(range, byteArrayOf(1))

        val next = async { client.read(otherRange) }
        runCurrent()
        assertFalse(next.isCompleted)
        answer(otherRange, byteArrayOf(2))

        assertContentEquals(byteArrayOf(2), next.await())
    }

    private fun answer(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int = BluetoothGatt.GATT_SUCCESS,
    ) = callback.onCharacteristicRead(gatt, characteristic, value, status)

    private suspend fun TestScope.connect(): GattClient {
        val context = RuntimeEnvironment.getApplication()
        val device = context.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice("00:11:22:33:44:55")
        val client = async { GattClient.connect(context, device, emptySet()) }
        runCurrent()
        gatt = shadowOf(device).bluetoothGatts.single()
        val service = BluetoothGattService(FITNESS_MACHINE_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        listOf(range, otherRange, controlPoint).forEach(service::addCharacteristic)
        shadowOf(gatt).addDiscoverableService(service)
        callback = shadowOf(gatt).gattCallback
        callback.onConnectionStateChange(gatt, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_CONNECTED)
        return client.await()
    }

    private fun readable(shortUuid: Int) = BluetoothGattCharacteristic(
        bluetoothUuid(shortUuid),
        BluetoothGattCharacteristic.PROPERTY_READ,
        BluetoothGattCharacteristic.PERMISSION_READ,
    )
}
