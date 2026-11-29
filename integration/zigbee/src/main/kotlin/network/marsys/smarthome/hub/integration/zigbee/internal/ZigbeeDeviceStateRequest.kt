package network.marsys.smarthome.hub.integration.zigbee.internal

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.hub.integration.zigbee.api.AddressableZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState

internal fun ZigbeeDevice.stateRequestPayload(
    previous: ZigbeeDevice? = null,
): JsonObject? {
    val currentProperties = requestableProperties()
    val previousProperties = previous
        ?.requestableProperties()
        .orEmpty()

    if ((currentProperties - previousProperties).isEmpty()) {
        return null
    }

    return buildJsonObject {
        currentProperties.forEach { property ->
            put(property, "")
        }
    }
}

internal fun ZigbeeDevice.requestableProperties(): Set<String> {
    if (disabled || !supported || interviewState != ZigbeeInterviewState.SUCCESSFUL) {
        return emptySet()
    }

    return readableProperties()
}

internal fun ZigbeeDevice.readableProperties(): Set<String> =
    definition?.exposes
        .orEmpty()
        .readableProperties()

internal fun Iterable<ZigbeeDeviceCapability>.readableProperties(): Set<String> =
    flatMap { it.readableProperties() }.toSet()

private fun ZigbeeDeviceCapability.readableProperties(): List<String> =
    when (this) {
        is AddressableZigbeeDeviceCapability ->
            if (access.get) {
                listOf(property)
            } else {
                emptyList()
            }

        is CompositeZigbeeDeviceCapability ->
            readableProperties()
    }

private fun CompositeZigbeeDeviceCapability.readableProperties(): List<String> {
    val property = property

    if (property != null) {
        val access = access
            ?: return emptyList()

        return if (access.get) {
            listOf(property)
        } else {
            emptyList()
        }
    }

    if (type == "composite") {
        return emptyList()
    }

    return features.flatMap {
        it.readableProperties()
    }
}
