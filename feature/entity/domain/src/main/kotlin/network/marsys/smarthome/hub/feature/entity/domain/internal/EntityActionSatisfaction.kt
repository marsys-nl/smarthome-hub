package network.marsys.smarthome.hub.feature.entity.domain.internal

import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

internal object EntityActionSatisfaction {
    fun Entity.Action.satisfiedBy(event: Event): Boolean {
        val expected = when (this) {
            is OnOff.Toggle.On -> true
            is OnOff.Toggle.Off -> false
            else -> return false
        }

        val observed = when (event) {
            is CapabilityUpdated ->
                event.capability as? OnOff

            is EntityDiscovered if event.state is Light.State.Known ->
                event.state.onOff.value

            else -> null
        } ?: return false

        return observed.current == expected
    }
}
