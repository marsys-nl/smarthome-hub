package network.marsys.smarthome.hub.integration.zigbee.api

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.contains
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

val ZigbeeDeviceCapabilitySerializerTest by testSuite(
    name = "Zigbee device capability serializer tests",
) {
    val json = Json {
        ignoreUnknownKeys = true
    }

    test(name = "Deserializing a generic capability should return a generic capability") {
        val payload = """
            {
                "type": "binary",
                "access": 1,
                "name": "smoke",
                "label": "Smoke",
                "property": "smoke"
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(
            string = payload,
        )

        expectThat(capability)
            .isEqualTo(
                GenericZigbeeDeviceCapability.Binary(
                    access = ZigbeeCapabilityAccess(1),
                    name = "smoke",
                    label = "Smoke",
                    property = "smoke",
                ),
            )
    }

    test(name = "Deserializing a composed capability should return a composed capability") {
        val payload = """
            {
                "type": "light",
                "features": [
                    {
                        "type": "binary",
                        "access": 7,
                        "name": "state",
                        "property": "state",
                        "value_on": "ON",
                        "value_off": "OFF"
                    },
                    {
                        "type": "numeric",
                        "access": 7,
                        "name": "brightness",
                        "property": "brightness"
                    }
                ]
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(
            string = payload,
        )

        expectThat(capability)
            .isEqualTo(
                CompositeZigbeeDeviceCapability(
                    type = "light",
                    features = listOf(
                        GenericZigbeeDeviceCapability.Binary(
                            access = ZigbeeCapabilityAccess(7),
                            name = "state",
                            property = "state",
                            valueOn = JsonPrimitive("ON"),
                            valueOff = JsonPrimitive("OFF"),
                        ),
                        GenericZigbeeDeviceCapability.Numeric(
                            access = ZigbeeCapabilityAccess(7),
                            name = "brightness",
                            property = "brightness",
                        ),
                    ),
                ),
            )
    }

    test(name = "Deserializing a composed capability without features should not be assumed valid") {
        val payload = """
            {
                "type": "light"
            }
        """.trimIndent()

        expectThrows<SerializationException> {
            json.decodeFromString<ZigbeeDeviceCapability>(string = payload)
        }
    }

    test(name = "Deserializing a composed capability with an empty feature list should succeed") {
        val payload = """
            {
                "type": "light",
                "features": []
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(
            string = payload,
        )

        expectThat(capability)
            .isEqualTo(
                CompositeZigbeeDeviceCapability(
                    type = "light",
                    features = emptyList(),
                ),
            )
    }

    test(name = "Deserializing nested composed capabilities should succeed") {
        val payload = """
            {
                "type": "light",
                "features": [
                    {
                        "type": "composite",
                        "name": "color_xy",
                        "property": "color",
                        "features": [
                            {
                                "type": "numeric",
                                "name": "x",
                                "property": "x",
                                "access": 7
                            },
                            {
                                "type": "numeric",
                                "name": "y",
                                "property": "y",
                                "access": 7
                            }
                        ]
                    }
                ]
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(
            string = payload,
        )

        expectThat(capability)
            .isEqualTo(
                CompositeZigbeeDeviceCapability(
                    type = "light",
                    features = listOf(
                        CompositeZigbeeDeviceCapability(
                            type = "composite",
                            name = "color_xy",
                            property = "color",
                            features = listOf(
                                GenericZigbeeDeviceCapability.Numeric(
                                    name = "x",
                                    property = "x",
                                    access = ZigbeeCapabilityAccess(7),
                                ),
                                GenericZigbeeDeviceCapability.Numeric(
                                    name = "y",
                                    property = "y",
                                    access = ZigbeeCapabilityAccess(7),
                                ),
                            ),
                        ),
                    ),
                ),
            )
    }

    test(name = "Deserializing a list of mixed capabilities should succeed") {
        val payload = """
            [
                {
                    "type": "light",
                    "features": [
                        {
                            "type": "binary",
                            "name": "state",
                            "property": "state",
                            "access": 7
                        }
                    ]
                },
                {
                    "type": "numeric",
                    "name": "power",
                    "property": "power",
                    "access": 5,
                    "unit": "W"
                }
            ]
        """.trimIndent()

        val capabilities = json.decodeFromString<List<ZigbeeDeviceCapability>>(
            string = payload,
        )

        expectThat(capabilities)
            .contains(
                listOf(
                    CompositeZigbeeDeviceCapability(
                        type = "light",
                        features = listOf(
                            GenericZigbeeDeviceCapability.Binary(
                                name = "state",
                                property = "state",
                                access = ZigbeeCapabilityAccess(7),
                            ),
                        ),
                    ),
                    GenericZigbeeDeviceCapability.Numeric(
                        name = "power",
                        property = "power",
                        access = ZigbeeCapabilityAccess(5),
                        unit = "W",
                    ),
                ),
            )
    }

    test(name = "Deserializing an enum capability should preserve its supported values") {
        val source = """
            {
                "type": "enum",
                "access": 7,
                "name": "system_mode",
                "label": "System mode",
                "property": "system_mode",
                "values": [
                    "off",
                    "auto",
                    "heat"
                ]
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(source)

        expectThat(capability)
            .isA<GenericZigbeeDeviceCapability.Enum>()
            .with(GenericZigbeeDeviceCapability.Enum::type) {
                isEqualTo("enum")
            }
            .with(GenericZigbeeDeviceCapability.Enum::name) {
                isEqualTo("system_mode")
            }
            .with(GenericZigbeeDeviceCapability.Enum::property) {
                isEqualTo("system_mode")
            }
            .with(GenericZigbeeDeviceCapability.Enum::label) {
                isEqualTo("System mode")
            }
            .with(GenericZigbeeDeviceCapability.Enum::values) {
                containsExactly("off", "auto", "heat")
            }
    }

    test(name = "Deserializing an enum capability without values should throw an exception") {
        val source = """
            {
                "type": "enum",
                "access": 7,
                "name": "system_mode",
                "property": "system_mode"
            }
        """.trimIndent()

        expectThrows<SerializationException> {
            json.decodeFromString<ZigbeeDeviceCapability>(source)
        }
    }

    test(name = "Deserializing a climate capability should return a composite capability") {
        val source = """
            {
                "type": "climate",
                "features": [
                    {
                        "type": "numeric",
                        "access": 5,
                        "name": "local_temperature",
                        "property": "local_temperature",
                        "unit": "°C"
                    }
                ]
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(source)

        expectThat(capability)
            .isA<CompositeZigbeeDeviceCapability>()
            .with(CompositeZigbeeDeviceCapability::type) {
                isEqualTo("climate")
            }
            .with(CompositeZigbeeDeviceCapability::features) {
                single()
                    .isA<GenericZigbeeDeviceCapability.Numeric>()
                    .get(GenericZigbeeDeviceCapability.Numeric::property)
                    .isEqualTo("local_temperature")
            }
    }

    test(name = "Deserializing a climate capability should preserve its different feature types") {
        val source = """
            {
                "type": "climate",
                "features": [
                    {
                        "type": "numeric",
                        "access": 7,
                        "name": "occupied_heating_setpoint",
                        "property": "occupied_heating_setpoint",
                        "unit": "°C",
                        "value_min": 4,
                        "value_max": 35,
                        "value_step": 0.5
                    },
                    {
                        "type": "numeric",
                        "access": 5,
                        "name": "local_temperature",
                        "property": "local_temperature",
                        "unit": "°C"
                    },
                    {
                        "type": "enum",
                        "access": 7,
                        "name": "system_mode",
                        "property": "system_mode",
                        "values": [
                            "off",
                            "auto",
                            "heat"
                        ]
                    },
                    {
                        "type": "enum",
                        "access": 5,
                        "name": "running_state",
                        "property": "running_state",
                        "values": [
                            "idle",
                            "heat"
                        ]
                    }
                ]
            }
        """.trimIndent()

        val capability = json.decodeFromString<ZigbeeDeviceCapability>(source)

        expectThat(capability)
            .isA<CompositeZigbeeDeviceCapability>()

        val features = (capability as CompositeZigbeeDeviceCapability).features

        expectThat(features.size)
            .isEqualTo(4)

        expectThat(features[0])
            .isA<GenericZigbeeDeviceCapability.Numeric>()
            .with(GenericZigbeeDeviceCapability.Numeric::property) {
                isEqualTo("occupied_heating_setpoint")
            }
            .with(GenericZigbeeDeviceCapability.Numeric::valueMin) {
                isEqualTo(4.0)
            }
            .with(GenericZigbeeDeviceCapability.Numeric::valueMax) {
                isEqualTo(35.0)
            }
            .with(GenericZigbeeDeviceCapability.Numeric::valueStep) {
                isEqualTo(0.5)
            }

        expectThat(features[1])
            .isA<GenericZigbeeDeviceCapability.Numeric>()
            .get(GenericZigbeeDeviceCapability.Numeric::property)
            .isEqualTo("local_temperature")

        expectThat(features[2])
            .isA<GenericZigbeeDeviceCapability.Enum>()
            .with(GenericZigbeeDeviceCapability.Enum::property) {
                isEqualTo("system_mode")
            }
            .with(GenericZigbeeDeviceCapability.Enum::values) {
                containsExactly("off", "auto", "heat")
            }

        expectThat(features[3])
            .isA<GenericZigbeeDeviceCapability.Enum>()
            .with(GenericZigbeeDeviceCapability.Enum::property) {
                isEqualTo("running_state")
            }
            .with(GenericZigbeeDeviceCapability.Enum::values) {
                containsExactly("idle", "heat")
            }
    }
}
