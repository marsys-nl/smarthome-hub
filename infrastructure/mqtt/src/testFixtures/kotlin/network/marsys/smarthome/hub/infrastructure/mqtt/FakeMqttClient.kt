package network.marsys.smarthome.hub.infrastructure.mqtt

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow

class FakeMqttClient : MqttClient {
    private val events = Channel<SubscriptionEvent>(
        capacity = Channel.UNLIMITED,
    )

    var onPublish: suspend (topic: String, payload: ByteArray) -> Unit = { _, _ -> }

    val subscription: Deferred<List<String>>
        field = CompletableDeferred<List<String>>()

    val published: List<Message>
        field = mutableListOf<Message>()

    override val state: StateFlow<ConnectionState> =
        MutableStateFlow(ConnectionState.Connected)

    override fun subscribe(vararg filters: String): Flow<SubscriptionEvent> =
        flow {
            subscription.complete(filters.toList())
            emitAll(events.receiveAsFlow())
        }

    override suspend fun publish(topic: String, payload: ByteArray) {
        onPublish.invoke(topic, payload)
        published.add(
            Message(
                topic = topic,
                payload = payload,
            ),
        )
    }

    suspend fun ready() {
        events.send(SubscriptionEvent.Ready)
    }

    suspend fun receive(topic: String, payload: String) {
        val message = Message(
            topic = topic,
            payload = payload.encodeToByteArray(),
        )

        events.send(SubscriptionEvent.Received(message = message))
    }
}
