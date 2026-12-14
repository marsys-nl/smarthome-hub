package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action

import kotlinx.serialization.json.JsonObject
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.unit.Dimension
import network.marsys.smarthome.domain.unit.Fraction
import network.marsys.smarthome.domain.unit.Quantity
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.denormalize
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.payloadFor
import network.marsys.smarthome.hub.integration.zigbee.internal.find
import kotlin.math.roundToInt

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

            is Brightness.SetBrightness ->
                light.brightness(value = action.brightness)

            else -> null
        }
    }

    private fun CompositeZigbeeDeviceCapability.onOff(value: Boolean): JsonObject? {
        val capability = find<GenericZigbeeDeviceCapability.Binary> { it.name == "state" }
            ?: return null

        return capability.payloadFor(value = value)
    }

    private fun CompositeZigbeeDeviceCapability.brightness(value: Quantity<Dimension.Ratio>): JsonObject? {
        val capability = find<GenericZigbeeDeviceCapability.Numeric> { it.name == "brightness" }
            ?: return null

        val denormalized = capability.denormalize(value = (value into Fraction).value)
            ?: return null

        return capability.payloadFor(value = denormalized.roundToInt())
    }
}
