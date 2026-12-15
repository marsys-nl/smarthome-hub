package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.helper.brightness
import network.marsys.smarthome.hub.integration.zigbee.helper.lightDevice
import network.marsys.smarthome.hub.integration.zigbee.helper.onOff

val ZigbeeLightStateMapperTest by testSuite(
    name = "Zigbee light state mapper tests",
) {
    test(name = "Mapping a dimmable light should return a known state") {
        val state = mapOf(
            "state" to JsonPrimitive("ON"),
            "brightness" to JsonPrimitive(127),
        )

        expectThat(ZigbeeLightStateMapper.map(lightDevice(), state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(Brightness(current = 50.0.percent)),
                ),
            )
    }

    test(name = "Mapping a switched off light should preserve its brightness") {
        val state = mapOf(
            "state" to JsonPrimitive("OFF"),
            "brightness" to JsonPrimitive(127),
        )

        expectThat(ZigbeeLightStateMapper.map(lightDevice(), state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = false)),
                    brightness = optional(
                        Brightness(current = 50.0.percent),
                    ),
                ),
            )
    }

    test(name = "Mapping a non-dimmable light should return unsupported brightness") {
        val device = lightDevice(
            features = listOf(onOff),
        )

        val state = mapOf(
            "state" to JsonPrimitive("ON"),
        )

        expectThat(ZigbeeLightStateMapper.map(device, state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(null),
                ),
            )
    }

    test(name = "Mapping a dimmable light without brightness should return unsupported brightness") {
        val state = mapOf(
            "state" to JsonPrimitive("ON"),
        )

        expectThat(ZigbeeLightStateMapper.map(lightDevice(), state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(null),
                ),
            )
    }

    test(name = "Mapping a light with an invalid brightness should return unsupported brightness") {
        val state = mapOf(
            "state" to JsonPrimitive("ON"),
            "brightness" to JsonPrimitive(255),
        )

        expectThat(ZigbeeLightStateMapper.map(lightDevice(), state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(null),
                ),
            )
    }

    test(name = "Mapping a light without an on-off value should return null") {
        val state = mapOf(
            "brightness" to JsonPrimitive(127),
        )

        expectThat(ZigbeeLightStateMapper.map(lightDevice(), state))
            .isNull()
    }

    test(name = "Mapping a light without an on-off feature should return null") {
        val device = lightDevice(
            features = listOf(brightness),
        )

        val state = mapOf(
            "state" to JsonPrimitive("ON"),
            "brightness" to JsonPrimitive(127),
        )

        expectThat(ZigbeeLightStateMapper.map(device, state))
            .isNull()
    }

    test(name = "Mapping a light with an invalid on-off value should return null") {
        val state = mapOf(
            "state" to JsonPrimitive("INVALID"),
        )

        expectThat(ZigbeeLightStateMapper.map(lightDevice(), state))
            .isNull()
    }

    test(name = "Mapping a device without a definition should return null") {
        val device = lightDevice().copy(definition = null)

        expectThat(ZigbeeLightStateMapper.map(device, emptyMap()))
            .isNull()
    }

    test(name = "Mapping a device without a light expose should return null") {
        val device = lightDevice(
            exposes = listOf(brightness),
        )

        expectThat(ZigbeeLightStateMapper.map(device, emptyMap()))
            .isNull()
    }

    test(name = "Mapping a device with multiple light exposes should return null") {
        val expose = CompositeZigbeeDeviceCapability(
            type = "light",
            features = listOf(onOff),
        )

        val device = lightDevice(
            exposes = listOf(expose, expose.copy()),
        )

        val state = mapOf(
            "state" to JsonPrimitive("ON"),
        )

        expectThat(ZigbeeLightStateMapper.map(device, state))
            .isNull()
    }

    test(name = "Mapping a light should use the configured feature properties") {
        val device = lightDevice(
            features = listOf(
                onOff.copy(property = "state_left"),
                brightness.copy(property = "brightness_left"),
            ),
        )

        val state = mapOf(
            "state" to JsonPrimitive("OFF"),
            "brightness" to JsonPrimitive(0),
            "state_left" to JsonPrimitive("ON"),
            "brightness_left" to JsonPrimitive(127),
        )

        expectThat(ZigbeeLightStateMapper.map(device, state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(
                        Brightness(current = 50.0.percent),
                    ),
                ),
            )
    }

    test(name = "Mapping a light with additional exposes should ignore unrelated exposes") {
        val device = lightDevice(
            exposes = listOf(
                brightness.copy(
                    name = "power",
                    property = "power",
                ),
                CompositeZigbeeDeviceCapability(
                    type = "switch",
                    features = listOf(onOff),
                ),
                CompositeZigbeeDeviceCapability(
                    type = "light",
                    features = listOf(onOff, brightness),
                ),
            ),
        )

        val state = mapOf(
            "state" to JsonPrimitive("ON"),
            "brightness" to JsonPrimitive(127),
            "power" to JsonPrimitive(12.5),
        )

        expectThat(ZigbeeLightStateMapper.map(device, state))
            .isEqualTo(
                Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(
                        Brightness(current = 50.0.percent),
                    ),
                ),
            )
    }

    test(name = "Mapping a device with an empty list of exposes should return null") {
        val device = lightDevice(
            exposes = emptyList(),
        )

        expectThat(ZigbeeLightStateMapper.map(device, emptyMap()))
            .isNull()
    }

    test(name = "Mapping a device with an unrelated composite expose should return null") {
        val device = lightDevice(
            exposes = listOf(
                CompositeZigbeeDeviceCapability(
                    type = "switch",
                    features = listOf(onOff),
                ),
            ),
        )

        val state = mapOf(
            "state" to JsonPrimitive("ON"),
        )

        expectThat(ZigbeeLightStateMapper.map(device, state))
            .isNull()
    }

    testSuite(
        name = "Capability observation",
    ) {
        val device = lightDevice()

        test(name = "All observed capabilities should be returned") {
            val state = mapOf(
                "state" to JsonPrimitive("ON"),
                "brightness" to JsonPrimitive(127),
            )

            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = state,
            )

            expectThat(capabilities)
                .containsExactly(
                    OnOff(current = true),
                    Brightness(current = 50.percent),
                )
        }

        test(name = "OnOff can be observed independently") {
            val state = mapOf(
                "state" to JsonPrimitive("OFF"),
            )

            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = state,
            )

            expectThat(capabilities)
                .containsExactly(
                    OnOff(current = false),
                )
        }

        test(name = "Brightness can be observed independently") {
            val state = mapOf(
                "brightness" to JsonPrimitive(127),
            )

            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = state,
            )

            expectThat(capabilities)
                .containsExactly(
                    Brightness(current = 50.percent),
                )
        }

        test(name = "No capabilities should be observed from an empty state") {
            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = emptyMap(),
            )

            expectThat(capabilities)
                .isEmpty()
        }

        test(name = "Unrelated state properties should not produce observations") {
            val state = mapOf(
                "linkquality" to JsonPrimitive(150),
            )

            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = state,
            )

            expectThat(capabilities)
                .isEmpty()
        }

        test(name = "An invalid OnOff value should not prevent brightness observation") {
            val state = mapOf(
                "state" to JsonPrimitive("INVALID"),
                "brightness" to JsonPrimitive(127),
            )

            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = state,
            )

            expectThat(capabilities)
                .containsExactly(
                    Brightness(current = 50.percent),
                )
        }

        test(name = "An invalid brightness value should not prevent OnOff observation") {
            val state = mapOf(
                "state" to JsonPrimitive("ON"),
                "brightness" to JsonPrimitive(255),
            )

            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device,
                state = state,
            )

            expectThat(capabilities)
                .containsExactly(
                    OnOff(current = true),
                )
        }

        test(name = "No capabilities should be observed without a device definition") {
            val capabilities = ZigbeeLightStateMapper.capabilities(
                device = device.copy(definition = null),
                state = mapOf(
                    "state" to JsonPrimitive("ON"),
                    "brightness" to JsonPrimitive(127),
                ),
            )

            expectThat(capabilities)
                .isEmpty()
        }
    }
}
