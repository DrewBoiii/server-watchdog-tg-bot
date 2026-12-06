package org.example.alert

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext
import mu.KLogging
import okio.IOException
import org.example.service.DockerContainerEventProcessor
import org.example.service.DockerEventService
import kotlin.time.Duration.Companion.milliseconds

class DockerContainerEventAlert(
    private val dockerEventService: DockerEventService,
    private val dockerContainerEventProcessor: DockerContainerEventProcessor,
) : MonitoringAlert {

    override suspend fun run() = withContext(Dispatchers.IO) {
        logger.info { "Starting Docker events monitoring alert..." }

        dockerEventService.getContainerEvents()
            .retryWhen { cause, attempt ->
                when (cause) {
                    is CancellationException -> false

                    is IOException -> {
                        val retryDelayInMillis = minOf((attempt + 1L) * 1_000L, MAX_RETRY_DELAY)
                        logger.warn(cause) {
                            "Docker events stream failed; reconnecting in ${retryDelayInMillis}ms, attempt ${attempt + 1}"
                        }
                        delay(retryDelayInMillis.milliseconds)
                        true
                    }

                    else -> false
                }
            }
            .collect { containerEvent ->
                dockerContainerEventProcessor.process(containerEvent)
                delay(MESSAGE_SENDING_DELAY.milliseconds)
            }
    }

    companion object : KLogging() {
        const val MAX_RETRY_DELAY = 30_000L
        const val MESSAGE_SENDING_DELAY = 1000
    }
}