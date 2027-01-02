package network.marsys.smarthome.hub.feature.integration.application.comparison

import network.marsys.smarthome.domain.entity.SmartPlug

object SmartPlugStateComparator : EntityStateComparator<SmartPlug.State.Known> {
    override fun compare(
        current: SmartPlug.State.Known,
        received: SmartPlug.State.Known,
    ): EntityStateComparator.Result =
        compareCapabilities(
            current = current,
            received = received.copy(
                power = retainSupported(
                    current = current.power,
                    received = received.power,
                ),
                energy = retainSupported(
                    current = current.energy,
                    received = received.energy,
                ),
            ),
        )
}
