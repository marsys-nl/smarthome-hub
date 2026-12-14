package network.marsys.smarthome.hub.feature.integration.application.comparison

import network.marsys.smarthome.domain.entity.Thermostat

object ThermostatStateComparator : EntityStateComparator<Thermostat.State.Known> {
    override fun compare(
        current: Thermostat.State.Known,
        received: Thermostat.State.Known,
    ): EntityStateComparator.Result =
        compareCapabilities(
            current = current,
            received = received.copy(
                scheduledMode = retainSupported(
                    current = current.scheduledMode,
                    received = received.scheduledMode,
                ),
                childLock = retainSupported(
                    current = current.childLock,
                    received = received.childLock,
                ),
                windowDetection = retainSupported(
                    current = current.windowDetection,
                    received = received.windowDetection,
                ),
            ),
        )
}
