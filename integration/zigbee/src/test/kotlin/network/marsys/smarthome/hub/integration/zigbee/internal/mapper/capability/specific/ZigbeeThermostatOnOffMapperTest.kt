package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.specific

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeThermostatOnOffMapperTest by testSuite(
    name = "Zigbee thermostat on/off mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(7),
        name = "system_mode",
        property = "system_mode",
        values = listOf("off", "heat", "auto"),
    )

    testSuite(
        name = "Mapping values",
    ) {
        listOf(
            "off" to false,
            "heat" to true,
            "auto" to true,
        ).forEach { (value, expected) ->
            test(name = "Mapping system mode $value should return OnOff with value $expected") {
                val state = mapOf(
                    "system_mode" to JsonPrimitive(value),
                )

                expectThat(
                    ZigbeeThermostatOnOffMapper.map(capability, state),
                ).isEqualTo(
                    OnOff(current = expected),
                )
            }
        }

        test(name = "Mapping an unknown system mode should return null") {
            val state = mapOf(
                "system_mode" to JsonPrimitive("unknown"),
            )

            expectThat(
                ZigbeeThermostatOnOffMapper.map(capability, state),
            ).isNull()
        }

        test(name = "Mapping a missing system mode should return null") {
            expectThat(
                ZigbeeThermostatOnOffMapper.map(capability, emptyMap()),
            ).isNull()
        }
    }

    test(name = "Mapping a non-settable system mode should return a read-only capability") {
        val capability = capability.copy(
            access = ZigbeeCapabilityAccess(5),
        )

        val state = mapOf(
            "system_mode" to JsonPrimitive("heat"),
        )

        expectThat(
            ZigbeeThermostatOnOffMapper.map(capability, state),
        ).isEqualTo(
            OnOff(
                current = true,
                control = Control.ReadOnly,
            ),
        )
    }
}
