package network.marsys.smarthome.hub.feature.entity.application.internal

import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFinished

fun interface FinishEntityAction {
    fun finish(event: EntityActionFinished)
}
