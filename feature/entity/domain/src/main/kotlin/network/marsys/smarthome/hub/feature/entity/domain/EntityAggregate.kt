package network.marsys.smarthome.hub.feature.entity.domain

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.domain.action.PendingAction
import network.marsys.smarthome.hub.feature.entity.domain.decider.EntityActionValidator
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionEvent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.entity.domain.internal.EntityActionSatisfaction.satisfiedBy
import network.marsys.smarthome.hub.feature.entity.domain.reducer.EntityActionReducer
import network.marsys.smarthome.hub.feature.entity.domain.reducer.EntityReducer
import kotlin.time.Clock
import kotlin.time.Instant

class EntityAggregate(
    history: Collection<Event>,
) {
    val entity: Entity =
        EntityReducer.reduce(history = history)

    val pending: List<PendingAction> =
        EntityActionReducer.reduce(
            history = history
                .filterIsInstance<EntityActionEvent>(),
        )

    fun apply(
        action: Entity.Action,
        occurredAt: Instant = Clock.System.now(),
    ): EntityActionDecision {
        if (pending.any { it.action == action }) {
            return EntityActionDecision.Rejected(
                reason = EntityActionDecision.Reason.DuplicateAction,
            )
        }

        val conflicting = pending.filter {
            it.action.conflictsWith(other = action)
        }

        when (val validation = EntityActionValidator.validate(entity, action)) {
            is EntityActionValidation.Rejected ->
                if (
                    validation.reason != EntityActionDecision.Reason.DuplicateState ||
                    conflicting.isEmpty()
                ) {
                    return EntityActionDecision.Rejected(
                        reason = validation.reason,
                    )
                }

            is EntityActionValidation.Accepted -> Unit
        }

        return EntityActionDecision.Accepted(
            accepted = EntityActionAccepted(
                action = action,
                occurredAt = occurredAt,
            ),
            superseded = conflicting.map { pending ->
                EntityActionSuperseded(
                    accepted = EntityActionAccepted(
                        action = pending.action,
                        occurredAt = pending.acceptedAt,
                    ),
                    occurredAt = occurredAt,
                )
            },
        )
    }

    fun completeActionsFor(event: Event): List<EntityActionCompleted> {
        if (event.identifier != entity.identifier) {
            return emptyList()
        }

        return pending
            .filter { pending ->
                pending.acceptedAt <= event.occurredAt &&
                    pending.action.satisfiedBy(event = event)
            }
            .map { pending ->
                EntityActionCompleted(
                    accepted = EntityActionAccepted(
                        action = pending.action,
                        occurredAt = pending.acceptedAt,
                    ),
                    occurredAt = event.occurredAt,
                )
            }
    }
}
