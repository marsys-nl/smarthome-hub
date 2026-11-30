package network.marsys.smarthome.hub.feature.entity.domain

import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted

sealed interface EntityActionDecision {
    data class Accepted(
        val accepted: EntityActionAccepted,
    ) : EntityActionDecision

    data class Rejected(
        val reason: Reason,
    ) : EntityActionDecision

    sealed interface Reason {
        data object DuplicateAction : Reason
        data object DuplicateState : Reason
        data object MismatchedEntity : Reason
        data object Unsupported : Reason
    }
}
