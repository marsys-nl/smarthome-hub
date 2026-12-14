package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeMeasureTemperatureMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Numeric, MeasureTemperature> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Numeric,
        state: ZigbeeDeviceState,
    ): MeasureTemperature? {
        val current = capability.resolve(state = state)
            ?: return null

        val formatted = when (capability.unit) {
            "°C" -> current.celsius
            else -> return null
        }

        return MeasureTemperature(current = formatted)
    }
}
