package network.marsys.smarthome.hub.feature.entity.application.internal

import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed

fun interface RegisterEntityAction {
    fun register(
        decision: EntityActionDecision.Accepted,
        onTimeout: suspend (EntityActionFailed) -> Unit,
    )
}
