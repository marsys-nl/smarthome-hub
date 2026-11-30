package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action

import kotlinx.serialization.json.JsonObject
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.internal.find
import network.marsys.smarthome.hub.integration.zigbee.internal.payload.payloadFor

internal object ZigbeeLightActionMapper : ZigbeeEntityActionMapper {
    override fun map(device: ZigbeeDevice, action: Entity.Action): JsonObject? {
        val definition = device.definition
            ?: return null

        val light = definition.exposes
            .filterIsInstance<CompositeZigbeeDeviceCapability>()
            .singleOrNull { it.type == "light" }
            ?: return null

        return when (action) {
            is OnOff.Toggle.On, is OnOff.Toggle.Off ->
                light.onOff(value = action is OnOff.Toggle.On)

            else -> null
        }
    }

    private fun CompositeZigbeeDeviceCapability.onOff(value: Boolean): JsonObject? {
        val capability = find<GenericZigbeeDeviceCapability.Binary> { it.name == "state" }
            ?: return null

        return capability.payloadFor(value = value)
    }
}
