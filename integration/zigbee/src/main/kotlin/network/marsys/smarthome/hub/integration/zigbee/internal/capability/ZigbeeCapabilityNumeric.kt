package network.marsys.smarthome.hub.integration.zigbee.internal.capability

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState

internal fun GenericZigbeeDeviceCapability.Numeric.resolve(
    state: ZigbeeDeviceState,
): Double? {
    val value = state[property] as? JsonPrimitive
        ?: return null

    if (value.isString) {
        return null
    }

    return value.doubleOrNull
        ?.takeIf { it.isFinite() }
}

internal fun GenericZigbeeDeviceCapability.Numeric.normalize(
    value: Double,
): Double? {
    val min = valueMin ?: return null
    val max = valueMax ?: return null

    if (!min.isFinite() || !max.isFinite() || !value.isFinite()) {
        return null
    }

    if (max <= min || value !in min..max) {
        return null
    }

    val range = max - min

    if (!range.isFinite()) {
        return null
    }

    return (value - min) / range
}

internal fun GenericZigbeeDeviceCapability.Numeric.denormalize(value: Double): Double? {
    if (!value.isFinite() || value !in 0.0..1.0) {
        return null
    }

    val min = valueMin ?: return null
    val max = valueMax ?: return null

    if (!min.isFinite() || !max.isFinite() || min >= max) {
        return null
    }

    val range = max - min

    if (!range.isFinite()) {
        return null
    }

    return min + (value * range)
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
