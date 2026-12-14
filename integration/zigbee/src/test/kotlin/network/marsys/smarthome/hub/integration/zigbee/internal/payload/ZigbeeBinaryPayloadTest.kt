package network.marsys.smarthome.hub.integration.zigbee.internal.payload

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.payloadFor

val ZigbeeBinaryPayloadTest by testSuite(
    name = "Zigbee binary payload tests",
) {
    test(name = "Creating a payload for true should use the value on") {
        val capability = binary()

        expectThat(capability.payloadFor(value = true))
            .isEqualTo(
                buildJsonObject {
                    put("state", "ON")
                },
            )
    }

    test(name = "Creating a payload for false should use the value off") {
        val capability = binary()

        expectThat(capability.payloadFor(value = false))
            .isEqualTo(
                buildJsonObject {
                    put("state", "OFF")
                },
            )
    }

    (0..7).forEach { access ->
        test(name = "Access $access should determine whether a payload can be created") {
            val capability = binary(access = access)

            val expected = when (access) {
                2, 3, 6, 7 -> buildJsonObject {
                    put("state", "ON")
                }

                else -> null
            }

            expectThat(capability.payloadFor(value = true))
                .isEqualTo(expected)
        }
    }

    test(name = "Creating a payload should support custom binary values") {
        val capability = binary(
            name = "child_lock",
            property = "child_lock",
            valueOn = JsonPrimitive("LOCK"),
            valueOff = JsonPrimitive("UNLOCK"),
        )

        expectThat(capability.payloadFor(value = true))
            .isEqualTo(
                buildJsonObject {
                    put("child_lock", "LOCK")
                },
            )

        expectThat(capability.payloadFor(value = false))
            .isEqualTo(
                buildJsonObject {
                    put("child_lock", "UNLOCK")
                },
            )
    }

    test(name = "Creating a payload should preserve boolean values") {
        val capability = binary(
            name = "enabled",
            property = "enabled",
            valueOn = JsonPrimitive(true),
            valueOff = JsonPrimitive(false),
        )

        expectThat(capability.payloadFor(value = true))
            .isEqualTo(
                buildJsonObject {
                    put("enabled", true)
                },
            )

        expectThat(capability.payloadFor(value = false))
            .isEqualTo(
                buildJsonObject {
                    put("enabled", false)
                },
            )
    }

    test(name = "Creating a payload should preserve numeric values") {
        val capability = binary(
            valueOn = JsonPrimitive(1),
            valueOff = JsonPrimitive(0),
        )

        expectThat(capability.payloadFor(value = true))
            .isEqualTo(
                buildJsonObject {
                    put("state", 1)
                },
            )

        expectThat(capability.payloadFor(value = false))
            .isEqualTo(
                buildJsonObject {
                    put("state", 0)
                },
            )
    }

    test(name = "Creating a payload should use the property instead of the name") {
        val capability = binary(
            name = "state",
            property = "state_l1",
        )

        expectThat(capability.payloadFor(value = true))
            .isEqualTo(
                buildJsonObject {
                    put("state_l1", "ON")
                },
            )
    }

    test(name = "Creating a payload should not use the toggle value") {
        val capability = binary(
            valueToggle = JsonPrimitive("TOGGLE"),
        )

        expectThat(capability.payloadFor(value = true))
            .isEqualTo(
                buildJsonObject {
                    put("state", "ON")
                },
            )

        expectThat(capability.payloadFor(value = false))
            .isEqualTo(
                buildJsonObject {
                    put("state", "OFF")
                },
            )
    }
}

private fun binary(
    access: Int = 7,
    name: String = "state",
    property: String = name,
    valueOn: JsonPrimitive = JsonPrimitive("ON"),
    valueOff: JsonPrimitive = JsonPrimitive("OFF"),
    valueToggle: JsonPrimitive? = null,
): GenericZigbeeDeviceCapability.Binary =
    GenericZigbeeDeviceCapability.Binary(
        access = ZigbeeCapabilityAccess(access),
        name = name,
        property = property,
        valueOn = valueOn,
        valueOff = valueOff,
        valueToggle = valueToggle,
    )
