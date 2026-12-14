package network.marsys.smarthome.hub.integration.zigbee.internal.payload

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.payloadFor

val ZigbeeNumericPayloadTest by testSuite(
    name = "Zigbee numeric payload tests",
) {
    testSuite(
        name = "Creating numeric capability payloads",
    ) {
        test(name = "Creating a numeric payload should preserve an integer value") {
            val capability = numeric()

            expectThat(
                subject = capability.payloadFor(value = 191),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 191)
                },
            )
        }

        test(name = "Creating a numeric payload should preserve a decimal value") {
            val capability = numeric()

            expectThat(
                subject = capability.payloadFor(value = 20.5),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 20.5)
                },
            )
        }

        test(name = "Creating a numeric payload should use the property instead of the name") {
            val capability = numeric(
                property = "brightness_l1",
            )

            expectThat(
                subject = capability.payloadFor(value = 127),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness_l1", 127)
                },
            )
        }

        (0..7).forEach { access ->
            test(name = "Access $access should determine whether a numeric payload can be created") {
                val capability = numeric(access = access)

                val expected = when (access) {
                    2, 3, 6, 7 -> buildJsonObject {
                        put("brightness", 127)
                    }

                    else -> null
                }

                expectThat(subject = capability.payloadFor(value = 127))
                    .isEqualTo(expected)
            }
        }

        listOf(
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
        ).forEach { value ->
            test(name = "Creating a payload for non-finite value $value should return null") {
                expectThat(numeric().payloadFor(value = value))
                    .isNull()
            }
        }

        test(name = "Creating a payload below the minimum should return null") {
            expectThat(numeric().payloadFor(value = -1))
                .isNull()
        }

        test(name = "Creating a payload above the maximum should return null") {
            expectThat(numeric().payloadFor(value = 255))
                .isNull()
        }

        test(name = "Creating a payload for the minimum should be supported") {
            expectThat(
                subject = numeric().payloadFor(value = 0),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 0)
                },
            )
        }

        test(name = "Creating a payload for the maximum should be supported") {
            expectThat(
                subject = numeric().payloadFor(value = 254),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 254)
                },
            )
        }

        test(name = "Creating a payload without a minimum should be supported") {
            expectThat(
                subject = numeric(valueMin = null).payloadFor(value = 127),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 127)
                },
            )
        }

        test(name = "Creating a payload without a maximum should be supported") {
            expectThat(
                subject = numeric(valueMax = null).payloadFor(value = 127),
            ).isEqualTo(
                buildJsonObject {
                    put("brightness", 127)
                },
            )
        }
    }
}

private fun numeric(
    access: Int = 7,
    name: String = "brightness",
    property: String = name,
    valueMin: Double? = 0.0,
    valueMax: Double? = 254.0,
    valueStep: Double? = null,
    unit: String? = null,
): GenericZigbeeDeviceCapability.Numeric =
    GenericZigbeeDeviceCapability.Numeric(
        access = ZigbeeCapabilityAccess(access),
        name = name,
        property = property,
        valueMin = valueMin,
        valueMax = valueMax,
        valueStep = valueStep,
        unit = unit,
    )
