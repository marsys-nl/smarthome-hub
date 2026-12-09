package network.marsys.smarthome.hub.feature.entity.domain

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.System
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.entity.domain.internal.EntityActionSatisfactionFixture
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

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
            EntityDiscovered(
                identifier = identifier,
                state = Light.State.Known(
                    onOff = required(OnOff(current = false)),
                    brightness = optional(null),
                ),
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

    test(name = "An unsupported action should be rejected") {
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

        val aggregate = EntityAggregate(
            history = history,
        )

        val action = Brightness.SetBrightness(
            entity = identifier,
            brightness = 80.percent,
            context = System.MemoryType.Total,
        )

        expectThat(aggregate.apply(action = action))
            .isEqualTo(
                EntityActionDecision.Rejected(
                    reason = EntityActionDecision.Reason.Unsupported,
                ),
            )
    }

    test(name = "An action matching the current state should be rejected when only unrelated actions are pending") {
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
                    brightness = optional(Brightness(current = 76.percent)),
                ),
            ),
        )

        val previous = EntityActionAccepted(
            action = OnOff.Toggle.Off(
                entity = identifier,
            ),
            occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
        )

        val aggregate = EntityAggregate(
            history = history + previous,
        )

        val action = Brightness.SetBrightness(
            entity = identifier,
            brightness = 76.percent,
        )

        expectThat(aggregate.apply(action = action))
            .isEqualTo(
                EntityActionDecision.Rejected(
                    reason = EntityActionDecision.Reason.DuplicateState,
                ),
            )
    }

    test(name = "An action matching the current state should supersede a conflicting pending action") {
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
                    brightness = optional(Brightness(current = 76.percent)),
                ),
            ),
        )

        val previous = EntityActionAccepted(
            action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 80.percent,
            ),
            occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
        )

        val aggregate = EntityAggregate(
            history = history + previous,
        )

        val action = Brightness.SetBrightness(
            entity = identifier,
            brightness = 76.percent,
        )

        val occurredAt = Instant.parse("2026-01-01T12:00:01Z")

        expectThat(
            aggregate.apply(
                action = action,
                occurredAt = occurredAt,
            ),
        ).isEqualTo(
            EntityActionDecision.Accepted(
                accepted = EntityActionAccepted(
                    action = action,
                    occurredAt = occurredAt,
                ),
                superseded = listOf(
                    EntityActionSuperseded(
                        accepted = previous,
                        occurredAt = occurredAt,
                    ),
                ),
            ),
        )
    }

    testSuite(
        name = "Superseding entity actions",
    ) {
        val history = listOf<Event>(
            EntityProvisioned(
                identifier = identifier,
                type = Light,
                naming = Light.naming(),
            ),
            EntityDiscovered(
                identifier = identifier,
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(Brightness(current = 76.percent)),
                ),
            ),
        )

        test(name = "Accepting a conflicting action should supersede the pending action") {
            val previous = EntityActionAccepted(
                action = Brightness.SetBrightness(
                    entity = identifier,
                    brightness = 80.percent,
                ),
                occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
            )

            val aggregate = EntityAggregate(
                history = history + previous,
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 70.percent,
            )

            val occurredAt = Instant.parse("2026-01-01T12:00:01Z")

            val decision = aggregate.apply(
                action = action,
                occurredAt = occurredAt,
            )

            expectThat(decision).isEqualTo(
                EntityActionDecision.Accepted(
                    accepted = EntityActionAccepted(
                        action = action,
                        occurredAt = occurredAt,
                    ),
                    superseded = listOf(
                        EntityActionSuperseded(
                            accepted = previous,
                            occurredAt = occurredAt,
                        ),
                    ),
                ),
            )
        }

        test(name = "An action matching the current state should be accepted when a conflicting action is pending") {
            val previous = EntityActionAccepted(
                action = Brightness.SetBrightness(
                    entity = identifier,
                    brightness = 80.percent,
                ),
                occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
            )

            val aggregate = EntityAggregate(
                history = history + previous,
            )

            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 76.percent,
            )

            val occurredAt = Instant.parse("2026-01-01T12:00:01Z")

            expectThat(
                aggregate.apply(
                    action = action,
                    occurredAt = occurredAt,
                ),
            ).isEqualTo(
                EntityActionDecision.Accepted(
                    accepted = EntityActionAccepted(
                        action = action,
                        occurredAt = occurredAt,
                    ),
                    superseded = listOf(
                        EntityActionSuperseded(
                            accepted = previous,
                            occurredAt = occurredAt,
                        ),
                    ),
                ),
            )
        }

        test(name = "An identical pending action should not be superseded") {
            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 80.percent,
            )

            val previous = EntityActionAccepted(
                action = action,
                occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
            )

            val aggregate = EntityAggregate(
                history = history + previous,
            )

            expectThat(aggregate.apply(action = action))
                .isEqualTo(
                    EntityActionDecision.Rejected(
                        reason = EntityActionDecision.Reason.DuplicateAction,
                    ),
                )
        }

        test(name = "Accepting an action should not supersede unrelated pending actions") {
            val previous = EntityActionAccepted(
                action = Brightness.SetBrightness(
                    entity = identifier,
                    brightness = 80.percent,
                ),
                occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
            )

            val aggregate = EntityAggregate(
                history = history + previous,
            )

            val action = OnOff.Toggle.Off(
                entity = identifier,
            )

            val occurredAt = Instant.parse("2026-01-01T12:00:01Z")

            expectThat(
                aggregate.apply(
                    action = action,
                    occurredAt = occurredAt,
                ),
            ).isEqualTo(
                EntityActionDecision.Accepted(
                    accepted = EntityActionAccepted(
                        action = action,
                        occurredAt = occurredAt,
                    ),
                ),
            )
        }

        test(name = "Only the latest brightness action should remain pending after consecutive adjustments") {
            var events = history.toList()

            val startedAt = Instant.parse("2026-01-01T12:00:00Z")
            val percentages = listOf(70, 60, 50, 60, 70, 76)

            percentages.forEachIndexed { index, percentage ->
                val action = Brightness.SetBrightness(
                    entity = identifier,
                    brightness = percentage.percent,
                )

                val aggregate = EntityAggregate(
                    history = events,
                )

                val decision = aggregate.apply(
                    action = action,
                    occurredAt = startedAt + index.seconds,
                )

                expectThat(decision)
                    .isA<EntityActionDecision.Accepted>()

                val accepted = decision as EntityActionDecision.Accepted

                events = events + accepted.events

                val updated = EntityAggregate(
                    history = events,
                )

                expectThat(updated.pending.map { it.action })
                    .isEqualTo(listOf(action))
            }

            val aggregate = EntityAggregate(
                history = events,
            )

            expectThat(aggregate.pending.map { it.action })
                .isEqualTo(
                    listOf(
                        Brightness.SetBrightness(
                            entity = identifier,
                            brightness = 76.percent,
                        ),
                    ),
                )
        }
    }
}
