package network.marsys.smarthome.hub.feature.entity.domain.internal

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.satisfiedBy
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

internal object EntityActionSatisfaction {
    fun Entity.Action.satisfiedBy(event: Event): Boolean =
        when (event) {
            is CapabilityUpdated ->
                satisfiedBy(observed = event.capability)

            is EntityDiscovered ->
                satisfiedBy(state = event.state)

            else -> false
        }
}
