package network.marsys.smarthome.hub.integration.zigbee.helper

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher

internal class FakeEntityEventPublisher(
    private val processor: suspend (Event) -> EntityEventPublisher.Result = {
        EntityEventPublisher.Result.Accepted
    },
) : EntityEventPublisher {

    private val channel = Channel<Event>(Channel.UNLIMITED)
    val events: Flow<Event> = channel.receiveAsFlow()

    override suspend fun publish(
        event: Event,
    ): EntityEventPublisher.Result =
        processor(event).also {
            channel.send(element = event)
        }
}
