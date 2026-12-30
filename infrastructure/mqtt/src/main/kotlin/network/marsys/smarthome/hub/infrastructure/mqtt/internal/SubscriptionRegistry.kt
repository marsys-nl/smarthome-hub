package network.marsys.smarthome.hub.infrastructure.mqtt.internal

import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import network.marsys.smarthome.hub.infrastructure.mqtt.Message
import network.marsys.smarthome.hub.infrastructure.mqtt.SubscriptionEvent

internal class SubscriptionRegistry {
    private val lock = Any()

    private var closed: ClientClosedException? = null
    private val subscriptions =
        mutableMapOf<SendChannel<SubscriptionEvent>, Set<TopicFilter>>()

    val active: Set<TopicFilter>
        field = mutableSetOf<TopicFilter>()

    val required: StateFlow<Set<TopicFilter>>
        field = MutableStateFlow<Set<TopicFilter>>(emptySet())

    fun close(
        cause: ClientClosedException = ClientClosedException(),
    ) {
        val recipients = synchronized(lock) {
            if (closed != null) {
                return
            }

            closed = cause

            subscriptions.keys.toList().also {
                subscriptions.clear()
                updateRequiredFilters()
            }
        }

        recipients.forEach { channel ->
            channel.close(cause)
        }
    }

    fun subscribe(filters: Set<TopicFilter>): Flow<SubscriptionEvent> {
        require(filters.isNotEmpty()) {
            "At least one filter must be provided."
        }

        val unique = filters.toSet()

        return callbackFlow {
            register(
                channel = channel,
                filters = unique,
            )

            try {
                awaitClose()
            } finally {
                unregister(channel = channel)
            }
        }
    }

    fun dispatch(message: Message) {
        val recipients = synchronized(lock) {
            subscriptions
                .filterValues { filters ->
                    filters.any { it.matches(message.topic) }
                }
                .keys
                .toList()
        }

        val event = SubscriptionEvent.Received(message = message)

        recipients.forEach { channel ->
            channel.deliver(event)
        }
    }

    fun reject(filter: TopicFilter, cause: SubscriptionException) {
        val recipients = synchronized(lock) {
            val matching = subscriptions
                .filterValues { filters ->
                    filter in filters
                }
                .keys
                .toList()

            matching.also {
                it.forEach(subscriptions::remove)
                updateRequiredFilters()
            }
        }

        recipients.forEach { channel ->
            channel.close(cause)
        }
    }

    fun confirm(filter: TopicFilter) {
        val recipients = synchronized(lock) {
            if (!active.add(filter)) {
                return
            }

            subscriptions
                .filterValues { filters ->
                    filter in filters && active.containsAll(filters)
                }
                .keys
                .toList()
        }

        recipients.forEach { channel ->
            channel.deliver(SubscriptionEvent.Ready)
        }
    }

    fun deactivate(filter: TopicFilter) {
        synchronized(lock) {
            active.remove(filter)
        }
    }

    fun resetActiveFilters() {
        synchronized(lock) {
            active.clear()
        }
    }

    private fun register(
        channel: SendChannel<SubscriptionEvent>,
        filters: Set<TopicFilter>,
    ) {
        val ready = synchronized(lock) {
            closed?.let { throw it }

            subscriptions[channel] = filters

            updateRequiredFilters()
            active.containsAll(filters)
        }

        if (ready) {
            channel.deliver(SubscriptionEvent.Ready)
        }
    }

    private fun unregister(channel: SendChannel<SubscriptionEvent>) {
        synchronized(lock) {
            subscriptions.remove(channel)
            updateRequiredFilters()
        }
    }

    private fun updateRequiredFilters() {
        required.value = subscriptions.values
            .flatten()
            .toSet()
    }

    private fun SendChannel<SubscriptionEvent>.deliver(event: SubscriptionEvent) {
        val result = trySend(event)

        if (result.isFailure && !result.isClosed) {
            close(
                cause = IllegalStateException("MQTT subscription buffer is full."),
            )
        }
    }
}
