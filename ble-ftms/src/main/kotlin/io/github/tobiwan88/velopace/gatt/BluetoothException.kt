package io.github.tobiwan88.velopace.gatt

import io.github.tobiwan88.velopace.domain.Explained
import io.github.tobiwan88.velopace.domain.Problem
import java.io.IOException

class BluetoothException(
    message: String,
    override val problem: Problem = Problem.BLUETOOTH_FAILED,
    override val detail: Any? = null,
) : IOException(message), Explained
