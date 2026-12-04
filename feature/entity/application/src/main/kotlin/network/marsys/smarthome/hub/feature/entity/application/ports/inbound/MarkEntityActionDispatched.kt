package network.marsys.smarthome.hub.feature.entity.application.ports.inbound

import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import kotlin.time.Instant

fun interface MarkEntityActionDispatched {
    fun dispatched(accepted: EntityActionAccepted, dispatchedAt: Instant)
}
