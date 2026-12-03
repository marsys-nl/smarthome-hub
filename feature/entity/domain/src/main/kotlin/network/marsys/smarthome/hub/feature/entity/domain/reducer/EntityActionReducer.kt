package network.marsys.smarthome.hub.feature.entity.domain.reducer

import network.marsys.smarthome.hub.feature.entity.domain.action.PendingAction
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionEvent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFinished

object EntityActionReducer {
    fun reduce(
        history: Collection<EntityActionEvent>,
    ): List<PendingAction> =
        history.fold(emptyList()) { pending, event ->
            when (event) {
                is EntityActionAccepted ->
                    pending + PendingAction(
                        action = event.action,
                        acceptedAt = event.occurredAt,
                    )

                is EntityActionFinished ->
                    pending.filterNot { pending ->
                        pending.action == event.accepted.action &&
                            pending.acceptedAt == event.accepted.occurredAt
                    }
            }
        }
}
