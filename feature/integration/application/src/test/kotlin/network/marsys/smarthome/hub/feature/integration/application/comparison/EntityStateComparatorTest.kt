package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactlyInAnyOrder
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.entity.Camera
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent

val EntityStateComparatorTest by testSuite(
    name = "Entity state comparator tests",
) {
    val comparator = EntityStateComparator<Light.State.Known> { _, _ ->
        error("Comparator should not be invoked")
    }

    testSuite(
        name = "Comparing states",
    ) {
        test(name = "Comparing an unknown state should require discovery without invoking the comparator") {
            val received = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(Brightness(current = 50.percent)),
            )

            expectThat(
                subject = comparator.compareState(
                    current = Light.State.Unknown,
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Comparing a known state should delegate to the comparator") {
            val current = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(null),
            )

            val received = Light.State.Known(
                onOff = required(OnOff(current = false)),
                brightness = optional(null),
            )

            val expected = EntityStateComparator.Result.CapabilitiesChanged(
                capabilities = listOf(
                    OnOff(current = false),
                ),
            )

            var invocations = 0

            val comparator = EntityStateComparator<Light.State.Known> { first, second ->
                expectThat(first)
                    .isEqualTo(current)

                expectThat(second)
                    .isEqualTo(received)

                invocations++

                expected
            }

            expectThat(
                subject = comparator.compareState(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(expected)

            expectThat(invocations)
                .isEqualTo(1)
        }

        test(name = "Comparing an incompatible known state should return null") {
            val received = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(null),
            )

            expectThat(
                comparator.compareState(
                    current = Camera.State.Known(
                        onOff = required(OnOff(current = true)),
                    ),
                    received = received,
                ),
            ).isNull()
        }
    }

    testSuite(
        name = "Retaining supported capabilities",
    ) {
        test(name = "Retaining an available capability should prefer the received available capability") {
            val current = optional(Brightness(current = 50.percent))
            val received = optional(Brightness(current = 100.percent))

            expectThat(
                comparator.retainSupported(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(received)
        }

        test(name = "Retaining an available capability should preserve it when the received capability is unsupported") {
            val current = optional(Brightness(current = 50.percent))

            expectThat(
                comparator.retainSupported(
                    current = current,
                    received = optional<Brightness>(null),
                ),
            ).isEqualTo(current)
        }

        test(name = "Retaining an unsupported capability should prefer the received available capability") {
            val received = optional(
                Brightness(current = 50.percent),
            )

            expectThat(
                comparator.retainSupported(
                    current = optional<Brightness>(null),
                    received = received,
                ),
            ).isEqualTo(received)
        }

        test(name = "Retaining an unsupported capability should preserve it when the received capability is unsupported") {
            val current = optional<Brightness>(null)

            expectThat(
                comparator.retainSupported(
                    current = current,
                    received = optional<Brightness>(null),
                ),
            ).isEqualTo(current)
        }
    }

    testSuite(
        name = "Comparing capabilities",
    ) {
        test(name = "Comparing identical states should return Unchanged") {
            expectThat(
                subject = TestStateComparator.compare(
                    current = state(brightness = 50.0),
                    received = state(brightness = 50.0),
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.Unchanged,
            )
        }

        test(name = "Comparing states with unsupported capabilities should return Unchanged") {
            expectThat(
                subject = TestStateComparator.compare(
                    current = state(),
                    received = state(),
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.Unchanged,
            )
        }

        test(name = "Changing OnOff should return the changed capability") {
            expectThat(
                subject = TestStateComparator.compare(
                    current = state(onOff = true, brightness = 50.0),
                    received = state(onOff = false, brightness = 50.0),
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.CapabilitiesChanged(
                    capabilities = listOf(
                        OnOff(current = false),
                    ),
                ),
            )
        }

        test(name = "Changing brightness should return the changed capability") {
            expectThat(
                subject = TestStateComparator.compare(
                    current = state(brightness = 50.0),
                    received = state(brightness = 100.0),
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.CapabilitiesChanged(
                    capabilities = listOf(
                        Brightness(current = 100.percent),
                    ),
                ),
            )
        }

        test(name = "Changing multiple capabilities should return all changed capabilities") {
            val comparison = TestStateComparator.compare(
                current = state(onOff = true, brightness = 50.0),
                received = state(onOff = false, brightness = 100.0),
            )

            expectThat(subject = comparison)
                .isA<EntityStateComparator.Result.CapabilitiesChanged>()
                .get(EntityStateComparator.Result.CapabilitiesChanged::capabilities)
                .containsExactlyInAnyOrder(
                    elements = listOf(
                        OnOff(current = false),
                        Brightness(current = 100.percent),
                    ),
                )
        }

        test(name = "Discovering brightness should require discovery") {
            val received = state(brightness = 50.0)

            expectThat(
                subject = TestStateComparator.compare(
                    current = state(),
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Discovering brightness while changing OnOff should require discovery with the updated state") {
            val received = state(
                onOff = false,
                brightness = 50.0,
            )

            expectThat(
                subject = TestStateComparator.compare(
                    current = state(onOff = true),
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Removing a capability should require discovery") {
            val current = state(brightness = 50.0)
            val received = state()

            expectThat(
                subject = TestStateComparator.compare(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Changing the origin of a capability should require discovery") {
            val current = state(brightness = 50.0)

            val received = current.copy(
                brightness = optional(
                    value = Brightness(current = 50.percent),
                    origin = Capability.Origin.Computed,
                ),
            )

            expectThat(
                subject = TestStateComparator.compare(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Changing the control of a capability should require discovery") {
            val current = state(brightness = 50.0)

            val received = current.copy(
                brightness = optional(
                    Brightness(
                        current = 50.percent,
                        control = Capability.Control.ReadOnly,
                    ),
                ),
            )

            expectThat(
                subject = TestStateComparator.compare(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Changing the configuration of a capability should require discovery") {
            val comparator = EntityStateComparator<Thermostat.State.Known> { _, _ ->
                error("Comparator should not be invoked")
            }

            val current = Thermostat.State.Known(
                onOff = required(OnOff(current = true)),
                mode = required(
                    ThermostatMode(current = ThermostatMode.Mode.Heat),
                ),
                status = required(
                    ThermostatStatus(
                        current = ThermostatStatus.Status.Idle,
                    ),
                ),
                temperatures = Thermostat.Temperatures(
                    target = required(
                        TargetTemperature(
                            current = 20.celsius,
                            configuration = TargetTemperature.Configuration(
                                range = 5.celsius..30.celsius,
                            ),
                        ),
                    ),
                    current = required(
                        MeasureTemperature(
                            current = 21.celsius,
                        ) with TemperatureType.Current,
                    ),
                ),
            )

            val received = current.copy(
                temperatures = current.temperatures.copy(
                    target = required(
                        TargetTemperature(
                            current = 20.celsius,
                            configuration = TargetTemperature.Configuration(
                                range = 5.celsius..35.celsius,
                            ),
                        ),
                    ),
                ),
            )

            expectThat(
                subject = comparator.compareCapabilities(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }

        test(name = "Changing capability metadata should take precedence over value changes") {
            val current = state(
                onOff = true,
                brightness = 50.0,
            )

            val received = current.copy(
                onOff = required(OnOff(current = false)),
                brightness = optional(
                    Brightness(
                        current = 50.percent,
                        control = Capability.Control.ReadOnly,
                    ),
                ),
            )

            expectThat(
                subject = TestStateComparator.compare(
                    current = current,
                    received = received,
                ),
            ).isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(
                    state = received,
                ),
            )
        }
    }
}

private object TestStateComparator : EntityStateComparator<Light.State.Known> {
    override fun compare(
        current: Light.State.Known,
        received: Light.State.Known,
    ): EntityStateComparator.Result =
        compareCapabilities(
            current = current,
            received = received,
        )
}

private fun state(
    onOff: Boolean = true,
    brightness: Double? = null,
): Light.State.Known =
    Light.State.Known(
        onOff = required(OnOff(current = onOff)),
        brightness = optional(
            value = brightness?.let {
                Brightness(current = it.percent)
            },
        ),
    )
