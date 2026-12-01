package network.marsys.smarthome.hub.integration.zigbee.helper

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityQuery

internal class FakeEntityQuery : EntityQuery {
    private val entities = mutableMapOf<EntityIdentifier, Entity>()

    fun register(entity: Entity) {
        entities[entity.identifier] = entity
    }

    override suspend fun findByIdentifier(identifier: EntityIdentifier): Entity? =
        entities[identifier]
}
