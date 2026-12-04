package network.marsys.smarthome.hub.feature.entity.application.ports.inbound

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import kotlin.time.Instant

fun interface VerifyEntityActions {
    fun verify(
        identifier: EntityIdentifier,
        capabilities: List<Capability<*, *>>,
        receivedAt: Instant,
    ): List<EntityActionCompleted>
}
