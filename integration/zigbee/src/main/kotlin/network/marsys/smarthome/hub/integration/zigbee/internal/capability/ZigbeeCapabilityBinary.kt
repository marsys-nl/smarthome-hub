package network.marsys.smarthome.hub.integration.zigbee.internal.capability

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState

internal fun GenericZigbeeDeviceCapability.Binary.resolve(
    state: ZigbeeDeviceState,
): Boolean? =
    when (state[property]) {
        valueOn -> true
        valueOff -> false
        else -> null
    }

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
