package network.marsys.smarthome.hub.feature.entity.application.helper

import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.event.Event

internal class FakeEventStore(
    private val initial: Collection<Event> = emptyList(),
    private val appendingFailure: Throwable? = null,
) : EventStore {
    val appended: List<Event>
        field = mutableListOf()

    override suspend fun append(vararg events: Event) {
        appendingFailure?.let { throw it }
        appended.addAll(elements = events.toList())
    }

    override suspend fun load(entity: EntityIdentifier): Collection<Event> =
        (initial + appended).filter { it.identifier == entity }
}
