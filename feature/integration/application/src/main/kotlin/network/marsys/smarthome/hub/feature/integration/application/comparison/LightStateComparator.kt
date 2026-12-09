package network.marsys.smarthome.hub.feature.integration.application.comparison

import network.marsys.smarthome.domain.entity.Light

object LightStateComparator : EntityStateComparator<Light.State.Known> {
    override fun compare(
        current: Light.State.Known,
        received: Light.State.Known,
    ): EntityStateComparator.Result =
        compareCapabilities(
            current = current,
            received = received.copy(
                brightness = retainSupported(
                    current = current.brightness,
                    received = received.brightness,
                ),
            ),
        )
}
