package org.example.factory

import org.example.alert.DockerContainerEventAlert
import org.example.alert.DockerContainerStatsAlert
import org.example.alert.MonitoringAlert
import org.example.alert.SshLoginAlert
import org.example.config.ApplicationConfig
import org.example.sender.MessageSender
import org.example.service.DockerContainerEventProcessor
import org.example.service.DockerEventService
import org.example.service.DockerService

class MonitoringAlertFactory(
    private val config: ApplicationConfig,
    private val alertChatId: Long,
    private val messageSender: MessageSender,
    private val dockerService: DockerService,
    private val dockerEventService: DockerEventService,
) {

    private val alerts = listOf(
        SshLoginAlert(
            config.system.sshAuthLogFilePath,
            alertChatId,
            messageSender
        ),
        DockerContainerStatsAlert(
            alertChatId,
            messageSender,
            dockerService,
            config.alert
        ),
        DockerContainerEventAlert(
            alertProperties = config.alert,
            dockerEventService = dockerEventService,
            dockerContainerEventProcessor = DockerContainerEventProcessor(
                alertChatId = alertChatId,
                messageSender = messageSender,
            )
        )
    )

    fun createMonitoringAlerts(): List<MonitoringAlert> = alerts

}