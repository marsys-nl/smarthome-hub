package network.marsys.smarthome.hub.feature.integration.application.comparison

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.MeasureEnergy
import network.marsys.smarthome.domain.capability.MeasurePower
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.domain.unit.wattHours
import network.marsys.smarthome.domain.unit.watts

val SmartPlugStateComparatorTest by testSuite(
    name = "Smart plug state comparator tests",
) {
    val on = SmartPlug.State.Known(
        onOff = required(OnOff(current = true)),
    )

    val off = SmartPlug.State.Known(
        onOff = required(OnOff(current = false)),
    )

    test(name = "Receiving the first known state should require discovery") {
        val result = SmartPlugStateComparator.compareState(
            current = SmartPlug.State.Unknown,
            received = on,
        )

        expectThat(result)
            .isEqualTo(
                EntityStateComparator.Result.DiscoveryRequired(state = on),
            )
    }

    test(name = "Receiving off when the plug is on should report only the new on-off capability") {
        val result = SmartPlugStateComparator.compareState(
            current = on,
            received = off,
        )

        expectThat(result)
            .isEqualTo(
                EntityStateComparator.Result.CapabilitiesChanged(
                    capabilities = listOf(OnOff(current = false)),
                ),
            )
    }

    test(name = "Receiving the same relay state should report no changes") {
        val result = SmartPlugStateComparator.compareState(
            current = on,
            received = on.copy(),
        )

        expectThat(result)
            .isA<EntityStateComparator.Result.Unchanged>()
    }

    testSuite(
        name = "Optional measurements",
    ) {
        val measured = SmartPlug.State.Known(
            onOff = required(OnOff(current = true)),
            power = optional(MeasurePower(current = 20.watts)),
            energy = optional(MeasureEnergy(current = 50.wattHours)),
        )

        val powerOnly = measured.copy(energy = Capability.Unsupported)
        val energyOnly = measured.copy(power = Capability.Unsupported)

        test(name = "Receiving a relay state without measurements should retain known power and energy") {
            val received = SmartPlug.State.Known(
                onOff = required(OnOff(current = true)),
            )

            expectThat(
                SmartPlugStateComparator.compare(
                    current = measured,
                    received = received,
                ),
            ).isEqualTo(EntityStateComparator.Result.Unchanged)
        }

        test(name = "Receiving changed power without energy should report only the new power") {
            val power = MeasurePower(current = 25.watts)
            val received = powerOnly.copy(power = optional(power))

            expectThat(
                SmartPlugStateComparator.compare(
                    current = measured,
                    received = received,
                ),
            ).isEqualTo(
                EntityStateComparator.Result.CapabilitiesChanged(
                    listOf(power),
                ),
            )
        }

        test(name = "Receiving changed energy without power should report only the new energy") {
            val energy = MeasureEnergy(current = 55.wattHours)
            val received = energyOnly.copy(energy = optional(energy))

            expectThat(
                SmartPlugStateComparator.compare(
                    current = measured,
                    received = received,
                ),
            ).isEqualTo(
                EntityStateComparator.Result.CapabilitiesChanged(
                    listOf(energy),
                ),
            )
        }

        test(name = "Discovering power should retain previously supported energy") {
            expectThat(
                SmartPlugStateComparator.compare(
                    current = energyOnly,
                    received = powerOnly,
                ),
            ).isEqualTo(
                EntityStateComparator.Result.DiscoveryRequired(
                    state = measured,
                ),
            )
        }

        test(name = "Discovering energy should retain previously supported power") {
            expectThat(
                SmartPlugStateComparator.compare(
                    current = powerOnly,
                    received = energyOnly,
                ),
            ).isEqualTo(
                EntityStateComparator.Result.DiscoveryRequired(
                    state = measured,
                ),
            )
        }
    }
}
