package network.marsys.smarthome.hub.integration.zigbee.internal.payload

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability

internal fun GenericZigbeeDeviceCapability.Binary.payloadFor(value: Boolean): JsonObject? {
    if (!access.set) {
        return null
    }

    return buildJsonObject {
        put(
            key = property,
            element = when (value) {
                true -> valueOn
                false -> valueOff
            },
        )
    }
}

internal fun GenericZigbeeDeviceCapability.Numeric.payloadFor(value: Number): JsonObject? {
    if (!access.set) {
        return null
    }

    val numeric = value.toDouble()
    if (!numeric.isFinite()) {
        return null
    }

    if (valueMin?.let { numeric < it } == true) {
        return null
    }

    if (valueMax?.let { numeric > it } == true) {
        return null
    }

    return buildJsonObject {
        put(
            key = property,
            element = JsonPrimitive(value),
        )
    }
}
