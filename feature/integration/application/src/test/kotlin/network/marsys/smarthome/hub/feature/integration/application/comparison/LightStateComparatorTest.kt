package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.percent

val LightStateComparatorTest by testSuite(
    name = "Light state comparator tests",
) {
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

    test(name = "Rediscovering a light should retain previously supported capabilities") {
        val brightness = optional(
            value = Brightness(
                current = 50.percent,
                control = Capability.Control.ReadOnly,
            ),
            origin = Capability.Origin.Computed,
        )

        val current = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = brightness,
        )

        val received = Light.State.Known(
            onOff = required(
                value = OnOff(current = true),
                origin = Capability.Origin.Computed,
            ),
            brightness = optional(null),
        )

        expectThat(
            subject = LightStateComparator.compare(
                current = current,
                received = received,
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.DiscoveryRequired(
                state = received.copy(
                    brightness = brightness,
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
