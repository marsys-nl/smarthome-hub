package network.marsys.smarthome.hub.infrastructure.mqtt

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

sealed interface SubscriptionEvent {
    data object Ready : SubscriptionEvent

    data class Received(
        val message: Message,
    ) : SubscriptionEvent
}

fun Flow<SubscriptionEvent>.messages(): Flow<Message> =
    mapNotNull { event ->
        when (event) {
            is SubscriptionEvent.Received -> event.message
            SubscriptionEvent.Ready -> null
        }
    }
