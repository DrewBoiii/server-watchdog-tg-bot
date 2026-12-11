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

        val message = getProcessContainerMessage(container) ?: return

        try {
            messageSender.sendMessage(alertChatId, message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(e) { "Error while processing Docker event: ${container.action}" }
        }
    }

    suspend fun process(containers: List<DockerContainerEventDto>) {
        val messageBuilder = StringBuilder("$ALERT_ICON Docker container events:\n")

        for (container in containers) {
            logger.info { "Processing event: ${container.action}" }

            val message = getProcessContainerMessage(container) ?: continue

            messageBuilder.appendLine(message)
        }

        try {
            messageSender.sendMessage(alertChatId, messageBuilder.toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(e) { "Error while processing Docker events" }
        }
    }

    private fun getProcessContainerMessage(container: DockerContainerEventDto): String? {
        val containerName = container.actor?.attributes?.get(CONTAINER_NAME_ATTRIBUTE)
            ?: container.actor?.id
            ?: "unknown-container"

        val eventName = container.action?.let { action ->
            DockerContainerEventAction.entries.firstOrNull { entry -> entry.value == action }
        }

        if (eventName != null) {
            return buildMessage(eventName.value, containerName)
        }

        return null
    }

    private fun buildMessage(eventName: String, containerName: String): String =
        " - detected event $eventName for container $containerName..."

    companion object : KLogging() {
        const val CONTAINER_NAME_ATTRIBUTE = "name"
        const val ALERT_ICON = "\uD83D\uDEA8"
    }
}