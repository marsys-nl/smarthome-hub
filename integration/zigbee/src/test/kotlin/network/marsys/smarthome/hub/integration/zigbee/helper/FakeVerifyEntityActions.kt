package network.marsys.smarthome.hub.integration.zigbee.helper

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.VerifyEntityActions
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import kotlin.time.Instant

internal class FakeVerifyEntityActions(
    private val completed: List<EntityActionCompleted> = emptyList(),
) : VerifyEntityActions {
    val verifications = mutableListOf<Verification>()

    override fun verify(
        identifier: EntityIdentifier,
        capabilities: List<Capability<*, *>>,
        receivedAt: Instant,
    ): List<EntityActionCompleted> {
        verifications += Verification(
            identifier = identifier,
            capabilities = capabilities.toList(),
            receivedAt = receivedAt,
        )

        return completed
    }

    data class Verification(
        val identifier: EntityIdentifier,
        val capabilities: List<Capability<*, *>>,
        val receivedAt: Instant,
    )
}
