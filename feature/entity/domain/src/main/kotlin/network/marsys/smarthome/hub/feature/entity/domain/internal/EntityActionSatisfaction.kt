package network.marsys.smarthome.hub.feature.entity.domain.internal

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.with
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

internal object EntityActionSatisfaction {
    fun Entity.Action.satisfiedBy(event: Event): Boolean {
        if (this !is Capability.Action.Stateful<*>) {
            return false
        }

        val observed = when (event) {
            is CapabilityUpdated ->
                event.capability

            is EntityDiscovered ->
                event.state.find(desired.type with desired.context)

            else -> null
        } ?: return false

        return desired.matches(other = observed)
    }
}
