package org.example

import kotlinx.coroutines.*
import org.example.alert.DockerContainerEventAlert
import org.example.alert.DockerContainerStatsAlert
import org.example.alert.SshLoginAlert
import org.example.config.Config
import org.example.dto.ALLOWED_USER_IDS_ENV_VARIABLE
import org.example.dto.BOT_TOKEN_ENV_VARIABLE
import org.example.factory.AuthLogParserFactory
import org.example.factory.DockerHttpClientFactory
import org.example.factory.MonitoringAlertFactory
import org.example.handler.impl.DefaultCommandMessageHandler
import org.example.sender.impl.DefaultMessageSender
import org.example.service.*
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun main() = runBlocking {
    val botScope = CoroutineScope(
        SupervisorJob() +
                Executors.newSingleThreadExecutor().asCoroutineDispatcher() +
                CoroutineExceptionHandler { _, e -> e.printStackTrace() }
    )

    val botsApplication = TelegramBotsLongPollingApplication()
    try {
        val botToken = getBotToken()
        val bot = initServerWatchdog(botToken, botScope)
        val botSession = botsApplication.registerBot(botToken, bot)

        Runtime.getRuntime().addShutdownHook(Thread {
            runBlocking {
                botScope.cancel()
                botSession.stop()
            }
        })

        println("Watchdog bot started...")
        awaitCancellation()
    } catch (e: Exception) {
        e.printStackTrace()
    } finally {
        botScope.cancel()
    }
}

fun getBotToken(): String =
    System.getenv(BOT_TOKEN_ENV_VARIABLE) ?: throw IllegalStateException("$BOT_TOKEN_ENV_VARIABLE is not set")

fun resolveAlertChatId(): Long {
    val allowedChatId = System.getenv(ALLOWED_USER_IDS_ENV_VARIABLE)
        ?.split(",")
        ?.mapNotNull { it.trim().toLongOrNull() }
        .orEmpty()

    return allowedChatId.firstOrNull()
        ?: throw IllegalStateException("Set at least one $ALLOWED_USER_IDS_ENV_VARIABLE")
}

fun initServerWatchdog(botToken: String, coroutineScope: CoroutineScope) = Config.config.let { config ->
    val messageSender = DefaultMessageSender(
        telegramClient = OkHttpTelegramClient(botToken),
    )

    val dockerHttpClient = DockerHttpClientFactory(config)
        .createHttpClient()

    val dockerService = DockerService(
        dockerHttpClient = dockerHttpClient,
    )

    val alertChatId = resolveAlertChatId()

    val dockerEventService = DockerEventService(
        dockerEventHttpClient = dockerHttpClient
            .newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build(),
    )

    MonitoringAlertFactory(config, alertChatId, messageSender, dockerService, dockerEventService)
        .createMonitoringAlerts()
        .forEach { monitoringAlert ->
            coroutineScope.launch { monitoringAlert.run() }
        }

    ServerWatchdog(
        messageSender = messageSender,
        commandMessageHandler = DefaultCommandMessageHandler(
            sshMessageService = SshMessageService(
                sshService = UbuntuSshService(
                    sshLogFile = File(config.system.sshAuthLogFilePath)
                ),
                authLogParsers = AuthLogParserFactory().createAuthLogParsers(),
            ),
            jvmMessageService = JvmMessageService(),
            systemMessageService = SystemMessageService(
                uptimeFile = File(config.system.uptimeFilePath),
                memoryInfoFile = File(config.system.ramInfoFilePath),
                loadAverageFile = File(config.system.loadAverageFilePath),
            ),
            dockerMessageService = DockerMessageService(
                dockerService = dockerService,
            ),
        ),
        coroutineScope = coroutineScope,
    )
}