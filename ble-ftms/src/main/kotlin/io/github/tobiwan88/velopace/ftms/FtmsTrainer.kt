package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.gatt.ReconnectBackoff
import io.github.tobiwan88.velopace.trainer.RemoteTrainer

fun FtmsTrainer(transport: FtmsTransport, backoff: ReconnectBackoff = ReconnectBackoff()) =
    RemoteTrainer({ FtmsSession(transport.connect()) }, backoff)
