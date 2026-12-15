package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNotNull
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.fahrenheit
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.helper.childLock
import network.marsys.smarthome.hub.integration.zigbee.helper.heatingSetpoint
import network.marsys.smarthome.hub.integration.zigbee.helper.systemMode
import network.marsys.smarthome.hub.integration.zigbee.helper.thermostatDevice
import network.marsys.smarthome.hub.integration.zigbee.helper.windowDetection
import kotlin.collections.getValue

val ZigbeeThermostatActionMapperTest by testSuite(
    name = "Zigbee thermostat action mapper tests",
) {
    val identifier = EntityIdentifier("thermostat.office")
    val mapper = ZigbeeThermostatActionMapper

    testSuite(
        name = "Mapping system mode actions",
    ) {
        listOf(
            OnOff.Toggle.On(entity = identifier) to "heat",
            OnOff.Toggle.Off(entity = identifier) to "off",
            ScheduledMode.Toggle.On(entity = identifier) to "auto",
            ScheduledMode.Toggle.Off(entity = identifier) to "heat",
        ).forEach { (action, expected) ->
            test(name = "Mapping $action should produce system mode $expected") {
                expectThat(
                    mapper.map(
                        device = thermostatDevice(),
                        action = action,
                    ),
                ).isEqualTo(
                    buildJsonObject {
                        put("system_mode", expected)
                    },
                )
            }
        }

        test(name = "Mapping a system mode action without a system mode feature should return null") {
            val device = thermostatDevice(
                features = listOf(heatingSetpoint),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = OnOff.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping a non-writable system mode should return null") {
            val device = thermostatDevice(
                features = listOf(
                    systemMode.copy(
                        access = ZigbeeCapabilityAccess(5),
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = OnOff.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping a scheduled mode action without auto support should return null") {
            val device = thermostatDevice(
                features = listOf(
                    systemMode.copy(
                        values = listOf("off", "heat"),
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = ScheduledMode.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping a system mode action should use the property defined by the device") {
            val device = thermostatDevice(
                features = listOf(
                    systemMode.copy(
                        property = "system_mode_left",
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = OnOff.Toggle.On(entity = identifier),
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("system_mode_left", "heat")
                },
            )
        }
    }

    testSuite(
        name = "Mapping target temperature actions",
    ) {
        listOf(4.0, 7.0, 18.0, 20.5, 24.0, 35.0).forEach { value ->
            test(name = "Mapping target temperature $value should preserve its value") {
                expectThat(
                    mapper.map(
                        device = thermostatDevice(),
                        action = TargetTemperature.SetTargetTemperature(
                            entity = identifier,
                            temperature = value.celsius,
                        ),
                    ),
                ).isEqualTo(
                    buildJsonObject {
                        put("occupied_heating_setpoint", value)
                    },
                )
            }
        }

        listOf(3.5, 35.5, 20.3, 20.7).forEach { value ->
            test(name = "Mapping invalid target temperature $value should return null") {
                expectThat(
                    mapper.map(
                        device = thermostatDevice(),
                        action = TargetTemperature.SetTargetTemperature(
                            entity = identifier,
                            temperature = value.celsius,
                        ),
                    ),
                ).isNull()
            }
        }

        test(name = "Mapping a target temperature without a setpoint feature should return null") {
            val device = thermostatDevice(
                features = listOf(systemMode),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = 20.celsius,
                    ),
                ),
            ).isNull()
        }

        test(name = "Mapping a non-writable target temperature should return null") {
            val device = thermostatDevice(
                features = listOf(
                    heatingSetpoint.copy(
                        access = ZigbeeCapabilityAccess(5),
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = 20.celsius,
                    ),
                ),
            ).isNull()
        }

        test(name = "Mapping a target temperature should use the property defined by the device") {
            val device = thermostatDevice(
                features = listOf(
                    heatingSetpoint.copy(
                        property = "heating_setpoint_left",
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = 20.5.celsius,
                    ),
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("heating_setpoint_left", 20.5)
                },
            )
        }

        test(name = "Mapping a target temperature expressed in Fahrenheit should convert it to Celsius") {
            expectThat(
                mapper.map(
                    device = thermostatDevice(),
                    action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = 68.fahrenheit,
                    ),
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("occupied_heating_setpoint", 20.0)
                },
            )
        }
    }

    testSuite(
        name = "Validating temperature configuration",
    ) {
        val invalidConfigurations = mapOf(
            "missing unit" to heatingSetpoint.copy(
                unit = null,
            ),
            "unsupported unit" to heatingSetpoint.copy(
                unit = "°F",
            ),
            "missing minimum" to heatingSetpoint.copy(
                valueMin = null,
            ),
            "missing maximum" to heatingSetpoint.copy(
                valueMax = null,
            ),
            "non-finite minimum" to heatingSetpoint.copy(
                valueMin = Double.NEGATIVE_INFINITY,
            ),
            "non-finite maximum" to heatingSetpoint.copy(
                valueMax = Double.POSITIVE_INFINITY,
            ),
            "reversed boundaries" to heatingSetpoint.copy(
                valueMin = 35.0,
                valueMax = 4.0,
            ),
            "identical boundaries" to heatingSetpoint.copy(
                valueMin = 20.0,
                valueMax = 20.0,
            ),
            "zero step" to heatingSetpoint.copy(
                valueStep = 0.0,
            ),
            "negative step" to heatingSetpoint.copy(
                valueStep = -0.5,
            ),
            "non-finite step" to heatingSetpoint.copy(
                valueStep = Double.NaN,
            ),
        )

        invalidConfigurations.forEach { (description, capability) ->
            test(name = "Mapping a target temperature with $description should return null") {
                val device = thermostatDevice(
                    features = listOf(capability),
                )

                expectThat(
                    mapper.map(
                        device = device,
                        action = TargetTemperature.SetTargetTemperature(
                            entity = identifier,
                            temperature = 20.celsius,
                        ),
                    ),
                ).isNull()
            }
        }

        test(name = "Mapping a target temperature without a step should preserve its value") {
            val device = thermostatDevice(
                features = listOf(
                    heatingSetpoint.copy(
                        valueStep = null,
                    ),
                ),
            )

            val payload = mapper.map(
                device = device,
                action = TargetTemperature.SetTargetTemperature(
                    entity = identifier,
                    temperature = 20.3.celsius,
                ),
            )

            expectThat(payload)
                .isNotNull()
                .get { getValue("occupied_heating_setpoint") }
                .get(JsonElement::jsonPrimitive)
                .get(JsonPrimitive::double)
                .isEqualTo(20.3, tolerance = 1e-8)
        }

        test(name = "Mapping a target temperature should respect the device specific step") {
            val device = thermostatDevice(
                features = listOf(
                    heatingSetpoint.copy(
                        valueStep = 1.0,
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = 20.5.celsius,
                    ),
                ),
            ).isNull()
        }

        test(name = "Mapping a target temperature should calculate steps relative to the minimum") {
            val device = thermostatDevice(
                features = listOf(
                    heatingSetpoint.copy(
                        valueMin = 4.5,
                        valueStep = 1.0,
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = 20.5.celsius,
                    ),
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("occupied_heating_setpoint", 20.5)
                },
            )
        }
    }

    testSuite(
        name = "Mapping binary actions",
    ) {
        listOf(
            Triple(
                ChildLock.Toggle.On(entity = identifier),
                "child_lock",
                "LOCK",
            ),
            Triple(
                ChildLock.Toggle.Off(entity = identifier),
                "child_lock",
                "UNLOCK",
            ),
            Triple(
                WindowDetection.Toggle.On(entity = identifier),
                "open_window",
                "ON",
            ),
            Triple(
                WindowDetection.Toggle.Off(entity = identifier),
                "open_window",
                "OFF",
            ),
        ).forEach { (action, property, expected) ->
            test(name = "Mapping $action should produce $property with value $expected") {
                expectThat(
                    mapper.map(
                        device = thermostatDevice(),
                        action = action,
                    ),
                ).isEqualTo(
                    buildJsonObject {
                        put(property, expected)
                    },
                )
            }
        }

        test(name = "Mapping a child lock action without a child lock expose should return null") {
            val device = thermostatDevice(
                additionalExposes = listOf(windowDetection),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = ChildLock.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping a window detection action without a window detection expose should return null") {
            val device = thermostatDevice(
                additionalExposes = listOf(childLock),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = WindowDetection.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping a non-writable binary capability should return null") {
            val device = thermostatDevice(
                additionalExposes = listOf(
                    childLock.copy(
                        access = ZigbeeCapabilityAccess(5),
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = ChildLock.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping a binary action should use the property defined by the device") {
            val device = thermostatDevice(
                additionalExposes = listOf(
                    childLock.copy(
                        property = "child_lock_left",
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = ChildLock.Toggle.On(entity = identifier),
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("child_lock_left", "LOCK")
                },
            )
        }

        test(name = "Mapping a binary action should use the values defined by the device") {
            val device = thermostatDevice(
                additionalExposes = listOf(
                    childLock.copy(
                        valueOn = JsonPrimitive(true),
                        valueOff = JsonPrimitive(false),
                    ),
                ),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = ChildLock.Toggle.On(entity = identifier),
                ),
            ).isEqualTo(
                buildJsonObject {
                    put("child_lock", true)
                },
            )
        }
    }

    testSuite(
        name = "Mapping invalid devices and unsupported actions",
    ) {
        test(name = "Mapping an action for a device without a definition should return null") {
            val device = device(definition = null)

            expectThat(
                mapper.map(
                    device = device,
                    action = OnOff.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping an action for a device without a climate expose should return null") {
            val device = device(
                exposes = listOf(childLock),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = OnOff.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping an action for a device with multiple climate exposes should return null") {
            val climate = CompositeZigbeeDeviceCapability(
                type = "climate",
                features = listOf(systemMode),
            )

            val device = device(
                exposes = listOf(climate, climate),
            )

            expectThat(
                mapper.map(
                    device = device,
                    action = OnOff.Toggle.On(entity = identifier),
                ),
            ).isNull()
        }

        test(name = "Mapping an unsupported action should return null") {
            expectThat(
                mapper.map(
                    device = thermostatDevice(),
                    action = Brightness.SetBrightness(
                        entity = identifier,
                        brightness = 50.percent,
                    ),
                ),
            ).isNull()
        }
    }
}
