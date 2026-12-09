package network.marsys.smarthome.hub.feature.entity.domain

import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionEvent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded

sealed interface EntityActionDecision {
    data class Accepted(
        val accepted: EntityActionAccepted,
        val superseded: List<EntityActionSuperseded> = emptyList(),
    ) : EntityActionDecision {
        val events: List<EntityActionEvent>
            get() = superseded + accepted
    }

    data class Rejected(
        val reason: Reason,
    ) : EntityActionDecision

    sealed interface Reason {
        data object DuplicateAction : Reason
        data object DuplicateState : Reason
        data object MismatchedEntity : Reason
        data object ReadOnly : Reason
        data object UnknownState : Reason
        data object Unsupported : Reason
    }
}
