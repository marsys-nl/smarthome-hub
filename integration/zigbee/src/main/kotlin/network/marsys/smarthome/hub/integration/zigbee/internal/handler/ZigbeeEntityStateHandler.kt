package network.marsys.smarthome.hub.integration.zigbee.internal.handler

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.integration.application.comparison.EntityStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.compareState
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state.ZigbeeEntityStateMapper

internal fun interface ZigbeeEntityStateHandler {
    fun compare(entity: Entity, device: ZigbeeDevice, state: ZigbeeDeviceState): EntityStateComparator.Result?
}

internal inline fun <reified E : Entity, reified S : Entity.State.Known> stateHandlerFor(
    type: Entity.Type<E>,
    mapper: ZigbeeEntityStateMapper<S>,
    comparator: EntityStateComparator<S>,
): Pair<Entity.Type<*>, ZigbeeEntityStateHandler> =
    type to ZigbeeEntityStateHandler { entity, device, state ->
        if (entity !is E) {
            return@ZigbeeEntityStateHandler null
        }

        val received = mapper.map(
            device = device,
            state = state,
        ) ?: return@ZigbeeEntityStateHandler null

        comparator.compareState(
            current = entity.state,
            received = received,
        )
    }
