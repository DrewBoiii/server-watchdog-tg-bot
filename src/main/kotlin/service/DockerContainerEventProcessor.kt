package org.example.service

import kotlinx.coroutines.CancellationException
import mu.KLogging
import org.example.dto.DockerContainerEventAction
import org.example.dto.DockerContainerEventDto
import org.example.sender.MessageSender

class DockerContainerEventProcessor(
    private val alertChatId: Long,
    private val messageSender: MessageSender,
) {

    suspend fun process(container: DockerContainerEventDto) {
        logger.info { "Processing event: ${container.action}" }

        val containerName = container.actor?.attributes?.get(CONTAINER_NAME_ATTRIBUTE)
            ?: container.actor?.id
            ?: "unknown-container"

        try {
            val eventName = container.action?.let { action ->
                DockerContainerEventAction.entries.first { entry -> entry.value == action }
            }

            if (eventName != null) {
                val message = buildMessage(eventName.value, containerName)
                messageSender.sendMessage(alertChatId, message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(e) { "Error while parsing Docker event: ${container.action}" }
        }
    }

    private fun buildMessage(eventName: String, containerName: String): String =
        "Detected event $eventName for container $containerName"

    companion object : KLogging() {
        const val CONTAINER_NAME_ATTRIBUTE = "name"
    }
}