package io.github.tobiwan88.velopace.ftms

import java.io.IOException
import kotlinx.coroutines.flow.Flow

interface FtmsTransport {
    suspend fun connect(): FtmsConnection
}

interface FtmsConnection : AutoCloseable {
    /** Never completes; throws [IOException] when the link is lost. */
    val indoorBikeData: Flow<ByteArray>

    /** Raw Supported Power Range value, or null if the trainer does not offer it. */
    suspend fun readSupportedPowerRange(): ByteArray?

    /** Raw Supported Inclination Range value, or null if the trainer does not offer it. */
    suspend fun readSupportedInclinationRange(): ByteArray? = null

    /** Writes to the control point and returns the matching response indication. */
    suspend fun requestControlPoint(request: ByteArray): ByteArray
}

class FtmsException(message: String) : IOException(message)
