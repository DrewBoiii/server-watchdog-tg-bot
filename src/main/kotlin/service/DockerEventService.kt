@file:OptIn(InternalCoroutinesApi::class)

package org.example.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.serialization.json.Json
import mu.KLogging
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.IOException
import okio.use
import org.example.dto.DockerContainerEventDto
import org.example.service.DockerService.Companion.DEFAULT_BASE_URL

class DockerEventService(
    private val dockerEventHttpClient: OkHttpClient,
) {

    fun getContainerEvents(): Flow<DockerContainerEventDto> = flow {
        val request = Request.Builder()
            .url("""$DEFAULT_BASE_URL/events?filters={"type":["container"]}""")
            .build()

        val call = dockerEventHttpClient.newCall(request)

        val disposableHandle = currentCoroutineContext().job.invokeOnCompletion(
            onCancelling = true,
            invokeImmediately = true,
        ) { cause ->
            if (cause != null) {
                // метод readUtf8Line() блокирует поток до момента пока не вычитает перенос строки
                call.cancel()
            }
        }

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Docker API responded with code: ${response.code}")
                }

                val source = response.body.source()

                while (true) {
                    currentCoroutineContext().ensureActive()

                    val rawEventLine = source.readUtf8Line()
                        ?: throw IOException("Docker API responded without success")

                    if (rawEventLine.isNotBlank()) {
                        try {
                            val event = Json.decodeFromString<DockerContainerEventDto>(rawEventLine)
                            emit(event)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logger.error(e) { "Error while parsing Docker event: $rawEventLine" }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw e
        } finally {
            disposableHandle.dispose()
            call.cancel()
        }

    }.flowOn(Dispatchers.IO)

    companion object : KLogging()
}