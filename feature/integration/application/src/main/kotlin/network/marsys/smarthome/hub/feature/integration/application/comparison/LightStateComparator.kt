package network.marsys.smarthome.hub.feature.integration.application.comparison

import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.hub.feature.integration.application.comparison.CapabilityComparator.Result.Companion.combine

object LightStateComparator : EntityStateComparator<Light.State.Known> {
    override fun compare(
        current: Light.State.Known,
        received: Light.State.Known,
    ): EntityStateComparator.Result =
        combine(
            comparisons = arrayOf(
                CapabilityComparator.compare(
                    capability = current.onOff,
                    received = received.onOff,
                ),
                CapabilityComparator.compare(
                    capability = current.brightness,
                    received = received.brightness,
                ),
            ),
            discoveryState = {
                received.copy(
                    onOff = received.onOff,
                    brightness = retainSupported(
                        current = current.brightness,
                        received = received.brightness,
                    ),
                )
            },
        )
}
