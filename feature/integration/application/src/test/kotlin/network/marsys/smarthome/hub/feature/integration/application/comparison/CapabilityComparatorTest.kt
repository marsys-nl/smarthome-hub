package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.unit.percent

val CapabilityComparatorTest by testSuite(
    name = "Capability comparator tests",
) {
    test(name = "Comparing identical required capabilities should return Unchanged") {
        expectThat(
            CapabilityComparator.compare(
                capability = required(OnOff(current = true)),
                received = required(OnOff(current = true)),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Unchanged,
        )
    }

    test(name = "Comparing different required capabilities should return Changed") {
        val received = OnOff(current = false)

        expectThat(
            CapabilityComparator.compare(
                capability = required(OnOff(current = true)),
                received = required(received),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Changed(capability = received),
        )
    }

    test(name = "Comparing unsupported optional capabilities should return Unchanged") {
        expectThat(
            CapabilityComparator.compare(
                capability = optional<Brightness>(null),
                received = optional<Brightness>(null),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Unchanged,
        )
    }

    test(name = "Comparing an unsupported capability with an available capability should return Discovered") {
        expectThat(
            CapabilityComparator.compare(
                capability = optional<Brightness>(null),
                received = optional(Brightness(current = 50.0.percent)),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Discovered,
        )
    }

    test(name = "Comparing identical available capabilities should return Unchanged") {
        expectThat(
            CapabilityComparator.compare(
                capability = optional(Brightness(current = 50.0.percent)),
                received = optional(Brightness(current = 50.0.percent)),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Unchanged,
        )
    }

    test(name = "Comparing different available capabilities should return Changed") {
        val received = Brightness(current = 100.0.percent)

        expectThat(
            CapabilityComparator.compare(
                capability = optional(Brightness(current = 50.0.percent)),
                received = optional(received),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Changed(capability = received),
        )
    }

    test(name = "Comparing an available capability with an unsupported capability should return Unchanged") {
        expectThat(
            CapabilityComparator.compare(
                capability = optional(Brightness(current = 50.0.percent)),
                received = optional<Brightness>(null),
            ),
        ).isEqualTo(
            expected = CapabilityComparator.Result.Unchanged,
        )
    }
}
