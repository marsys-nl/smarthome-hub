package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Camera
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.percent

val EntityStateComparatorTest by testSuite(
    name = "Entity state comparator tests",
) {
    val comparator = EntityStateComparator<Light.State.Known> { _, _ ->
        error("Comparator should not be invoked")
    }

    test(name = "Comparing an unknown state should require discovery without invoking the comparator") {
        val received = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = optional(Brightness(current = 50.0.percent)),
        )

        expectThat(
            subject = comparator.compareState(
                current = Light.State.Unknown,
                received = received,
            ),
        ).isEqualTo(
            expected = EntityStateComparator.Result.DiscoveryRequired(state = received),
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

    test(name = "Retaining an available capability should prefer the received available capability") {
        val current = optional(Brightness(current = 50.0.percent))
        val received = optional(Brightness(current = 100.0.percent))

        expectThat(
            comparator.retainSupported(
                current = current,
                received = received,
            ),
        ).isEqualTo(received)
    }

    test(name = "Retaining an available capability should preserve it when the received capability is unsupported") {
        val current = optional(Brightness(current = 50.0.percent))

        expectThat(
            comparator.retainSupported(
                current = current,
                received = optional<Brightness>(null),
            ),
        ).isEqualTo(current)
    }

    test(name = "Retaining an unsupported capability should prefer the received available capability") {
        val received = optional(
            Brightness(current = 50.0.percent),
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
