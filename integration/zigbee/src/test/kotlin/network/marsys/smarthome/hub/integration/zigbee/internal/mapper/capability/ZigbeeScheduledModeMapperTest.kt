package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeScheduledModeMapperTest by testSuite(
    name = "Zigbee scheduled mode mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(7),
        name = "system_mode",
        property = "system_mode",
        values = listOf("off", "heat", "auto"),
    )

    testSuite(name = "Mapping values") {
        listOf(
            "off" to false,
            "heat" to false,
            "auto" to true,
        ).forEach { (value, expected) ->
            test(name = "Mapping system mode $value should return ScheduledMode with value $expected") {
                val state = mapOf(
                    "system_mode" to JsonPrimitive(value),
                )

                expectThat(
                    ZigbeeScheduledModeMapper.map(capability, state),
                ).isEqualTo(
                    ScheduledMode(current = expected),
                )
            }
        }

        test(name = "Mapping an unknown system mode should return null") {
            val state = mapOf(
                "system_mode" to JsonPrimitive("unknown"),
            )

            expectThat(
                ZigbeeScheduledModeMapper.map(capability, state),
            ).isNull()
        }

        test(name = "Mapping a missing system mode should return null") {
            expectThat(
                ZigbeeScheduledModeMapper.map(capability, emptyMap()),
            ).isNull()
        }

        test(name = "Mapping a system mode without auto support should return null") {
            val capability = capability.copy(
                values = listOf("off", "heat"),
            )

            val state = mapOf(
                "system_mode" to JsonPrimitive("heat"),
            )

            expectThat(
                ZigbeeScheduledModeMapper.map(capability, state),
            ).isNull()
        }
    }

    test(name = "Mapping a non-settable system mode should return a read-only capability") {
        val capability = capability.copy(
            access = ZigbeeCapabilityAccess(5),
        )

        val state = mapOf(
            "system_mode" to JsonPrimitive("auto"),
        )

        expectThat(
            ZigbeeScheduledModeMapper.map(capability, state),
        ).isEqualTo(
            ScheduledMode(
                current = true,
                control = Control.ReadOnly,
            ),
        )
    }
}
