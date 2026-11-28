package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.percent

val CapabilityComparatorResultResultTest by testSuite(
    name = "Capability comparison result tests",
) {
    test(name = "Combining no comparisons should return Unchanged") {
        expectThat(
            subject = CapabilityComparator.Result.combine(
                discoveryState = {
                    error("Discovery state should not be required")
                },
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.Unchanged,
        )
    }

    test(name = "Combining unchanged capabilities should return Unchanged") {
        expectThat(
            subject = CapabilityComparator.Result.combine(
                comparisons = arrayOf(
                    CapabilityComparator.Result.Unchanged,
                    CapabilityComparator.Result.Unchanged,
                ),
                discoveryState = {
                    error("Discovery state should not be required")
                },
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.Unchanged,
        )
    }

    test(name = "Combining changed and unchanged capabilities should return only changed capabilities") {
        val capability = OnOff(current = false)

        expectThat(
            subject = CapabilityComparator.Result.combine(
                comparisons = arrayOf(
                    CapabilityComparator.Result.Unchanged,
                    CapabilityComparator.Result.Changed(capability),
                ),
                discoveryState = {
                    error("Discovery state should not be required")
                },
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.CapabilitiesChanged(
                capabilities = listOf(capability),
            ),
        )
    }

    test(name = "Combining multiple changed capabilities should return all changed capabilities") {
        val onOff = OnOff(current = false)
        val brightness = Brightness(current = 100.0.percent)

        expectThat(
            subject = CapabilityComparator.Result.combine(
                comparisons = arrayOf(
                    CapabilityComparator.Result.Changed(onOff),
                    CapabilityComparator.Result.Changed(brightness),
                ),
                discoveryState = {
                    error("Discovery state should not be required")
                },
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.CapabilitiesChanged(
                capabilities = listOf(onOff, brightness),
            ),
        )
    }

    test(name = "Combining a discovered capability should return DiscoveryRequired") {
        val state = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = optional(Brightness(current = 50.0.percent)),
        )

        expectThat(
            subject = CapabilityComparator.Result.combine(
                comparisons = arrayOf(CapabilityComparator.Result.Discovered),
                discoveryState = { state },
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.DiscoveryRequired(state = state),
        )
    }

    test(name = "Discovered capabilities should take precedence over changed capabilities") {
        val state = Light.State.Known(
            onOff = required(OnOff(current = false)),
            brightness = optional(
                Brightness(current = 50.0.percent),
            ),
        )

        expectThat(
            subject = CapabilityComparator.Result.combine(
                comparisons = arrayOf(
                    CapabilityComparator.Result.Changed(
                        capability = OnOff(current = false),
                    ),
                    CapabilityComparator.Result.Discovered,
                ),
                discoveryState = { state },
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.DiscoveryRequired(state = state),
        )
    }

    test(name = "Combining multiple discovered capabilities should construct the discovery state only once") {
        val state = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = optional(
                Brightness(current = 50.0.percent),
            ),
        )

        var invocations = 0

        val result = CapabilityComparator.Result.combine(
            comparisons = arrayOf(
                CapabilityComparator.Result.Discovered,
                CapabilityComparator.Result.Discovered,
            ),
            discoveryState = {
                invocations++
                state
            },
        )

        expectThat(result)
            .isEqualTo(
                expected = EntityStateComparator.Result.DiscoveryRequired(state = state),
            )

        expectThat(invocations)
            .isEqualTo(1)
    }
}
