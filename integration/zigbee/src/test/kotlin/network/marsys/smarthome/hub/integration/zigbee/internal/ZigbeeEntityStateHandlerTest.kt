package network.marsys.smarthome.hub.integration.zigbee.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.integration.application.comparison.EntityStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.LightStateComparator
import network.marsys.smarthome.hub.integration.zigbee.helper.lightDevice
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state.ZigbeeLightStateMapper

val ZigbeeEntityStateHandlerTest by testSuite(
    name = "Zigbee entity state handler tests",
) {
    val identifier = EntityIdentifier("light.living-room")
    val device = lightDevice()

    val knownState = Light.State.Known(
        onOff = required(OnOff(current = true)),
        brightness = optional(Brightness(current = 50.percent)),
    )

    val entity = Light(
        identifier = identifier,
        naming = Light.naming(),
        state = knownState,
    )

    val (type, handler) = stateHandlerFor(
        type = Light,
        mapper = ZigbeeLightStateMapper,
        comparator = LightStateComparator,
    )

    val completeState = mapOf(
        "state" to JsonPrimitive("ON"),
        "brightness" to JsonPrimitive(127),
    )

    test(name = "The state handler should be associated with the provided entity type") {
        expectThat(type)
            .isEqualTo(Light)
    }

    test(name = "Evaluating an unknown entity should require discovery") {
        val unknown = Light(
            identifier = identifier,
            naming = Light.naming(),
            state = Light.State.Unknown,
        )

        expectThat(
            handler.evaluate(
                entity = unknown,
                device = device,
                changes = completeState,
                merged = completeState,
            ),
        ).isEqualTo(
            ZigbeeEntityStateHandler.Result(
                comparison = EntityStateComparator.Result.DiscoveryRequired(
                    state = knownState,
                ),
                capabilities = listOf(
                    OnOff(current = true),
                    Brightness(current = 50.percent),
                ),
            ),
        )
    }

    test(name = "State comparison should use the merged device state") {
        val changes = mapOf(
            "brightness" to JsonPrimitive(254),
        )

        expectThat(
            handler.evaluate(
                entity = entity,
                device = device,
                changes = changes,
                merged = completeState + changes,
            ),
        ).isEqualTo(
            ZigbeeEntityStateHandler.Result(
                comparison = EntityStateComparator.Result.CapabilitiesChanged(
                    capabilities = listOf(
                        Brightness(current = 100.percent),
                    ),
                ),
                capabilities = listOf(
                    Brightness(current = 100.percent),
                ),
            ),
        )
    }

    test(name = "An unchanged state should still provide capabilities") {
        expectThat(
            handler.evaluate(
                entity = entity,
                device = device,
                changes = completeState,
                merged = completeState,
            ),
        ).isEqualTo(
            ZigbeeEntityStateHandler.Result(
                comparison = EntityStateComparator.Result.Unchanged,
                capabilities = listOf(
                    OnOff(current = true),
                    Brightness(current = 50.percent),
                ),
            ),
        )
    }

    test(name = "Cached capabilities should not be included in the resulting capabilities") {
        val changes = mapOf(
            "state" to JsonPrimitive("ON"),
        )

        expectThat(
            handler.evaluate(
                entity = entity,
                device = device,
                changes = changes,
                merged = completeState,
            ),
        ).isEqualTo(
            ZigbeeEntityStateHandler.Result(
                comparison = EntityStateComparator.Result.Unchanged,
                capabilities = listOf(
                    OnOff(current = true),
                ),
            ),
        )
    }

    test(name = "Capabilities should be available when state mapping fails") {
        val changes = mapOf(
            "brightness" to JsonPrimitive(127),
        )

        expectThat(
            handler.evaluate(
                entity = entity,
                device = device,
                changes = changes,
                merged = changes,
            ),
        ).isEqualTo(
            ZigbeeEntityStateHandler.Result(
                comparison = null,
                capabilities = listOf(
                    Brightness(current = 50.percent),
                ),
            ),
        )
    }

    test(name = "Evaluating an entity of a different type should return null") {
        val thermostat = Thermostat(
            identifier = identifier,
            naming = Thermostat.naming(),
            state = Thermostat.State.Unknown,
        )

        expectThat(
            handler.evaluate(
                entity = thermostat,
                device = device,
                changes = completeState,
                merged = completeState,
            ),
        ).isEqualTo(null)
    }
}
