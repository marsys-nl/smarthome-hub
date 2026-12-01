package network.marsys.smarthome.hub.feature.entity.application.helper

import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

internal class FakeEntityEventProcessor : ProcessEntityEvent {
    val processed = mutableListOf<Event>()

    override suspend fun invoke(event: Event): ProcessEntityEvent.Result {
        processed += event
        return ProcessEntityEvent.Result.Accepted
    }
}
