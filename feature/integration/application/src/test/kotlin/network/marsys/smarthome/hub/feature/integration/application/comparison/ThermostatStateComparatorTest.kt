package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.Capability.Origin
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.capability.ThermostatStatus.Status
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.unit.celsius

val ThermostatStateComparatorTest by testSuite(
    name = "Thermostat state comparator tests",
) {
    val comparator = ThermostatStateComparator

    val current = Thermostat.State.Known(
        onOff = required(
            value = OnOff(current = true),
            origin = Origin.Computed,
        ),
        mode = required(
            value = ThermostatMode(
                current = ThermostatMode.Mode.Heat,
                control = Capability.Control.ReadOnly,
                configuration = ThermostatMode.Configuration(
                    supported = setOf(ThermostatMode.Mode.Heat),
                ),
            ),
            origin = Origin.Computed,
        ),
        status = required(
            ThermostatStatus(
                current = Status.Idle,
            ),
        ),
        temperatures = Thermostat.Temperatures(
            current = required(
                MeasureTemperature(
                    current = 19.celsius,
                    context = Thermostat.TemperatureType.Current,
                ),
            ),
            target = required(
                TargetTemperature(
                    current = 20.celsius,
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

    test(name = "Comparing identical thermostat states should return unchanged") {
        expectThat(
            comparator.compare(
                current = current,
                received = current,
            ),
        ).isEqualTo(
            EntityStateComparator.Result.Unchanged,
        )
    }

    test(name = "Comparing a changed measured temperature should return a capability change") {
        val temperature = MeasureTemperature(
            current = 19.5.celsius,
            context = Thermostat.TemperatureType.Current,
        )

        val received = current.copy(
            temperatures = current.temperatures.copy(
                current = required(temperature),
            ),
        )

        expectThat(
            comparator.compare(
                current = current,
                received = received,
            ),
        ).isEqualTo(
            EntityStateComparator.Result.CapabilitiesChanged(
                listOf(temperature),
            ),
        )
    }

    test(name = "Comparing a changed target temperature range should require discovery") {
        val received = current.copy(
            temperatures = current.temperatures.copy(
                target = required(
                    TargetTemperature(
                        current = 20.celsius,
                        configuration = TargetTemperature.Configuration(
                            range = 5.celsius..30.celsius,
                        ),
                    ),
                ),
            ),
        )

        expectThat(
            comparator.compare(
                current = current,
                received = received,
            ),
        ).isEqualTo(
            EntityStateComparator.Result.DiscoveryRequired(
                state = received,
            ),
        )
    }

    test(name = "Comparing a state without previously supported optional capabilities should retain them") {
        val received = current.copy(
            scheduledMode = Capability.Unsupported,
            childLock = Capability.Unsupported,
            windowDetection = Capability.Unsupported,
        )

        expectThat(
            comparator.compare(
                current = current,
                received = received,
            ),
        ).isEqualTo(
            EntityStateComparator.Result.Unchanged,
        )
    }

    test(name = "Comparing a state with newly supported optional capabilities should require discovery") {
        val previous = current.copy(
            scheduledMode = Capability.Unsupported,
            childLock = Capability.Unsupported,
            windowDetection = Capability.Unsupported,
        )

        expectThat(
            comparator.compare(
                current = previous,
                received = current,
            ),
        ).isEqualTo(
            EntityStateComparator.Result.DiscoveryRequired(
                state = current,
            ),
        )
    }

    test(name = "Comparing a changed scheduled mode should return a capability change") {
        val scheduledMode = ScheduledMode(current = false)

        val received = current.copy(
            scheduledMode = optional(
                value = scheduledMode,
                origin = Origin.Computed,
            ),
        )

        expectThat(
            comparator.compare(
                current = current,
                received = received,
            ),
        ).isEqualTo(
            EntityStateComparator.Result.CapabilitiesChanged(
                listOf(scheduledMode),
            ),
        )
    }
}
