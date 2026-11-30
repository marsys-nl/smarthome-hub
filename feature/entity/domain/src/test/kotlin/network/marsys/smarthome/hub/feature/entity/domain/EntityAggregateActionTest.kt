package network.marsys.smarthome.hub.feature.entity.domain

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.internal.EntityActionSatisfactionFixture
import kotlin.time.Clock

val EntityAggregateActionTest by testSuite(
    name = "Entity aggregate action tests",
) {
    val identifier = EntityIdentifier("light.living-room")

    test(name = "Applying an entity action with a matching identifier should return an accepted decision") {
        val action = OnOff.Toggle.On(entity = identifier)
        val history = listOf(
            EntityProvisioned(
                identifier = identifier,
                type = Light,
                naming = Light.naming(),
            ),
        )

        val aggregate = EntityAggregate(history = history)

        expectThat(aggregate.apply(action))
            .isA<EntityActionDecision.Accepted>()
    }

    test(name = "Applying an entity action that is also pending return a rejected decision") {
        val action = OnOff.Toggle.Off(entity = identifier)
        val history = listOf(
            EntityProvisioned(
                identifier = identifier,
                type = Light,
                naming = Light.naming(),
            ),
            EntityDiscovered(
                identifier = identifier,
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(null),
                ),
            ),
            EntityActionAccepted(
                action = action,
                occurredAt = Clock.System.now(),
            ),
        )

        val aggregate = EntityAggregate(history = history)

        expectThat(aggregate.apply(action))
            .isA<EntityActionDecision.Rejected>()
            .get(EntityActionDecision.Rejected::reason)
            .isA<EntityActionDecision.Reason.DuplicateAction>()
    }

    test(name = "Applying an entity action that doesn't pass validation returns a rejected decision") {
        val action = OnOff.Toggle.Off(entity = EntityIdentifier("light.kitchen"))
        val history = listOf(
            EntityProvisioned(
                identifier = identifier,
                type = Light,
                naming = Light.naming(),
            ),
            EntityDiscovered(
                identifier = identifier,
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(null),
                ),
            ),
        )

        val aggregate = EntityAggregate(history = history)

        expectThat(aggregate.apply(action))
            .isA<EntityActionDecision.Rejected>()
    }

    testSuite(
        name = "Completing entity actions",
    ) {
        val fixture = EntityActionSatisfactionFixture

        test(name = "Completing actions without pending actions should not produce events") {
            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                ),
            )

            expectThat(
                subject = aggregate.completeActionsFor(
                    event = fixture.updated(on = true),
                ),
            ).isEmpty()
        }

        test(name = "Completing a satisfied on action should produce a completed event") {
            val accepted = fixture.accepted(action = fixture.on)
            val event = fixture.updated(on = true)

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                    fixture.discovered(on = true),
                ),
            )

            expectThat(subject = aggregate.completeActionsFor(event = event))
                .containsExactly(
                    fixture.completed(accepted = accepted),
                )
        }

        test(name = "Completing a satisfied off action should produce a completed event") {
            val accepted = fixture.accepted(action = fixture.off)

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                ),
            )

            expectThat(
                subject = aggregate.completeActionsFor(
                    event = fixture.updated(on = false),
                ),
            ).containsExactly(
                fixture.completed(accepted = accepted),
            )
        }

        test(name = "Completing an unsatisfied action should not produce events") {
            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    fixture.accepted(action = fixture.on),
                ),
            )

            expectThat(
                subject = aggregate.completeActionsFor(
                    event = fixture.updated(on = false),
                ),
            ).isEmpty()
        }

        test(name = "Completing an already completed action should not produce events") {
            val accepted = fixture.accepted()

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                    fixture.completed(accepted = accepted),
                ),
            )

            expectThat(
                subject = aggregate.completeActionsFor(
                    event = fixture.updated(on = true),
                ),
            ).isEmpty()
        }

        test(name = "Completing an already failed action should not produce events") {
            val accepted = fixture.accepted()

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                    fixture.failed(accepted = accepted),
                ),
            )

            expectThat(
                subject = aggregate.completeActionsFor(
                    event = fixture.updated(on = true),
                ),
            ).isEmpty()
        }

        test(name = "Completing actions using an event for another entity should not produce events") {
            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    fixture.accepted(),
                ),
            )

            val event = fixture.updated(
                on = true,
                identifier = EntityIdentifier("light.living-room"),
            )

            expectThat(subject = aggregate.completeActionsFor(event = event))
                .isEmpty()
        }

        test(name = "Completing actions using an event older than the accepted action should not produce events") {
            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    fixture.accepted(),
                ),
            )

            val event = fixture.updated(
                on = true,
                occurredAt = fixture.earlierAt,
            )

            expectThat(subject = aggregate.completeActionsFor(event = event))
                .isEmpty()
        }

        test(name = "Completing an action using an event with the same timestamp should produce a completed event") {
            val accepted = fixture.accepted()

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                ),
            )

            val event = fixture.updated(
                on = true,
                occurredAt = fixture.acceptedAt,
            )

            expectThat(
                subject = aggregate.completeActionsFor(event = event),
            ).isEqualTo(
                listOf(
                    fixture.completed(
                        accepted = accepted,
                        occurredAt = fixture.acceptedAt,
                    ),
                ),
            )
        }

        test(name = "Completing actions using a discovered state should produce completed events") {
            val accepted = fixture.accepted()
            val event = fixture.discovered(on = true)

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                    event,
                ),
            )

            expectThat(subject = aggregate.completeActionsFor(event = event))
                .containsExactly(
                    fixture.completed(accepted = accepted),
                )
        }

        test(name = "Completing actions should only produce events for satisfied actions") {
            val on = fixture.accepted(action = fixture.on)
            val off = fixture.accepted(action = fixture.off)
            val brightness = fixture.accepted(action = fixture.brightness)

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    on,
                    off,
                    brightness,
                ),
            )

            expectThat(
                subject = aggregate.completeActionsFor(
                    event = fixture.updated(on = true),
                ),
            ).containsExactly(
                fixture.completed(accepted = on),
            )
        }

        test(name = "Completing an action should preserve the original accepted event") {
            val accepted = fixture.accepted(
                occurredAt = fixture.acceptedAt,
            )

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                ),
            )

            val completed = aggregate.completeActionsFor(
                event = fixture.updated(on = true),
            ).single()

            expectThat(completed.accepted)
                .isEqualTo(accepted)
        }

        test(name = "Completing an action should use the timestamp of the observed event") {
            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    fixture.accepted(),
                ),
            )

            val event = fixture.updated(
                on = true,
                occurredAt = fixture.observedAt,
            )

            val completed = aggregate.completeActionsFor(
                event = event,
            ).single()

            expectThat(completed.occurredAt)
                .isEqualTo(event.occurredAt)
        }

        test(name = "Determining completed actions should not modify pending actions") {
            val accepted = fixture.accepted()

            val aggregate = EntityAggregate(
                history = listOf(
                    fixture.provisioned,
                    accepted,
                ),
            )

            val pending = aggregate.pending.toList()

            aggregate.completeActionsFor(
                event = fixture.updated(on = true),
            )

            expectThat(aggregate.pending)
                .isEqualTo(pending)
        }
    }
}
