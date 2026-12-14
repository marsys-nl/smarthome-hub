package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeWindowDetectionMapperTest by testSuite(
    name = "Zigbee window detection mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Binary(
        access = ZigbeeCapabilityAccess(7),
        name = "open_window",
        property = "open_window",
        valueOn = JsonPrimitive("ON"),
        valueOff = JsonPrimitive("OFF"),
    )

    listOf(
        "ON" to true,
        "OFF" to false,
    ).forEach { (value, expected) ->
        test(name = "Mapping window detection value $value should return $expected") {
            val state = mapOf(
                "open_window" to JsonPrimitive(value),
            )

            expectThat(
                ZigbeeWindowDetectionMapper.map(capability, state),
            ).isEqualTo(
                WindowDetection(current = expected),
            )
        }
    }

    test(name = "Mapping an unknown window detection value should return null") {
        val state = mapOf(
            "open_window" to JsonPrimitive("UNKNOWN"),
        )

        expectThat(
            ZigbeeWindowDetectionMapper.map(capability, state),
        ).isNull()
    }

    test(name = "Mapping a missing window detection value should return null") {
        expectThat(
            ZigbeeWindowDetectionMapper.map(capability, emptyMap()),
        ).isNull()
    }

    test(name = "Mapping a non-settable window detection should return a read-only capability") {
        val capability = capability.copy(
            access = ZigbeeCapabilityAccess(5),
        )

        val state = mapOf(
            "open_window" to JsonPrimitive("ON"),
        )

        expectThat(
            ZigbeeWindowDetectionMapper.map(capability, state),
        ).isEqualTo(
            WindowDetection(
                current = true,
                control = Control.ReadOnly,
            ),
        )
    }
}
