package network.marsys.smarthome.hub.feature.entity.domain.decider

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isA
import network.marsys.smarthome.domain.capability.Brightness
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
import network.marsys.smarthome.domain.capability.ThermostatMode.Mode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.capability.ThermostatStatus.Status
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.fahrenheit
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionValidation

val ThermostatEntityActionValidatorTest by testSuite(
    name = "Thermostat entity action validator tests",
) {
    val identifier = EntityIdentifier("thermostat.office")

    fun knownState(enabled: Boolean = false) =
        Thermostat.State.Known(
            onOff = required(
                value = OnOff(current = enabled),
                origin = Origin.Computed,
            ),
            mode = required(
                value = ThermostatMode(
                    current = Mode.Heat,
                    control = Control.ReadOnly,
                    configuration = ThermostatMode.Configuration(
                        supported = setOf(Mode.Heat),
                    ),
                ),
                origin = Origin.Computed,
            ),
            status = required(
                ThermostatStatus(
                    current = Status.Idle,
                    control = Control.ReadOnly,
                ),
            ),
            temperatures = Thermostat.Temperatures(
                current = required(
                    MeasureTemperature(
                        current = 19.celsius,
                        context = TemperatureType.Current,
                    ),
                ),
                target = required(
                    TargetTemperature(
                        current = 20.celsius,
                        configuration = TargetTemperature.Configuration(
                            range = 10.celsius..30.celsius,
                        ),
                    ),
                ),
            ),
            scheduledMode = optional(
                value = ScheduledMode(current = enabled),
                origin = Origin.Computed,
            ),
            childLock = optional(ChildLock(current = enabled)),
            windowDetection = optional(WindowDetection(current = enabled)),
        )

    fun thermostat(
        state: Thermostat.State = knownState(),
    ): Thermostat = Thermostat(
        identifier = identifier,
        naming = Thermostat.naming(),
        state = state,
    )

    testSuite(
        name = "Validating toggle actions",
    ) {
        val actions = mapOf(
            "on/off" to (OnOff.Toggle.On(entity = identifier) to OnOff.Toggle.Off(entity = identifier)),
            "scheduled mode" to (ScheduledMode.Toggle.On(entity = identifier) to ScheduledMode.Toggle.Off(entity = identifier)),
            "child lock" to (ChildLock.Toggle.On(entity = identifier) to ChildLock.Toggle.Off(entity = identifier)),
            "window detection" to (WindowDetection.Toggle.On(entity = identifier) to WindowDetection.Toggle.Off(entity = identifier)),
        )

        actions.forEach { (name, actions) ->
            val (enable, disable) = actions

            test(name = "Enabling disabled $name should be accepted") {
                val entity = thermostat(
                    state = knownState(enabled = false),
                )

                expectThat(EntityActionValidator.validate(entity, enable))
                    .isA<EntityActionValidation.Accepted>()
            }

            test(name = "Disabling enabled $name should be accepted") {
                val entity = thermostat(
                    state = knownState(enabled = true),
                )

                expectThat(EntityActionValidator.validate(entity, disable))
                    .isA<EntityActionValidation.Accepted>()
            }

            test(name = "Enabling already enabled $name should be rejected") {
                val entity = thermostat(
                    state = knownState(enabled = true),
                )

                expectThat(EntityActionValidator.validate(entity, enable))
                    .isA<EntityActionValidation.Rejected>()
                    .get(EntityActionValidation.Rejected::reason)
                    .isA<EntityActionDecision.Reason.DuplicateState>()
            }

            test(name = "Disabling already disabled $name should be rejected") {
                val entity = thermostat(
                    state = knownState(enabled = false),
                )

                expectThat(EntityActionValidator.validate(entity, disable))
                    .isA<EntityActionValidation.Rejected>()
                    .get(EntityActionValidation.Rejected::reason)
                    .isA<EntityActionDecision.Reason.DuplicateState>()
            }
        }
    }

    testSuite(
        name = "Validating target temperature actions",
    ) {
        listOf(10.celsius, 15.5.celsius, 25.celsius, 30.celsius, 77.fahrenheit)
            .forEach { temperature ->
                test(name = "Setting target temperature to $temperature within the configured range should be accepted") {
                    val entity = thermostat()

                    val action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = temperature,
                    )

                    expectThat(EntityActionValidator.validate(entity, action))
                        .isA<EntityActionValidation.Accepted>()
                }
            }

        listOf(9.5.celsius, 30.5.celsius)
            .forEach { temperature ->
                test(name = "Setting target temperature to $temperature outside the configured range should be rejected") {
                    val entity = thermostat()

                    val action = TargetTemperature.SetTargetTemperature(
                        entity = identifier,
                        temperature = temperature,
                    )

                    expectThat(EntityActionValidator.validate(entity, action))
                        .isA<EntityActionValidation.Rejected>()
                        .get(EntityActionValidation.Rejected::reason)
                        .isA<EntityActionDecision.Reason.Unsupported>()
                }
            }

        test(name = "Setting target temperature to its current value should be rejected") {
            val entity = thermostat()

            val action = TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 20.celsius,
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Rejected>()
                .get(EntityActionValidation.Rejected::reason)
                .isA<EntityActionDecision.Reason.DuplicateState>()
        }

        test(name = "Setting target temperature outside the default range but within the configured range should be accepted") {
            val state = knownState()

            val entity = thermostat(
                state = state.copy(
                    temperatures = state.temperatures.copy(
                        target = required(
                            TargetTemperature(
                                current = 20.celsius,
                                configuration = TargetTemperature.Configuration(
                                    range = 4.celsius..35.celsius,
                                ),
                            ),
                        ),
                    ),
                ),
            )

            val action = TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 4.celsius,
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Accepted>()
        }
    }

    testSuite(
        name = "Validating unsupported capabilities",
    ) {
        val state = knownState().copy(
            scheduledMode = optional(null),
            childLock = optional(null),
            windowDetection = optional(null),
        )

        val actions = mapOf(
            "scheduled mode" to ScheduledMode.Toggle.On(
                entity = identifier,
            ),
            "child lock" to ChildLock.Toggle.On(
                entity = identifier,
            ),
            "window detection" to WindowDetection.Toggle.On(
                entity = identifier,
            ),
        )

        actions.forEach { (name, action) ->
            test(name = "Enabling unsupported $name should be rejected") {
                val entity = thermostat(state = state)

                expectThat(EntityActionValidator.validate(entity, action))
                    .isA<EntityActionValidation.Rejected>()
                    .get(EntityActionValidation.Rejected::reason)
                    .isA<EntityActionDecision.Reason.Unsupported>()
            }
        }
    }

    testSuite(
        name = "Validating read-only capabilities",
    ) {
        test(name = "Enabling a read-only scheduled mode should be rejected") {
            val entity = thermostat(
                state = knownState().copy(
                    scheduledMode = optional(
                        value = ScheduledMode(
                            current = false,
                            control = Control.ReadOnly,
                        ),
                        origin = Origin.Computed,
                    ),
                ),
            )

            val action = ScheduledMode.Toggle.On(
                entity = identifier,
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Rejected>()
                .get(EntityActionValidation.Rejected::reason)
                .isA<EntityActionDecision.Reason.ReadOnly>()
        }

        test(name = "Changing a read-only target temperature should be rejected") {
            val state = knownState()

            val entity = thermostat(
                state = state.copy(
                    temperatures = state.temperatures.copy(
                        target = required(
                            state.temperatures.target.value.copy(
                                control = Control.ReadOnly,
                            ),
                        ),
                    ),
                ),
            )

            val action = TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 25.celsius,
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Rejected>()
                .get(EntityActionValidation.Rejected::reason)
                .isA<EntityActionDecision.Reason.ReadOnly>()
        }
    }

    testSuite(
        name = "Validating unknown states",
    ) {
        val actions = mapOf(
            "on/off" to OnOff.Toggle.On(
                entity = identifier,
            ),
            "scheduled mode" to ScheduledMode.Toggle.On(
                entity = identifier,
            ),
            "child lock" to ChildLock.Toggle.On(
                entity = identifier,
            ),
            "window detection" to WindowDetection.Toggle.On(
                entity = identifier,
            ),
            "target temperature" to TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 25.celsius,
            ),
        )

        actions.forEach { (name, action) ->
            test(name = "Changing $name when thermostat state is unknown should be rejected") {
                val entity = thermostat(
                    state = Thermostat.State.Unknown,
                )

                expectThat(EntityActionValidator.validate(entity, action))
                    .isA<EntityActionValidation.Rejected>()
                    .get(EntityActionValidation.Rejected::reason)
                    .isA<EntityActionDecision.Reason.UnknownState>()
            }
        }
    }

    testSuite(
        name = "Validating invalid actions",
    ) {
        test(name = "Setting the brightness of a thermostat should be rejected") {
            val entity = thermostat()

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.percent,
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Rejected>()
                .get(EntityActionValidation.Rejected::reason)
                .isA<EntityActionDecision.Reason.Unsupported>()
        }

        test(name = "Setting a target temperature with an unsupported context should be rejected") {
            val entity = thermostat()

            val action = TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 25.celsius,
                context = TemperatureType.Current,
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Rejected>()
                .get(EntityActionValidation.Rejected::reason)
                .isA<EntityActionDecision.Reason.Unsupported>()
        }

        test(name = "Executing an action for a different thermostat should be rejected") {
            val entity = thermostat()

            val action = OnOff.Toggle.On(
                entity = EntityIdentifier("thermostat.bedroom"),
            )

            expectThat(EntityActionValidator.validate(entity, action))
                .isA<EntityActionValidation.Rejected>()
                .get(EntityActionValidation.Rejected::reason)
                .isA<EntityActionDecision.Reason.MismatchedEntity>()
        }
    }
}
