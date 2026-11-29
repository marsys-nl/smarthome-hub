package network.marsys.smarthome.hub.integration.zigbee.api

import kotlinx.serialization.Serializable

@JvmInline
@Serializable
internal value class ZigbeeCapabilityAccess(val value: Int) {
    val state: Boolean
        get() = value and STATE != 0

    val get: Boolean
        get() = value and GET != 0

    val set: Boolean
        get() = value and SET != 0

    private companion object {
        const val STATE = 0b001
        const val SET = 0b010
        const val GET = 0b100
    }
}
