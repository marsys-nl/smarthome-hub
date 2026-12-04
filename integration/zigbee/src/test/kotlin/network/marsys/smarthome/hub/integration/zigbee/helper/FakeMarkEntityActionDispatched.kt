package network.marsys.smarthome.hub.integration.zigbee.helper

import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.MarkEntityActionDispatched
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import kotlin.time.Instant

internal class FakeMarkEntityActionDispatched : MarkEntityActionDispatched {
    val dispatched = mutableListOf<Dispatch>()

    override fun dispatched(
        accepted: EntityActionAccepted,
        dispatchedAt: Instant,
    ) {
        dispatched += Dispatch(
            accepted = accepted,
            dispatchedAt = dispatchedAt,
        )
    }

    data class Dispatch(
        val accepted: EntityActionAccepted,
        val dispatchedAt: Instant,
    )
}
