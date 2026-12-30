package network.marsys.smarthome.hub.integration.shelly.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ShellyDevice(
    @SerialName("id")
    val id: String,
    @SerialName("mac")
    val mac: String,
    @SerialName("ip")
    val ip: String? = null,
    @SerialName("model")
    val model: String? = null,
    @SerialName("mode")
    val mode: String? = null,
)
