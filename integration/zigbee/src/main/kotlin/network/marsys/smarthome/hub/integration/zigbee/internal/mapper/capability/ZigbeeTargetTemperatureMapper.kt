package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.unit.Dimension
import network.marsys.smarthome.domain.unit.Quantity
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeTargetTemperatureMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Numeric, TargetTemperature> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Numeric,
        state: ZigbeeDeviceState,
    ): TargetTemperature? {
        val range = capability.range
            ?: return null

        val current = capability.resolve(state = state)
            ?: return null

        val formatted = current.celsius.takeIf { it in range }
            ?: return null

        return TargetTemperature(
            current = formatted,
            control = capability.access.control,
            configuration = TargetTemperature.Configuration(
                range = range,
            ),
        )
    }

    private val GenericZigbeeDeviceCapability.Numeric.range: ClosedRange<Quantity<Dimension.Temperature>>? get() {
        if (unit != "°C") {
            return null
        }

        val min = valueMin?.takeIf { it.isFinite() }
        val max = valueMax?.takeIf { it.isFinite() }

        return when {
            min != null && max != null && min < max ->
                min.celsius..max.celsius

            else -> null
        }
    }
}
