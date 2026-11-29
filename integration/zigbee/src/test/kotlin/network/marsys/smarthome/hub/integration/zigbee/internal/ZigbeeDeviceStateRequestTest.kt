package network.marsys.smarthome.hub.integration.zigbee.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState

val ZigbeeDeviceStateRequestTest by testSuite(
    name = "Zigbee device state request tests",
) {
    (0..7).forEach { access ->
        test(name = "Access $access should determine whether a property is readable") {
            val capabilities = exposes(
                """
                {
                    "type": "numeric",
                    "name": "brightness",
                    "label": "Brightness",
                    "property": "brightness",
                    "access": $access
                }
                """.trimIndent(),
            )

            val expected = if (access in 4..7) {
                setOf("brightness")
            } else {
                emptySet()
            }

            expectThat(capabilities.readableProperties())
                .isEqualTo(expected)
        }
    }

    test(name = "Generic capabilities should expose readable properties") {
        val capabilities = exposes(
            """
            {
                "type": "enum",
                "name": "power_on_behavior",
                "label": "Power-on behavior",
                "property": "power_on_behavior",
                "access": 7,
                "values": ["off", "on", "previous"]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("power_on_behavior"))
    }

    test(name = "Specific exposes should expose their readable features") {
        val capabilities = exposes(
            """
            {
                "type": "light",
                "features": [
                    {
                        "type": "binary",
                        "name": "state",
                        "label": "State",
                        "property": "state",
                        "access": 7,
                        "value_on": "ON",
                        "value_off": "OFF"
                    },
                    {
                        "type": "numeric",
                        "name": "brightness",
                        "label": "Brightness",
                        "property": "brightness",
                        "access": 7
                    }
                ]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("state", "brightness"))
    }

    test(name = "Readable composite capabilities should expose their own property instead of nested properties") {
        val capabilities = exposes(
            """
            {
                "type": "composite",
                "name": "color_xy",
                "label": "Color xy",
                "property": "color",
                "access": 7,
                "features": [
                    {
                        "type": "numeric",
                        "name": "x",
                        "label": "X",
                        "property": "x",
                        "access": 7
                    },
                    {
                        "type": "numeric",
                        "name": "y",
                        "label": "Y",
                        "property": "y",
                        "access": 7
                    }
                ]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("color"))
    }

    test(name = "Receiving no exposes should return no readable properties") {
        expectThat(exposes().readableProperties())
            .isEqualTo(emptySet())
    }

    test(name = "Deserializing a generic capability without access should fail") {
        expectThrows<SerializationException> {
            exposes(
                """
                {
                    "type": "enum",
                    "name": "power_on_behavior",
                    "label": "Power-on behavior",
                    "property": "power_on_behavior"
                }
                """.trimIndent(),
            )
        }
    }

    test(name = "Deserializing a generic capability without a property should fail") {
        expectThrows<SerializationException> {
            exposes(
                """
                {
                    "type": "enum",
                    "name": "power_on_behavior",
                    "label": "Power-on behavior",
                    "access": 7
                }
                """.trimIndent(),
            )
        }
    }

    test(name = "Receiving duplicate properties should expose each readable property only once") {
        val capabilities = exposes(
            """
            {
                "type": "numeric",
                "name": "brightness",
                "label": "Brightness",
                "property": "brightness",
                "access": 7
            }
            """.trimIndent(),
            """
            {
                "type": "numeric",
                "name": "brightness",
                "label": "Brightness",
                "property": "brightness",
                "access": 5
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("brightness"))
    }

    test(name = "Receiving a capability with a different property and name should expose the property") {
        val capabilities = exposes(
            """
            {
                "type": "binary",
                "name": "state",
                "label": "State",
                "property": "state_l1",
                "access": 7,
                "value_on": "ON",
                "value_off": "OFF"
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("state_l1"))
    }

    test(name = "Receiving a non-readable composite should not expose its nested properties") {
        val capabilities = exposes(
            """
            {
                "type": "composite",
                "name": "color_xy",
                "label": "Color xy",
                "property": "color",
                "access": 2,
                "features": [
                    {
                        "type": "numeric",
                        "name": "x",
                        "label": "X",
                        "property": "x",
                        "access": 7
                    },
                    {
                        "type": "numeric",
                        "name": "y",
                        "label": "Y",
                        "property": "y",
                        "access": 7
                    }
                ]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(emptySet())
    }

    test(name = "Receiving a generic composite without a property should not expose its nested properties") {
        val capabilities = exposes(
            """
            {
                "type": "composite",
                "name": "color_xy",
                "label": "Color xy",
                "access": 7,
                "features": [
                    {
                        "type": "numeric",
                        "name": "x",
                        "label": "X",
                        "property": "x",
                        "access": 7
                    },
                    {
                        "type": "numeric",
                        "name": "y",
                        "label": "Y",
                        "property": "y",
                        "access": 7
                    }
                ]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(emptySet())
    }

    test(name = "Receiving a specific expose should only expose its readable features") {
        val capabilities = exposes(
            """
            {
                "type": "light",
                "features": [
                    {
                        "type": "binary",
                        "name": "state",
                        "label": "State",
                        "property": "state",
                        "access": 7,
                        "value_on": "ON",
                        "value_off": "OFF"
                    },
                    {
                        "type": "numeric",
                        "name": "brightness",
                        "label": "Brightness",
                        "property": "brightness",
                        "access": 3
                    }
                ]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("state"))
    }

    test(name = "Receiving a readable list capability should only expose its own property") {
        val capabilities = exposes(
            """
            {
                "type": "list",
                "name": "schedule",
                "label": "Schedule",
                "property": "schedule",
                "access": 7,
                "item_type": {
                    "type": "numeric",
                    "name": "temperature",
                    "label": "Temperature",
                    "property": "temperature",
                    "access": 7
                }
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEqualTo(setOf("schedule"))
    }

    test(name = "Receiving a device without a definition should return no readable properties") {
        expectThat(device(withDefinition = false).readableProperties())
            .isEqualTo(emptySet())
    }

    test(name = "Receiving a device with an empty definition should return no readable properties") {
        expectThat(device().readableProperties())
            .isEqualTo(emptySet())
    }

    test(name = "Receiving a device with readable capabilities should expose their properties") {
        val device = device(
            """
            {
                "type": "numeric",
                "name": "brightness",
                "label": "Brightness",
                "property": "brightness",
                "access": 7
            }
            """.trimIndent(),
            """
            {
                "type": "numeric",
                "name": "power",
                "label": "Power",
                "property": "power",
                "access": 5
            }
            """.trimIndent(),
        )

        expectThat(device.readableProperties())
            .isEqualTo(setOf("brightness", "power"))
    }

    test(name = "Creating a get payload for a device without a definition should return null") {
        val device = device(withDefinition = false)
        expectThat(device.stateRequestPayload())
            .isNull()
    }

    test(name = "Creating a get payload without readable properties should return null") {
        val device = device(
            """
            {
                "type": "numeric",
                "name": "linkquality",
                "label": "Link quality",
                "property": "linkquality",
                "access": 1
            }
            """.trimIndent(),
        )

        expectThat(device.stateRequestPayload())
            .isNull()
    }

    test(name = "Creating a get payload with a readable property should include that property") {
        val device = device(
            """
            {
                "type": "numeric",
                "name": "brightness",
                "label": "Brightness",
                "property": "brightness",
                "access": 7
            }
            """.trimIndent(),
        )

        expectThat(device.stateRequestPayload())
            .isEqualTo(
                buildJsonObject {
                    put("brightness", "")
                },
            )
    }

    test(name = "Creating a get payload should include all readable properties and exclude non-readable properties") {
        val device = device(
            """
            {
                "type": "light",
                "features": [
                    {
                        "type": "binary",
                        "name": "state",
                        "label": "State",
                        "property": "state",
                        "access": 7,
                        "value_on": "ON",
                        "value_off": "OFF"
                    },
                    {
                        "type": "numeric",
                        "name": "brightness",
                        "label": "Brightness",
                        "property": "brightness",
                        "access": 7
                    }
                ]
            }
            """.trimIndent(),
            """
            {
                "type": "numeric",
                "name": "power",
                "label": "Power",
                "property": "power",
                "access": 5
            }
            """.trimIndent(),
            """
            {
                "type": "numeric",
                "name": "linkquality",
                "label": "Link quality",
                "property": "linkquality",
                "access": 1
            }
            """.trimIndent(),
            """
            {
                "type": "enum",
                "name": "power_on_behavior",
                "label": "Power-on behavior",
                "property": "power_on_behavior",
                "access": 7,
                "values": ["off", "on", "previous"]
            }
            """.trimIndent(),
        )

        expectThat(device.stateRequestPayload())
            .isEqualTo(
                buildJsonObject {
                    put("state", "")
                    put("brightness", "")
                    put("power", "")
                    put("power_on_behavior", "")
                },
            )
    }

    test(name = "Receiving a composite with a property but without access should not expose readable properties") {
        val capabilities = exposes(
            """
            {
                "type": "composite",
                "name": "color_xy",
                "label": "Color xy",
                "property": "color",
                "features": [
                    {
                        "type": "numeric",
                        "name": "x",
                        "label": "X",
                        "property": "x",
                        "access": 7
                    },
                    {
                        "type": "numeric",
                        "name": "y",
                        "label": "Y",
                        "property": "y",
                        "access": 7
                    }
                ]
            }
            """.trimIndent(),
        )

        expectThat(capabilities.readableProperties())
            .isEmpty()
    }

    test(name = "A new device with readable properties should produce a state request payload") {
        val device = device(
            numeric(property = "brightness"),
        )

        expectThat(device.stateRequestPayload(previous = null))
            .isEqualTo(
                buildJsonObject {
                    put("brightness", "")
                },
            )
    }

    test(name = "A new device without readable properties should not produce a state request payload") {
        val device = device(
            numeric(property = "brightness", access = 3),
        )

        expectThat(device.stateRequestPayload(previous = null))
            .isNull()
    }
}

private val json = Json {
    ignoreUnknownKeys = true
}

private fun exposes(
    vararg capabilities: String,
): List<ZigbeeDeviceCapability> =
    json.decodeFromString(
        capabilities.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ",",
        ),
    )

private fun device(
    vararg capabilities: String,
    supported: Boolean = true,
    disabled: Boolean = false,
    state: ZigbeeInterviewState = ZigbeeInterviewState.SUCCESSFUL,
    withDefinition: Boolean = true,
): ZigbeeDevice {
    val definition = if (withDefinition) {
        """
        {
            "model": "ROB_200-011-0",
            "vendor": "ROBB",
            "description": "Zigbee AC phase-cut dimmer",
            "exposes": [
                ${capabilities.joinToString(separator = ",")}
            ]
        }
        """.trimIndent()
    } else {
        "null"
    }

    return json.decodeFromString<ZigbeeDevice>(
        """
        {
            "ieee_address": "0x943469fffeb3c843",
            "friendly_name": "light.kitchen",
            "supported": $supported,
            "disabled": $disabled,
            "interview_state": "${state.name}",
            "definition": $definition
        }
        """.trimIndent(),
    )
}

private fun numeric(
    property: String,
    access: Int = 7,
): String =
    """
    {
        "type": "numeric",
        "name": "$property",
        "label": "$property",
        "property": "$property",
        "access": $access
    }
    """.trimIndent()
