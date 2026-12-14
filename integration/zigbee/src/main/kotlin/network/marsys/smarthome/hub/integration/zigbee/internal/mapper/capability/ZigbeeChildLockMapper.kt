package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

internal object ZigbeeChildLockMapper : ZigbeeCapabilityMapper<GenericZigbeeDeviceCapability.Binary, ChildLock> {
    override fun map(
        capability: GenericZigbeeDeviceCapability.Binary,
        state: ZigbeeDeviceState,
    ): ChildLock? {
        val current = capability.resolve(state = state)
            ?: return null

        return ChildLock(
            current = current,
            control = capability.access.control,
        )
    }
}
