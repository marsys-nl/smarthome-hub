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

val LightStateComparatorTest by testSuite(
    name = "Light state comparator tests",
) {
    test(name = "Comparing identical states should return Unchanged") {
        expectThat(
            subject = LightStateComparator.compare(
                current = state(brightness = 50.0),
                received = state(brightness = 50.0),
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.Unchanged,
        )
    }

    test(name = "Changing OnOff should return the changed capability") {
        expectThat(
            subject = LightStateComparator.compare(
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
            subject = LightStateComparator.compare(
                current = state(brightness = 50.0),
                received = state(brightness = 100.0),
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.CapabilitiesChanged(
                capabilities = listOf(
                    Brightness(current = 100.0.percent),
                ),
            ),
        )
    }

    test(name = "Changing multiple capabilities should return all changed capabilities") {
        expectThat(
            subject = LightStateComparator.compare(
                current = state(onOff = true, brightness = 50.0),
                received = state(onOff = false, brightness = 100.0),
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.CapabilitiesChanged(
                capabilities = listOf(
                    OnOff(current = false),
                    Brightness(current = 100.0.percent),
                ),
            ),
        )
    }

    test(name = "Discovering brightness should require discovery") {
        val received = state(brightness = 50.0)

        expectThat(
            subject = LightStateComparator.compare(
                current = state(),
                received = received,
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.DiscoveryRequired(state = received),
        )
    }

    test(name = "Discovering brightness while changing OnOff should require discovery with the updated state") {
        val received = state(
            onOff = false,
            brightness = 50.0,
        )

        expectThat(
            subject = LightStateComparator.compare(
                current = state(onOff = true),
                received = received,
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.DiscoveryRequired(state = received),
        )
    }

    test(name = "Receiving an unsupported brightness should not require discovery") {
        expectThat(
            subject = LightStateComparator.compare(
                current = state(brightness = 50.0),
                received = state(),
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.Unchanged,
        )
    }

    test(name = "Receiving an unsupported brightness should not prevent changes to OnOff") {
        expectThat(
            subject = LightStateComparator.compare(
                current = state(onOff = true, brightness = 50.0),
                received = state(onOff = false),
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.CapabilitiesChanged(
                capabilities = listOf(
                    OnOff(current = false),
                ),
            ),
        )
    }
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
