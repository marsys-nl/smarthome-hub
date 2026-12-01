package network.marsys.smarthome.hub.feature.entity.application.helper

import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

internal class RecordingActionEventProcessor : ProcessEntityEvent {
    val processed: List<Event>
        field = mutableListOf<Event>()

    override suspend fun invoke(
        event: Event,
    ): ProcessEntityEvent.Result {
        processed.add(event)
        return ProcessEntityEvent.Result.Accepted
    }
}
