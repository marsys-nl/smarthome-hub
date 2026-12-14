package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeThermostatModeMapperTest by testSuite(
    name = "Zigbee thermostat mode mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(7),
        name = "system_mode",
        property = "system_mode",
        values = listOf("off", "heat", "auto"),
    )

    capability.values.forEach { value ->
        test(name = "Mapping system mode $value should return read-only heat mode") {
            val state = mapOf(
                "system_mode" to JsonPrimitive(value),
            )

            expectThat(
                ZigbeeThermostatModeMapper.map(capability, state),
            ).isEqualTo(
                ThermostatMode(
                    current = ThermostatMode.Mode.Heat,
                    control = Control.ReadOnly,
                    configuration = ThermostatMode.Configuration(
                        supported = setOf(ThermostatMode.Mode.Heat),
                    ),
                ),
            )
        }
    }

    test(name = "Mapping an unknown system mode should return null") {
        val state = mapOf(
            "system_mode" to JsonPrimitive("unknown"),
        )

        expectThat(
            ZigbeeThermostatModeMapper.map(capability, state),
        ).isNull()
    }

    test(name = "Mapping a missing system mode should return null") {
        expectThat(
            ZigbeeThermostatModeMapper.map(capability, emptyMap()),
        ).isNull()
    }
}
