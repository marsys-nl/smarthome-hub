package network.marsys.smarthome.hub.integration.zigbee.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.payloadFor
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.resolve

val EnumZigbeeDeviceCapabilityTest by testSuite(
    name = "Enum Zigbee device capability tests",
) {
    val capability = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(7),
        name = "system_mode",
        property = "system_mode",
        values = listOf(
            "off",
            "heat",
            "auto",
        ),
    )

    testSuite(
        name = "Resolving values",
    ) {
        capability.values.forEach { value ->
            test(name = "Resolving a supported value $value should return the value") {
                val state = mapOf(
                    "system_mode" to JsonPrimitive(value),
                )

                expectThat(capability.resolve(state))
                    .isEqualTo(value)
            }
        }

        test(name = "Resolving an unsupported value should preserve the value") {
            val state = mapOf(
                "system_mode" to JsonPrimitive("cool"),
            )

            expectThat(capability.resolve(state))
                .isEqualTo("cool")
        }

        test(name = "Resolving a missing value should return null") {
            expectThat(capability.resolve(emptyMap()))
                .isNull()
        }

        test(name = "Resolving a null value should return null") {
            val state = mapOf(
                "system_mode" to JsonNull,
            )

            expectThat(capability.resolve(state))
                .isNull()
        }

        test(name = "Resolving a numeric value should return null") {
            val state = mapOf(
                "system_mode" to JsonPrimitive(1),
            )

            expectThat(capability.resolve(state))
                .isNull()
        }

        test(name = "Resolving a boolean value should return null") {
            val state = mapOf(
                "system_mode" to JsonPrimitive(true),
            )

            expectThat(capability.resolve(state))
                .isNull()
        }

        test(name = "Resolving a composite value should return null") {
            val state = mapOf(
                "system_mode" to buildJsonObject {
                    put("value", JsonPrimitive("heat"))
                },
            )

            expectThat(capability.resolve(state))
                .isNull()
        }

        test(name = "Resolving a value should use the property instead of the name") {
            val capability = capability.copy(
                property = "system_mode_left",
            )

            val state = mapOf(
                "system_mode" to JsonPrimitive("off"),
                "system_mode_left" to JsonPrimitive("heat"),
            )

            expectThat(capability.resolve(state))
                .isEqualTo("heat")
        }
    }

    testSuite(
        name = "Creating payloads",
    ) {
        capability.values.forEach { value ->
            test(name = "Creating a payload for supported value $value should return a payload") {
                expectThat(capability.payloadFor(value))
                    .isEqualTo(
                        buildJsonObject {
                            put("system_mode", JsonPrimitive(value))
                        },
                    )
            }
        }

        test(name = "Creating a payload for an unsupported value should return null") {
            expectThat(capability.payloadFor("cool"))
                .isNull()
        }

        test(name = "Creating a payload for a non-settable capability should return null") {
            val capability = capability.copy(
                access = ZigbeeCapabilityAccess(5),
            )

            expectThat(capability.payloadFor("heat"))
                .isNull()
        }

        test(name = "Creating a payload without supported values should return null") {
            val capability = capability.copy(
                values = emptyList(),
            )

            expectThat(capability.payloadFor("heat"))
                .isNull()
        }

        test(name = "Creating a payload should use the property instead of the name") {
            val capability = capability.copy(
                property = "system_mode_left",
            )

            expectThat(capability.payloadFor("heat"))
                .isEqualTo(
                    buildJsonObject {
                        put("system_mode_left", JsonPrimitive("heat"))
                    },
                )
        }
    }
}
