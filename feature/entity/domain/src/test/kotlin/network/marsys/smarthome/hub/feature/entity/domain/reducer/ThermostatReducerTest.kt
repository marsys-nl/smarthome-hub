package network.marsys.smarthome.hub.feature.entity.domain.reducer

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.domain.capability.ThermostatMode.Mode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.capability.ThermostatStatus.Status
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityBecameUnavailable
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import kotlin.time.Duration.Companion.seconds

val ThermostatReducerTest by testSuite(
    name = "Thermostat reducer tests",
) {
    val identifier = EntityIdentifier("thermostat.living-room")
    val naming = Thermostat.naming(
        key = TranslationKey("living-room"),
    )

    test(name = "Reducing an empty history of events result a thermostat with unknown state") {
        val result = ThermostatReducer.reduce(
            identifier = identifier,
            naming = naming,
            history = emptyList(),
        )

        expectThat(result)
            .get(Thermostat::state)
            .isA<Thermostat.State.Unknown>()
    }

    test(name = "Reducing a history of events containing a provisioned event fails") {
        expectThrows<IllegalStateException> {
            ThermostatReducer.reduce(
                identifier = identifier,
                naming = naming,
                history = listOf(
                    EntityProvisioned(
                        identifier = identifier,
                        type = Thermostat,
                        naming = naming,
                    ),
                ),
            )
        }.hasMessage("Entity has already been provisioned.")
    }

    test(name = "Reducing a history of events ending with a discovered event results in a known state") {
        val result = ThermostatReducer.reduce(
            identifier = identifier,
            naming = naming,
            history = listOf(
                EntityDiscovered(
                    identifier = identifier,
                    state = Thermostat.State.Known(
                        onOff = required(OnOff(current = true)),
                        mode = required(ThermostatMode(current = Mode.Auto)),
                        status = required(ThermostatStatus(current = Status.Idle)),
                        temperatures = Thermostat.Temperatures(
                            target = required(TargetTemperature(current = 21.5.celsius)),
                            current = required(
                                MeasureTemperature(current = 21.5.celsius) with TemperatureType.Current,
                            ),
                        ),
                    ),
                ),
            ),
        )

        expectThat(result)
            .get(Thermostat::state)
            .isA<Thermostat.State.Known>()
    }

    test(name = "Reducing a history of events ending with an became unavailable results in an unknown state") {
        val result = ThermostatReducer.reduce(
            identifier = identifier,
            naming = naming,
            history = listOf(
                EntityDiscovered(
                    identifier = identifier,
                    state = Thermostat.State.Known(
                        onOff = required(OnOff(current = true)),
                        mode = required(ThermostatMode(current = Mode.Auto)),
                        status = required(ThermostatStatus(current = Status.Idle)),
                        temperatures = Thermostat.Temperatures(
                            target = required(TargetTemperature(current = 21.5.celsius)),
                            current = required(
                                MeasureTemperature(current = 21.5.celsius) with TemperatureType.Current,
                            ),
                        ),
                    ),
                ),
                EntityBecameUnavailable(
                    identifier = identifier,
                ),
            ),
        )

        expectThat(result)
            .get(Thermostat::state)
            .isA<Thermostat.State.Unknown>()
    }

    test(name = "Rediscovering a thermostat should replace the capability configuration") {
        val state = Thermostat.State.Known(
            onOff = required(OnOff(current = true)),
            mode = required(ThermostatMode(current = Mode.Auto)),
            status = required(ThermostatStatus(current = Status.Idle)),
            temperatures = Thermostat.Temperatures(
                target = required(
                    TargetTemperature(
                        current = 21.5.celsius,
                        configuration = TargetTemperature.Configuration(
                            range = 5.celsius..35.celsius,
                        ),
                    ),
                ),
                current = required(
                    MeasureTemperature(
                        current = 21.5.celsius,
                    ) with TemperatureType.Current,
                ),
            ),
        )

        val updated = state.copy(
            temperatures = state.temperatures.copy(
                target = required(
                    TargetTemperature(
                        current = 21.5.celsius,
                        configuration = TargetTemperature.Configuration(
                            range = 5.celsius..30.celsius,
                        ),
                    ),
                ),
            ),
        )

        val discovered = EntityDiscovered(
            identifier = identifier,
            state = state,
        )

        val rediscovered = EntityDiscovered(
            identifier = identifier,
            state = updated,
            occurredAt = discovered.occurredAt + 1.seconds,
        )

        val result = ThermostatReducer.reduce(
            identifier = identifier,
            naming = naming,
            history = listOf(
                discovered,
                rediscovered,
            ),
        )

        expectThat(result)
            .get(Thermostat::state)
            .isEqualTo(updated)
    }

    test(name = "Updating a thermostat capability after rediscovery should preserve its configuration") {
        val state = Thermostat.State.Known(
            onOff = required(OnOff(current = true)),
            mode = required(ThermostatMode(current = Mode.Auto)),
            status = required(ThermostatStatus(current = Status.Idle)),
            temperatures = Thermostat.Temperatures(
                target = required(
                    TargetTemperature(
                        current = 21.5.celsius,
                        configuration = TargetTemperature.Configuration(
                            range = 5.celsius..35.celsius,
                        ),
                    ),
                ),
                current = required(
                    MeasureTemperature(
                        current = 21.5.celsius,
                    ) with TemperatureType.Current,
                ),
            ),
        )

        val configuration = TargetTemperature.Configuration(
            range = 5.celsius..30.celsius,
        )

        val updated = state.copy(
            temperatures = state.temperatures.copy(
                target = required(
                    TargetTemperature(
                        current = 21.5.celsius,
                        configuration = configuration,
                    ),
                ),
            ),
        )

        val discovered = EntityDiscovered(
            identifier = identifier,
            state = state,
        )

        val rediscovered = EntityDiscovered(
            identifier = identifier,
            state = updated,
            occurredAt = discovered.occurredAt + 1.seconds,
        )

        val capabilityUpdated = CapabilityUpdated(
            identifier = identifier,
            capability = TargetTemperature(
                current = 25.celsius,
                configuration = TargetTemperature.Configuration(
                    range = 5.celsius..35.celsius,
                ),
            ),
            occurredAt = rediscovered.occurredAt + 1.seconds,
        )

        val expected = updated.copy(
            temperatures = updated.temperatures.copy(
                target = required(
                    TargetTemperature(
                        current = 25.celsius,
                        configuration = configuration,
                    ),
                ),
            ),
        )

        val result = ThermostatReducer.reduce(
            identifier = identifier,
            naming = naming,
            history = listOf(
                discovered,
                rediscovered,
                capabilityUpdated,
            ),
        )

        expectThat(result)
            .get(Thermostat::state)
            .isEqualTo(expected)
    }
}
