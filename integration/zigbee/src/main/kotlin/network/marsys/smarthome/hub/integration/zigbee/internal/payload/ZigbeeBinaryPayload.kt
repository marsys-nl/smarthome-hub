package network.marsys.smarthome.hub.integration.zigbee.internal.payload

import kotlinx.serialization.json.JsonObject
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
