package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeScheduledModeMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Enum, ScheduledMode> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Enum,
        state: ZigbeeDeviceState,
    ): ScheduledMode? {
        if ("auto" !in capability.values) {
            return null
        }

        val current = when (capability.resolve(state)) {
            "auto" -> true
            "off", "heat" -> false
            else -> null
        }

        return current?.let {
            ScheduledMode(
                current = it,
                control = when {
                    capability.access.set ->
                        Capability.Control.Controllable

                    else ->
                        Capability.Control.ReadOnly
                },
            )
        }
    }
}
