package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeTargetTemperatureMapperTest by testSuite(
    name = "Zigbee target temperature mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Numeric(
        access = ZigbeeCapabilityAccess(7),
        name = "occupied_heating_setpoint",
        property = "occupied_heating_setpoint",
        unit = "°C",
        valueMin = 4.0,
        valueMax = 35.0,
        valueStep = 0.5,
    )

    testSuite(
        name = "Mapping values",
    ) {
        listOf(4.0, 7.0, 20.0, 22.5, 35.0).forEach { value ->
            test(name = "Mapping a target temperature of $value should preserve its value and range") {
                val state = mapOf(
                    "occupied_heating_setpoint" to JsonPrimitive(value),
                )

                expectThat(
                    ZigbeeTargetTemperatureMapper.map(capability, state),
                ).isEqualTo(
                    TargetTemperature(
                        current = value.celsius,
                        control = Control.Controllable,
                        configuration = TargetTemperature.Configuration(
                            range = 4.celsius..35.celsius,
                        ),
                    ),
                )
            }
        }

        test(name = "Mapping a missing target temperature should return null") {
            expectThat(
                ZigbeeTargetTemperatureMapper.map(capability, emptyMap()),
            ).isNull()
        }

        listOf(3.5, 35.5).forEach { value ->
            test(name = "Mapping target temperature $value outside the range should return null") {
                val state = mapOf(
                    "occupied_heating_setpoint" to JsonPrimitive(value),
                )

                expectThat(
                    ZigbeeTargetTemperatureMapper.map(capability, state),
                ).isNull()
            }
        }
    }

    testSuite(
        name = "Determining configuration",
    ) {
        test(name = "Mapping a capability with a different range should preserve that range") {
            val capability = capability.copy(
                valueMin = 10.0,
                valueMax = 30.0,
            )

            val state = mapOf(
                "occupied_heating_setpoint" to JsonPrimitive(20),
            )

            expectThat(
                ZigbeeTargetTemperatureMapper.map(capability, state),
            ).isEqualTo(
                TargetTemperature(
                    current = 20.celsius,
                    configuration = TargetTemperature.Configuration(
                        range = 10.celsius..30.celsius,
                    ),
                ),
            )
        }

        listOf(
            Triple("missing minimum", null, 35.0),
            Triple("missing maximum", 4.0, null),
            Triple("reversed boundaries", 35.0, 4.0),
            Triple("identical boundaries", 20.0, 20.0),
            Triple("non-finite minimum", Double.NEGATIVE_INFINITY, 35.0),
            Triple("non-finite maximum", 4.0, Double.POSITIVE_INFINITY),
        ).forEach { (description, min, max) ->
            test(name = "Mapping a capability with $description should return null") {
                val capability = capability.copy(
                    valueMin = min,
                    valueMax = max,
                )

                val state = mapOf(
                    "occupied_heating_setpoint" to JsonPrimitive(20),
                )

                expectThat(
                    ZigbeeTargetTemperatureMapper.map(capability, state),
                ).isNull()
            }
        }

        test(name = "Mapping a capability without a unit should return null") {
            val capability = capability.copy(unit = null)

            val state = mapOf(
                "occupied_heating_setpoint" to JsonPrimitive(20),
            )

            expectThat(
                ZigbeeTargetTemperatureMapper.map(capability, state),
            ).isNull()
        }

        test(name = "Mapping a capability with an unsupported unit should return null") {
            val capability = capability.copy(unit = "°F")

            val state = mapOf(
                "occupied_heating_setpoint" to JsonPrimitive(20),
            )

            expectThat(
                ZigbeeTargetTemperatureMapper.map(capability, state),
            ).isNull()
        }
    }

    testSuite(
        name = "Determining control",
    ) {
        test(name = "Mapping a non-settable target temperature should return a read-only capability") {
            val capability = capability.copy(
                access = ZigbeeCapabilityAccess(5),
            )

            val state = mapOf(
                "occupied_heating_setpoint" to JsonPrimitive(20),
            )

            expectThat(
                ZigbeeTargetTemperatureMapper.map(capability, state),
            ).isEqualTo(
                TargetTemperature(
                    current = 20.celsius,
                    control = Control.ReadOnly,
                    configuration = TargetTemperature.Configuration(
                        range = 4.celsius..35.celsius,
                    ),
                ),
            )
        }
    }
}
