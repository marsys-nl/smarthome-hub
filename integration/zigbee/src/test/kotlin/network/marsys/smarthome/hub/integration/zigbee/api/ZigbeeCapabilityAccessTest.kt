package network.marsys.smarthome.hub.integration.zigbee.api

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo

val ZigbeeCapabilityAccessTest by testSuite(
    name = "Zigbee capability access tests",
) {
    val scenarios = listOf(
        Scenario(0, state = false, set = false, get = false),
        Scenario(1, state = true, set = false, get = false),
        Scenario(2, state = false, set = true, get = false),
        Scenario(3, state = true, set = true, get = false),
        Scenario(4, state = false, set = false, get = true),
        Scenario(5, state = true, set = false, get = true),
        Scenario(6, state = false, set = true, get = true),
        Scenario(7, state = true, set = true, get = true),
    )

    scenarios.forEach { scenario ->
        test(name = "Access ${scenario.value} should expose the correct permissions") {
            val access = ZigbeeCapabilityAccess(scenario.value)

            expectThat(access.state)
                .isEqualTo(scenario.state)

            expectThat(access.set)
                .isEqualTo(scenario.set)

            expectThat(access.get)
                .isEqualTo(scenario.get)
        }
    }

    test(name = "Unknown access bits should not affect known permissions") {
        val access = ZigbeeCapabilityAccess(0b1111)

        expectThat(access.state)
            .isEqualTo(true)

        expectThat(access.set)
            .isEqualTo(true)

        expectThat(access.get)
            .isEqualTo(true)
    }

    test(name = "Unknown access bits should not enable known permissions") {
        val access = ZigbeeCapabilityAccess(0b1000)

        expectThat(access.state)
            .isEqualTo(false)

        expectThat(access.set)
            .isEqualTo(false)

        expectThat(access.get)
            .isEqualTo(false)
    }
}

private data class Scenario(
    val value: Int,
    val state: Boolean,
    val set: Boolean,
    val get: Boolean,
)
