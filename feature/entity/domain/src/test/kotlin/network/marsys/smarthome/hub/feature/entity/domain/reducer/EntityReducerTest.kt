package network.marsys.smarthome.hub.feature.entity.domain.reducer

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isFalse
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

val EntityReducerTest by testSuite(
    name = "Entity reducer tests",
) {
    testSuite(
        name = "Reducing entity action related events",
    ) {
        val identifier = EntityIdentifier("light.living-room")

        val provisioned = EntityProvisioned(
            identifier = identifier,
            type = Light,
            naming = Light.naming(),
        )

        val discovered = EntityDiscovered(
            identifier = identifier,
            state = Light.State.Known(
                onOff = required(OnOff(current = false)),
                brightness = optional(null),
            ),
        )

        val accepted = EntityActionAccepted(
            action = OnOff.Toggle.On(
                entity = identifier,
            ),
            occurredAt = Clock.System.now(),
        )

        test(name = "Reducing entity action accepted event should not change the entity state - unknown state") {
            val provisioned = EntityProvisioned(
                identifier = identifier,
                type = Light,
                naming = Light.naming(),
            )

            expectThat(EntityReducer.reduce(listOf(provisioned, accepted)))
                .isA<Light>()
                .get(Light::state)
                .isA<Light.State.Unknown>()
        }

        test(name = "Reducing entity action accepted event should not change the entity state - known state") {
            expectThat(EntityReducer.reduce(listOf(provisioned, discovered, accepted)))
                .isA<Light>()
                .get(Light::state)
                .isA<Light.State.Known>()
                .get(Light.State.Known::onOff)
                .isA<Capability.Required<OnOff>>()
                .get(Capability.Required<OnOff>::value)
                .get(OnOff::current)
                .isFalse()
        }
    }

    testSuite(
        name = "Reducing entity rediscovery events",
    ) {
        test(name = "Rediscovering an entity should replace its state while preserving its identity") {
            val identifier = EntityIdentifier("light.living-room")
            val naming = Light.naming()

            val provisioned = EntityProvisioned(
                identifier = identifier,
                type = Light,
                naming = naming,
            )

            val discovered = EntityDiscovered(
                identifier = identifier,
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(Brightness(current = 50.percent)),
                ),
            )

            val rediscovered = EntityDiscovered(
                identifier = identifier,
                state = Light.State.Known(
                    onOff = required(
                        value = OnOff(
                            current = false,
                            control = Capability.Control.ReadOnly,
                        ),
                        origin = Capability.Origin.Computed,
                    ),
                    brightness = optional(null),
                ),
                occurredAt = discovered.occurredAt + 1.seconds,
            )

            val original = EntityReducer.reduce(
                history = listOf(
                    provisioned,
                    discovered,
                ),
            )

            val updated = EntityReducer.reduce(
                history = listOf(
                    provisioned,
                    discovered,
                    rediscovered,
                ),
            )

            expectThat(updated)
                .isA<Light>()
                .with(Light::identifier) {
                    isEqualTo(identifier)
                }
                .with(Light::naming) {
                    isEqualTo(naming)
                }
                .with(Light::zone) {
                    isEqualTo(original.zone)
                }
                .with(Light::type) {
                    isEqualTo(Light)
                }
                .with(Light::state) {
                    isEqualTo(rediscovered.state)
                }
        }
    }
}
