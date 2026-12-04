package network.marsys.smarthome.hub.feature.entity.application.internal

import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEventStore
import network.marsys.smarthome.hub.feature.entity.application.helper.RecordingEntityUpdatePublisher
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFinished
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

private class ActionCompletionProcessorFixture(
    private val identifier: EntityIdentifier,
    history: Collection<Event>,
) {
    val store = FakeEventStore(initial = history)
    val publisher = RecordingEntityUpdatePublisher()

    val processor = EntityEventProcessor(
        store = store,
        publisher = publisher,
        synchronization = EntitySynchronization(),
        finisher = {
            finished += it
        },
    )

    suspend fun history(): List<Event> =
        store.load(entity = identifier)
            .toList()

    suspend fun aggregate(): EntityAggregate =
        EntityAggregate(history = history())

    val published: List<Event>
        get() = publisher.updates.map { it.first }

    val finished: List<EntityActionFinished>
        field = mutableListOf<EntityActionFinished>()
}
