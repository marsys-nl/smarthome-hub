package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeThermostatStatusMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Enum, ThermostatStatus> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Enum,
        state: ZigbeeDeviceState,
    ): ThermostatStatus? {
        val status = when (capability.resolve(state)) {
            "idle" -> ThermostatStatus.Status.Idle
            "heat" -> ThermostatStatus.Status.Heating
            else -> return null
        }

        return ThermostatStatus(
            current = status,
            control = Control.ReadOnly,
        )
    }
}
