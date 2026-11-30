package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceDefinition
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState
import network.marsys.smarthome.hub.integration.zigbee.helper.brightness
import network.marsys.smarthome.hub.integration.zigbee.helper.onOff

val ZigbeeLightActionMapperTest by testSuite(
    name = "Zigbee light action mapper tests",
) {
    val identifier = EntityIdentifier("light.kitchen")

    test(name = "Mapping an on action should produce an on payload") {
        val device = light()

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = action,
            ),
        ).isEqualTo(
            buildJsonObject {
                put("state", "ON")
            },
        )
    }

    test(name = "Mapping an off action should produce an off payload") {
        val device = light()

        val action = OnOff.Toggle.Off(
            entity = identifier,
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = action,
            ),
        ).isEqualTo(
            buildJsonObject {
                put("state", "OFF")
            },
        )
    }

    test(name = "Mapping an action for a device without a definition should return null") {
        val device = light(
            definition = null,
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.On(entity = identifier),
            ),
        ).isNull()
    }

    test(name = "Mapping an action for a device without a light expose should return null") {
        val device = light(
            exposes = listOf(),
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.On(entity = identifier),
            ),
        ).isNull()
    }

    test(name = "Mapping an action without a state feature should return null") {
        val device = light(
            features = listOf(brightness),
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.On(entity = identifier),
            ),
        ).isNull()
    }

    test(name = "Mapping an action for a non-writable state feature should return null") {
        val device = light(
            features = listOf(
                onOff.copy(access = ZigbeeCapabilityAccess(5)),
                brightness,
            ),
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.On(entity = identifier),
            ),
        ).isNull()
    }

    test(name = "Mapping an unsupported action should return null") {
        val device = light()

        val action = TargetTemperature.SetTargetTemperature(
            entity = identifier,
            temperature = 22.0.celsius,
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = action,
            ),
        ).isNull()
    }

    test(name = "Mapping an action should use the property defined by the device") {
        val device = light(
            features = listOf(
                onOff.copy(
                    property = "state_l1",
                ),
                brightness,
            ),
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.On(entity = identifier),
            ),
        ).isEqualTo(
            buildJsonObject {
                put("state_l1", "ON")
            },
        )
    }

    test(name = "Mapping an action should use the binary values defined by the device") {
        val device = light(
            features = listOf(
                onOff.copy(
                    valueOn = JsonPrimitive(true),
                    valueOff = JsonPrimitive(false),
                ),
                brightness,
            ),
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.On(entity = identifier),
            ),
        ).isEqualTo(
            buildJsonObject {
                put("state", true)
            },
        )

        expectThat(
            subject = ZigbeeLightActionMapper.map(
                device = device,
                action = OnOff.Toggle.Off(entity = identifier),
            ),
        ).isEqualTo(
            buildJsonObject {
                put("state", false)
            },
        )
    }

    testSuite(
        name = "Mapping brightness actions",
    ) {
        listOf(
            0.percent to 0,
            10.percent to 25,
            25.percent to 64,
            50.percent to 127,
            75.percent to 191,
            90.percent to 229,
            100.percent to 254,
        ).forEach { (percentage, expected) ->
            test(name = "Mapping brightness $percentage percent should produce $expected") {
                val device = light()

                val action = Brightness.SetBrightness(
                    entity = identifier,
                    brightness = percentage,
                )

                expectThat(
                    ZigbeeLightActionMapper.map(
                        device = device,
                        action = action,
                    ),
                ).isEqualTo(
                    buildJsonObject {
                        put("brightness", expected)
                    },
                )
            }
        }

        test(name = "Mapping a brightness action without a brightness feature should return null") {
            val device = light(
                features = listOf(onOff),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isNull()
        }

        test(name = "Mapping a brightness action for a non-writable brightness feature should return null") {
            val device = light(
                features = listOf(
                    brightness.copy(access = ZigbeeCapabilityAccess(5)),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isNull()
        }

        test(name = "Mapping a brightness action should use the property defined by the device") {
            val device = light(
                features = listOf(
                    brightness.copy(property = "brightness_l1"),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness_l1", 127)
                },
            )
        }

        test(name = "Mapping a brightness action should respect the device specific range") {
            val device = light(
                features = listOf(
                    brightness.copy(
                        valueMin = 10.0,
                        valueMax = 110.0,
                    ),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 60)
                },
            )
        }

        test(name = "Mapping a brightness action with an invalid range should return null") {
            val device = light(
                features = listOf(
                    brightness.copy(
                        valueMin = 254.0,
                        valueMax = 0.0,
                    ),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isNull()
        }

        test(name = "Mapping a brightness action without a minimum should return null") {
            val device = light(
                features = listOf(
                    brightness.copy(valueMin = null),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isNull()
        }

        test(name = "Mapping a brightness action without a maximum should return null") {
            val device = light(
                features = listOf(
                    brightness.copy(valueMax = null),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.0.percent,
            )

            expectThat(
                ZigbeeLightActionMapper.map(
                    device = device,
                    action = action,
                ),
            ).isNull()
        }
    }
}

internal fun device(
    ieeeAddress: String = "0x943469fffeb3c843",
    friendlyName: String = "test-device",
    state: ZigbeeInterviewState = ZigbeeInterviewState.SUCCESSFUL,
    exposes: List<ZigbeeDeviceCapability> = emptyList(),
    definition: ZigbeeDeviceDefinition? = ZigbeeDeviceDefinition(
        model = "TEST",
        vendor = "Test vendor",
        description = "Test device",
        exposes = exposes,
    ),
): ZigbeeDevice = ZigbeeDevice(
    ieeeAddress = ieeeAddress,
    friendlyName = friendlyName,
    disabled = false,
    supported = true,
    description = null,
    definition = definition,
    interviewState = state,
)

internal fun light(
    features: List<ZigbeeDeviceCapability> =
        listOf(onOff, brightness),
    exposes: List<ZigbeeDeviceCapability> =
        listOf(
            CompositeZigbeeDeviceCapability(
                type = "light",
                features = features,
            ),
        ),
    definition: ZigbeeDeviceDefinition? = ZigbeeDeviceDefinition(
        model = "TEST",
        vendor = "Test vendor",
        description = "Test device",
        exposes = exposes,
    ),
): ZigbeeDevice = device(
    exposes = exposes,
    definition = definition,
)
