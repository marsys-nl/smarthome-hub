package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeChildLockMapperTest by testSuite(
    name = "Zigbee child lock mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Binary(
        access = ZigbeeCapabilityAccess(7),
        name = "child_lock",
        property = "child_lock",
        valueOn = JsonPrimitive("LOCK"),
        valueOff = JsonPrimitive("UNLOCK"),
    )

    listOf(
        "LOCK" to true,
        "UNLOCK" to false,
    ).forEach { (value, expected) ->
        test(name = "Mapping child lock value $value should return $expected") {
            val state = mapOf(
                "child_lock" to JsonPrimitive(value),
            )

            expectThat(
                ZigbeeChildLockMapper.map(capability, state),
            ).isEqualTo(
                ChildLock(current = expected),
            )
        }
    }

    test(name = "Mapping an unknown child lock value should return null") {
        val state = mapOf(
            "child_lock" to JsonPrimitive("UNKNOWN"),
        )

        expectThat(
            ZigbeeChildLockMapper.map(capability, state),
        ).isNull()
    }

    test(name = "Mapping a missing child lock value should return null") {
        expectThat(
            ZigbeeChildLockMapper.map(capability, emptyMap()),
        ).isNull()
    }

    test(name = "Mapping a non-settable child lock should return a read-only capability") {
        val capability = capability.copy(
            access = ZigbeeCapabilityAccess(5),
        )

        val state = mapOf(
            "child_lock" to JsonPrimitive("LOCK"),
        )

        expectThat(
            ZigbeeChildLockMapper.map(capability, state),
        ).isEqualTo(
            ChildLock(
                current = true,
                control = Control.ReadOnly,
            ),
        )
    }
}
