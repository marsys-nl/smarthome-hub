package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.specific

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeCapabilityMapper

internal object ZigbeeThermostatOnOffMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Enum, OnOff> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Enum,
        state: ZigbeeDeviceState,
    ): OnOff? {
        val current = when (capability.resolve(state)) {
            "off" -> false
            "heat", "auto" -> true
            else -> return null
        }

        return OnOff(
            current = current,
            control = when {
                capability.access.set ->
                    Capability.Control.Controllable

                else ->
                    Capability.Control.ReadOnly
            },
        )
    }
}
