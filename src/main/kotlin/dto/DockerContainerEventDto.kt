package org.example.dto

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

@Serializable
@JsonIgnoreUnknownKeys
@OptIn(ExperimentalSerializationApi::class)
data class DockerContainerEventDto(
    @SerialName("Type") val type: String? = null,
    @SerialName("Action") val action: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("Actor") val actor: DockerContainerEventActorDto? = null,
    @SerialName("time") val time: Long? = null,
    @SerialName("timeNano") val timeNano: Long? = null,
)

@Serializable
@JsonIgnoreUnknownKeys
@OptIn(ExperimentalSerializationApi::class)
data class DockerContainerEventActorDto(
    @SerialName("ID") val id: String? = null,
    @SerialName("Attributes") val attributes: Map<String, String>? = null,
)

enum class DockerContainerEventAction(val value: String) {
    CREATE("create"),
    START("start"),
    STOP("stop"),
    RESTART("restart"),
    UPDATE("update"),
    OOM("oom"),
    DIE("die"),
    KILL("kill"),
    RENAME("rename"),
    PAUSE("pause"),
    UNPAUSE("unpause"),
}