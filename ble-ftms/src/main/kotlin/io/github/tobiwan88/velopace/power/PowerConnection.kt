package io.github.tobiwan88.velopace.power

import java.io.IOException
import kotlinx.coroutines.flow.Flow

interface PowerConnection : AutoCloseable {
    /** Never completes; throws [IOException] when the link is lost. */
    val measurements: Flow<ByteArray>
}
