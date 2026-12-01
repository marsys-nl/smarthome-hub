package network.marsys.smarthome.hub.feature.entity.domain.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isFalse
import dev.nmarsman.expect.assertions.isTrue
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Camera
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light.State.Known
import network.marsys.smarthome.domain.unit.fraction
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityBecameUnavailable
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.internal.EntityActionSatisfaction.satisfiedBy
import kotlin.time.Instant

val EntityActionSatisfactionTest by testSuite(
    name = "Entity action satisfaction tests",
) {
    val fixture = EntityActionSatisfactionFixture

    testSuite(
        name = "On-off action satisfaction",
    ) {
        test(name = "An on action should be satisfied by an on capability update") {
            expectThat(
                subject = fixture.on.satisfiedBy(
                    event = fixture.updated(on = true),
                ),
            ).isTrue()
        }

        test(name = "An on action should not be satisfied by an off capability update") {
            expectThat(
                subject = fixture.on.satisfiedBy(
                    event = fixture.updated(on = false),
                ),
            ).isFalse()
        }

        test(name = "An off action should be satisfied by an off capability update") {
            expectThat(
                subject = fixture.off.satisfiedBy(
                    event = fixture.updated(on = false),
                ),
            ).isTrue()
        }

        test(name = "An off action should not be satisfied by an on capability update") {
            expectThat(
                subject = fixture.off.satisfiedBy(
                    event = fixture.updated(on = true),
                ),
            ).isFalse()
        }

        test(name = "An on action should be satisfied by a discovered on state") {
            expectThat(
                subject = fixture.on.satisfiedBy(
                    event = fixture.discovered(on = true),
                ),
            ).isTrue()
        }

        test(name = "An on action should not be satisfied by a discovered off state") {
            expectThat(
                subject = fixture.on.satisfiedBy(
                    event = fixture.discovered(on = false),
                ),
            ).isFalse()
        }

        test(name = "An off action should be satisfied by a discovered off state") {
            expectThat(
                subject = fixture.off.satisfiedBy(
                    event = fixture.discovered(on = false),
                ),
            ).isTrue()
        }

        test(name = "An off action should not be satisfied by a discovered on state") {
            expectThat(
                subject = fixture.off.satisfiedBy(
                    event = fixture.discovered(on = true),
                ),
            ).isFalse()
        }

        test(name = "An on action should not be satisfied by an unrelated capability update") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = Brightness(current = 75.0.percent),
                occurredAt = fixture.observedAt,
            )

            expectThat(subject = fixture.on.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An unsupported action should not be satisfied by a capability update") {
            expectThat(
                subject = fixture.brightness.satisfiedBy(
                    event = fixture.updated(on = true),
                ),
            ).isFalse()
        }

        test(name = "An unsupported action should not be satisfied by a discovered state") {
            expectThat(
                subject = fixture.brightness.satisfiedBy(
                    event = fixture.discovered(on = true),
                ),
            ).isFalse()
        }

        test(name = "An action should not be satisfied by a provisioned event") {
            expectThat(subject = fixture.on.satisfiedBy(event = fixture.provisioned))
                .isFalse()
        }

        test(name = "An action should not be satisfied by an unavailable event") {
            val event = EntityBecameUnavailable(
                identifier = fixture.identifier,
                occurredAt = fixture.observedAt,
            )

            expectThat(subject = fixture.on.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An action should not be satisfied by an action accepted event") {
            expectThat(
                subject = fixture.on.satisfiedBy(
                    event = fixture.accepted(),
                ),
            ).isFalse()
        }

        test(name = "An action should not be satisfied by an action completed event") {
            val event = fixture.completed(
                accepted = fixture.accepted(),
            )

            expectThat(subject = fixture.on.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An action should not be satisfied by an action failed event") {
            val event = fixture.failed(
                accepted = fixture.accepted(),
            )

            expectThat(subject = fixture.on.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An on action should not be satisfied by a discovered camera state") {
            val event = EntityDiscovered(
                identifier = fixture.identifier,
                state = Camera.State.Known(
                    onOff = required(OnOff(current = false)),
                ),
                occurredAt = fixture.observedAt,
            )

            expectThat(subject = fixture.on.satisfiedBy(event = event))
                .isFalse()
        }
    }

    testSuite(
        name = "Brightness action satisfaction",
    ) {
        test(name = "A matching brightness update should satisfy the action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = Brightness(current = 75.percent),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isTrue()
        }

        test(name = "A brightness update expressed in an equivalent unit should satisfy the action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = Brightness(current = 0.75.fraction),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isTrue()
        }

        test(name = "A different brightness update should not satisfy the action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = Brightness(current = 50.percent),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An approximately equal brightness update should not satisfy the action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = Brightness(current = 75.197.percent),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An on off update should not satisfy a brightness action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = OnOff(current = true),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "A discovered state with matching brightness should satisfy the action") {
            val event = EntityDiscovered(
                identifier = fixture.identifier,
                state = Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(Brightness(current = 0.75.fraction)),
                ),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isTrue()
        }

        test(name = "A discovered state with different brightness should not satisfy the action") {
            val event = EntityDiscovered(
                identifier = fixture.identifier,
                state = Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(Brightness(current = 50.percent)),
                ),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "A discovered state without brightness should not satisfy the action") {
            val event = EntityDiscovered(
                identifier = fixture.identifier,
                state = Known(
                    onOff = required(OnOff(current = true)),
                    brightness = Capability.Unsupported,
                ),
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isFalse()
        }

        test(name = "An accepted event should not satisfy the action") {
            val event = EntityActionAccepted(
                action = fixture.brightness,
                occurredAt = fixture.observedAt,
            )

            expectThat(fixture.brightness.satisfiedBy(event = event))
                .isFalse()
        }
    }

    testSuite(name = "Contextual action satisfaction") {
        test(name = "An update with a matching context should satisfy the action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = OnOff(
                    current = true,
                    context = Channel(1),
                ),
                occurredAt = fixture.observedAt,
            )

            val action = fixture.on.copy(
                context = Channel(1),
            )

            expectThat(action.satisfiedBy(event = event))
                .isTrue()
        }

        test(name = "An update with a different context should not satisfy the action") {
            val event = CapabilityUpdated(
                identifier = fixture.identifier,
                capability = OnOff(
                    current = true,
                    context = Channel(2),
                ),
                occurredAt = fixture.observedAt,
            )

            val action = fixture.on.copy(
                context = Channel(1),
            )

            expectThat(action.satisfiedBy(event = event))
                .isFalse()
        }
    }

    test(name = "A capability update should not satisfy a non-stateful action") {
        val identifier = EntityIdentifier("system.host")

        val action = Restart(entity = identifier)

        val event = CapabilityUpdated(
            identifier = identifier,
            capability = OnOff(current = true),
            occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
        )

        expectThat(action.satisfiedBy(event = event))
            .isFalse()
    }
}

private data class Channel(val number: Int) : Capability.Context.Element {
    override val key: Capability.Context.Key<*>
        get() = Key

    data object Key : Capability.Context.Key<Channel>
}

private data class Restart(
    override val entity: EntityIdentifier,
) : Entity.Action
