package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeThermostatStatusMapperTest by testSuite(
    name = "Zigbee thermostat status mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Enum(
        access = ZigbeeCapabilityAccess(5),
        name = "running_state",
        property = "running_state",
        values = listOf("idle", "heat"),
    )

    listOf(
        "idle" to ThermostatStatus.Status.Idle,
        "heat" to ThermostatStatus.Status.Heating,
    ).forEach { (value, expected) ->
        test(name = "Mapping running state $value should return $expected") {
            val state = mapOf(
                "running_state" to JsonPrimitive(value),
            )

            expectThat(
                ZigbeeThermostatStatusMapper.map(capability, state),
            ).isEqualTo(
                ThermostatStatus(
                    current = expected,
                    control = Control.ReadOnly,
                ),
            )
        }
    }

    test(name = "Mapping an unknown running state should return null") {
        val state = mapOf(
            "running_state" to JsonPrimitive("unknown"),
        )

        expectThat(
            ZigbeeThermostatStatusMapper.map(capability, state),
        ).isNull()
    }

    test(name = "Mapping a missing running state should return null") {
        expectThat(
            ZigbeeThermostatStatusMapper.map(capability, emptyMap()),
        ).isNull()
    }
}
