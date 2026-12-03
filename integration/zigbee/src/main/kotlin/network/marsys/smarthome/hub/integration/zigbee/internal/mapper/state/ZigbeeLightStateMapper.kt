package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state

import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.feature
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeBrightnessMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeOnOffMapper

internal object ZigbeeLightStateMapper : ZigbeeEntityStateMapper<Light.State.Known> {
    override fun capabilities(device: ZigbeeDevice, state: ZigbeeDeviceState): List<Capability<*, *>> {
        val capabilities = read(device, state)
            ?: return emptyList()

        return listOfNotNull(
            capabilities.onOff,
            capabilities.brightness,
        )
    }

    override fun map(device: ZigbeeDevice, state: ZigbeeDeviceState): Light.State.Known? {
        val capabilities = read(device, state)
            ?: return null

        return Light.State.Known(
            onOff = required(capabilities.onOff ?: return null),
            brightness = optional(capabilities.brightness),
        )
    }

    private fun read(
        device: ZigbeeDevice,
        state: ZigbeeDeviceState,
    ): Capabilities? {
        val definition = device.definition
            ?: return null

        val light = definition.exposes
            .filterIsInstance<CompositeZigbeeDeviceCapability>()
            .singleOrNull { it.type == "light" }
            ?: return null

        val onOff = light.feature(
            mapper = ZigbeeOnOffMapper,
            state = state,
            predicate = { it.name == "state" },
        )

        val brightness = light.feature(
            mapper = ZigbeeBrightnessMapper,
            state = state,
            predicate = { it.name == "brightness" },
        )

        return Capabilities(
            onOff = onOff,
            brightness = brightness,
        )
    }

    private data class Capabilities(
        val onOff: OnOff?,
        val brightness: Brightness?,
    )
}
