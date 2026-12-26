package io.github.tobiwan88.biketrainer.gatt

import io.github.tobiwan88.biketrainer.domain.Explained
import io.github.tobiwan88.biketrainer.domain.Problem
import java.io.IOException

class BluetoothException(
    message: String,
    override val problem: Problem = Problem.BLUETOOTH_FAILED,
    override val detail: Any? = null,
) : IOException(message), Explained
