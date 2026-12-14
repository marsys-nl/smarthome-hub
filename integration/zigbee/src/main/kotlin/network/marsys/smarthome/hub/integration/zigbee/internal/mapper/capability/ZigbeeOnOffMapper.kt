package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeOnOffMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Binary, OnOff> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Binary,
        state: ZigbeeDeviceState,
    ): OnOff? {
        val current = capability.resolve(state = state)
            ?: return null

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
