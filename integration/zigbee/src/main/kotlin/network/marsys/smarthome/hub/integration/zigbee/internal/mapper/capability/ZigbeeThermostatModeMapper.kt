package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeThermostatModeMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Enum, ThermostatMode> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Enum,
        state: ZigbeeDeviceState,
    ): ThermostatMode? =
        when (capability.resolve(state)) {
            "off", "heat", "auto" ->
                ThermostatMode(
                    current = ThermostatMode.Mode.Heat,
                    control = Control.ReadOnly,
                    configuration = ThermostatMode.Configuration(
                        supported = setOf(ThermostatMode.Mode.Heat),
                    ),
                )

            else -> null
        }
}
