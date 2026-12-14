package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNotNull
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.Capability.Origin
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.helper.device

val ZigbeeThermostatStateMapperTest by testSuite(
    name = "Zigbee thermostat state mapper tests",
) {
    val mapper = ZigbeeThermostatStateMapper

    val systemMode = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(7),
        name = "system_mode",
        property = "system_mode",
        values = listOf("off", "heat", "auto"),
    )

    val runningState = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(5),
        name = "running_state",
        property = "running_state",
        values = listOf("idle", "heat"),
    )

    val localTemperature = GenericZigbeeDeviceCapability.Numeric(
        access = ZigbeeCapabilityAccess(5),
        name = "local_temperature",
        property = "local_temperature",
        unit = "°C",
    )

    val heatingSetpoint = GenericZigbeeDeviceCapability.Numeric(
        access = ZigbeeCapabilityAccess(7),
        name = "occupied_heating_setpoint",
        property = "occupied_heating_setpoint",
        unit = "°C",
        valueMin = 4.0,
        valueMax = 35.0,
        valueStep = 0.5,
    )

    val childLock = GenericZigbeeDeviceCapability.Binary(
        access = ZigbeeCapabilityAccess(7),
        name = "child_lock",
        property = "child_lock",
        valueOn = JsonPrimitive("LOCK"),
        valueOff = JsonPrimitive("UNLOCK"),
    )

    val windowDetection = GenericZigbeeDeviceCapability.Binary(
        access = ZigbeeCapabilityAccess(7),
        name = "open_window",
        property = "open_window",
        valueOn = JsonPrimitive("ON"),
        valueOff = JsonPrimitive("OFF"),
    )

    val climate = CompositeZigbeeDeviceCapability(
        type = "climate",
        features = listOf(
            systemMode,
            runningState,
            localTemperature,
            heatingSetpoint,
        ),
    )

    val device = device(
        exposes = listOf(
            climate,
            childLock,
            windowDetection,
        ),
    )

    val state = mapOf(
        "system_mode" to JsonPrimitive("auto"),
        "running_state" to JsonPrimitive("idle"),
        "local_temperature" to JsonPrimitive(19.4),
        "occupied_heating_setpoint" to JsonPrimitive(18),
        "child_lock" to JsonPrimitive("UNLOCK"),
        "open_window" to JsonPrimitive("ON"),
    )

    val expected = Thermostat.State.Known(
        onOff = required(
            value = OnOff(current = true),
            origin = Origin.Computed,
        ),
        mode = required(
            value = ThermostatMode(
                current = ThermostatMode.Mode.Heat,
                control = Control.ReadOnly,
                configuration = ThermostatMode.Configuration(
                    supported = setOf(ThermostatMode.Mode.Heat),
                ),
            ),
            origin = Origin.Computed,
        ),
        status = required(
            ThermostatStatus(
                current = ThermostatStatus.Status.Idle,
                control = Control.ReadOnly,
            ),
        ),
        temperatures = Thermostat.Temperatures(
            current = required(
                MeasureTemperature(
                    current = 19.4.celsius,
                    context = TemperatureType.Current,
                ),
            ),
            target = required(
                TargetTemperature(
                    current = 18.celsius,
                    configuration = TargetTemperature.Configuration(
                        range = 4.celsius..35.celsius,
                    ),
                ),
            ),
        ),
        scheduledMode = optional(
            value = ScheduledMode(current = true),
            origin = Origin.Computed,
        ),
        childLock = optional(ChildLock(current = false)),
        windowDetection = optional(WindowDetection(current = true)),
    )

    testSuite(
        name = "Mapping complete states",
    ) {
        test(name = "Mapping a complete thermostat state should return a known state") {
            expectThat(mapper.map(device, state))
                .isEqualTo(expected)
        }

        test(name = "Mapping an inactive thermostat heating for frost protection should preserve both values") {
            val state = state + mapOf(
                "system_mode" to JsonPrimitive("off"),
                "running_state" to JsonPrimitive("heat"),
                "occupied_heating_setpoint" to JsonPrimitive(24),
            )

            val mapped = mapper.map(device, state)

            expectThat(mapped)
                .isNotNull()
                .with(Thermostat.State.Known::onOff) {
                    isEqualTo(
                        required(
                            value = OnOff(current = false),
                            origin = Origin.Computed,
                        ),
                    )
                }
                .with(Thermostat.State.Known::status) {
                    isEqualTo(
                        required(
                            ThermostatStatus(
                                current = ThermostatStatus.Status.Heating,
                                control = Control.ReadOnly,
                            ),
                        ),
                    )
                }
                .with(Thermostat.State.Known::scheduledMode) {
                    isEqualTo(
                        optional(
                            value = ScheduledMode(current = false),
                            origin = Origin.Computed,
                        ),
                    )
                }
                .with(Thermostat.State.Known::temperatures) {
                    with(Thermostat.Temperatures::target) {
                        isEqualTo(
                            required(
                                TargetTemperature(
                                    current = 24.celsius,
                                    configuration = TargetTemperature.Configuration(
                                        range = 4.celsius..35.celsius,
                                    ),
                                ),
                            ),
                        )
                    }
                }
        }
    }

    testSuite(name = "Mapping incomplete states") {
        listOf(
            "system_mode",
            "running_state",
            "local_temperature",
            "occupied_heating_setpoint",
        ).forEach { property ->
            test(name = "Mapping a state without $property should return null") {
                expectThat(
                    mapper.map(
                        device = device,
                        state = state - property,
                    ),
                ).isNull()
            }
        }
    }

    testSuite(
        name = "Mapping optional capabilities",
    ) {
        test(name = "Mapping a state without optional values should return a known state") {
            val state = state - setOf(
                "child_lock",
                "open_window",
            )

            expectThat(mapper.map(device, state))
                .isEqualTo(
                    expected.copy(
                        childLock = Capability.Unsupported,
                        windowDetection = Capability.Unsupported,
                    ),
                )
        }

        test(name = "Mapping a device without optional features should return a known state") {
            val device = device(
                exposes = listOf(climate),
            )

            expectThat(mapper.map(device, state))
                .isEqualTo(
                    expected.copy(
                        childLock = Capability.Unsupported,
                        windowDetection = Capability.Unsupported,
                    ),
                )
        }

        test(name = "Mapping a thermostat without schedule support should return an unsupported scheduled mode") {
            val climate = climate.copy(
                features = listOf(
                    systemMode.copy(
                        values = listOf("off", "heat"),
                    ),
                    runningState,
                    localTemperature,
                    heatingSetpoint,
                ),
            )

            val device = device(
                exposes = listOf(
                    climate,
                    childLock,
                    windowDetection,
                ),
            )

            val state = state + ("system_mode" to JsonPrimitive("heat"))

            expectThat(mapper.map(device, state))
                .isEqualTo(
                    expected.copy(
                        scheduledMode = Capability.Unsupported,
                    ),
                )
        }
    }

    testSuite(
        name = "Mapping individual capabilities",
    ) {
        test(name = "Mapping individual capabilities should return all available capabilities") {
            expectThat(mapper.capabilities(device, state).toSet())
                .isEqualTo(
                    expected.capabilities
                        .map { it.value }
                        .toSet(),
                )
        }

        test(name = "Mapping an incomplete state should return all individually available capabilities") {
            val state = mapOf(
                "local_temperature" to JsonPrimitive(19.4),
                "running_state" to JsonPrimitive("heat"),
            )

            expectThat(mapper.capabilities(device, state).toSet())
                .isEqualTo(
                    setOf(
                        MeasureTemperature(
                            current = 19.4.celsius,
                            context = TemperatureType.Current,
                        ),
                        ThermostatStatus(
                            current = ThermostatStatus.Status.Heating,
                            control = Control.ReadOnly,
                        ),
                    ),
                )
        }

        test(name = "Mapping individual capabilities from an empty state should return an empty list") {
            expectThat(mapper.capabilities(device, emptyMap()))
                .isEqualTo(emptyList())
        }
    }

    testSuite(
        name = "Mapping invalid device definitions",
    ) {
        test(name = "Mapping a device without a definition should return null") {
            val device = device.copy(
                definition = null,
            )

            expectThat(mapper.map(device, state))
                .isNull()

            expectThat(mapper.capabilities(device, state))
                .isEqualTo(emptyList())
        }

        test(name = "Mapping a device without a climate expose should return null") {
            val device = device(
                exposes = listOf(
                    childLock,
                    windowDetection,
                ),
            )

            expectThat(mapper.map(device, state))
                .isNull()

            expectThat(mapper.capabilities(device, state))
                .isEqualTo(emptyList())
        }

        test(name = "Mapping a device with multiple climate exposes should return null") {
            val device = device(
                exposes = listOf(
                    climate,
                    climate,
                ),
            )

            expectThat(mapper.map(device, state))
                .isNull()

            expectThat(mapper.capabilities(device, state))
                .isEqualTo(emptyList())
        }
    }
}
