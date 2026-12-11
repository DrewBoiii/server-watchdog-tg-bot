package org.example.alert

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext
import mu.KLogging
import org.example.config.ApplicationConfig
import org.example.service.DockerContainerEventProcessor
import org.example.service.DockerEventService
import org.example.utils.chunked
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.toKotlinDuration

class DockerContainerEventAlert(
    private val alertProperties: ApplicationConfig.AlertProperties,
    private val dockerEventService: DockerEventService,
    private val dockerContainerEventProcessor: DockerContainerEventProcessor,
) : MonitoringAlert {

    override suspend fun run() = withContext(Dispatchers.IO) {
        logger.info { "Starting Docker events monitoring alert..." }

        dockerEventService.getContainerEvents()
            .retryWhen { cause, attempt ->
                when (cause) {
                    is CancellationException -> false

                    is Exception -> {
                        val retryDelayInMillis =
                            minOf((attempt + 1L) * 1_000L, alertProperties.eventsDockerConnectionMaxRetry.toMillis())
                        logger.warn(cause) {
                            "Docker events stream failed; reconnecting in ${retryDelayInMillis}ms, attempt ${attempt + 1}"
                        }
                        delay(retryDelayInMillis.milliseconds)
                        true
                    }

                    else -> false
                }
            }
            .chunked(alertProperties.eventsBatchWindowTime.toKotlinDuration())
            .collect { containerEvents ->
                dockerContainerEventProcessor.process(containerEvents)
            }
    }

    companion object : KLogging()
}