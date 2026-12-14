package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeWindowDetectionMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Binary, WindowDetection> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Binary,
        state: ZigbeeDeviceState,
    ): WindowDetection? {
        val current = capability.resolve(state = state)
            ?: return null

        return WindowDetection(
            current = current,
            control = capability.access.control,
        )
    }
}
