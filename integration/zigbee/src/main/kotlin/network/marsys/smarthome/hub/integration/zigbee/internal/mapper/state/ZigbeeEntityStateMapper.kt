package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState

internal interface ZigbeeEntityStateMapper<S : Entity.State> {
    fun capabilities(device: ZigbeeDevice, state: ZigbeeDeviceState): List<Capability<*, *>>
    fun map(device: ZigbeeDevice, state: ZigbeeDeviceState): S?
}
