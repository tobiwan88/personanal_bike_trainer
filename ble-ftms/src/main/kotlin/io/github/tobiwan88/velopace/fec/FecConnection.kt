package io.github.tobiwan88.velopace.fec

import java.io.IOException
import kotlinx.coroutines.flow.Flow

interface FecConnection : AutoCloseable {
    /** What the trainer notifies. Never completes; throws [IOException] when the link is lost. */
    val messages: Flow<ByteArray>

    suspend fun write(message: ByteArray)
}
