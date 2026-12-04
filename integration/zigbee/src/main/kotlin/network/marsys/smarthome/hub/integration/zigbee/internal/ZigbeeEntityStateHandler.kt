package network.marsys.smarthome.hub.integration.zigbee.internal

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.integration.application.comparison.EntityStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.compareState
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state.ZigbeeEntityStateMapper

internal fun interface ZigbeeEntityStateHandler {
    fun evaluate(
        entity: Entity,
        device: ZigbeeDevice,
        changes: ZigbeeDeviceState,
        merged: ZigbeeDeviceState,
    ): Result?

    data class Result(
        val comparison: EntityStateComparator.Result?,
        val capabilities: List<Capability<*, *>>,
    )
}

internal inline fun <reified E : Entity, reified S : Entity.State.Known> stateHandlerFor(
    type: Entity.Type<E>,
    mapper: ZigbeeEntityStateMapper<S>,
    comparator: EntityStateComparator<S>,
): Pair<Entity.Type<*>, ZigbeeEntityStateHandler> =
    type to ZigbeeEntityStateHandler { entity, device, changes, merged ->
        if (entity !is E) {
            return@ZigbeeEntityStateHandler null
        }

        ZigbeeEntityStateHandler.Result(
            comparison = mapper.map(
                device = device,
                state = merged,
            )?.let {
                comparator.compareState(
                    current = entity.state,
                    received = it,
                )
            },
            capabilities = mapper.capabilities(
                device = device,
                state = changes,
            ),
        )
    }
