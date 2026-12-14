package network.marsys.smarthome.hub.integration.zigbee.internal.capability

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState

internal fun GenericZigbeeDeviceCapability.Enum.resolve(
    state: ZigbeeDeviceState,
): String? {
    val value = state[property] as? JsonPrimitive
        ?: return null

    if (!value.isString) {
        return null
    }

    return value.content
}

internal fun GenericZigbeeDeviceCapability.Enum.payloadFor(value: String): JsonObject? {
    if (!access.set || value !in values) {
        return null
    }

    return buildJsonObject {
        put(
            key = property,
            element = JsonPrimitive(value),
        )
    }
}
