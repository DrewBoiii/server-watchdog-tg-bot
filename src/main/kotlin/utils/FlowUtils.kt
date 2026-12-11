package org.example.utils

import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@OptIn(DelicateCoroutinesApi::class)
fun <T> Flow<T>.chunked(timeout: Duration): Flow<List<T>> = channelFlow {
    val channel = Channel<T>(Channel.UNLIMITED)

    // В отдельной дочерней корутине читаем исходный Flow и складываем события в канал
    launch {
        try {
            collect { channel.send(it) }
        } finally {
            channel.close()
        }
    }

    while (!channel.isClosedForReceive) {
        // 1. Ждем первое событие без таймаута (не тратим CPU впустую)
        val first = channel.receiveCatching().getOrNull() ?: break
        val batch = mutableListOf(first)

        // 2. Как только первое пришло — засекаем время и добираем все остальные в течение timeout
        val deadline = System.currentTimeMillis() + timeout.inWholeMilliseconds
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break

            val next = withTimeoutOrNull(remaining.milliseconds) {
                channel.receiveCatching().getOrNull()
            } ?: break // Таймер вышел или канал закрылся

            batch.add(next)
        }

        // 3. Отдаем собранную пачку дальше по Flow
        send(batch)
    }
}