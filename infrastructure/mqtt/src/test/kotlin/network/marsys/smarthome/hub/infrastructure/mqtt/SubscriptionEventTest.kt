package network.marsys.smarthome.hub.infrastructure.mqtt

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList

val SubscriptionEventTest by testSuite(
    name = "Subscription event tests",
) {
    test(name = "Messages should preserve their order and exclude ready events") {
        val first = Message(
            topic = "test/first",
            payload = "first".encodeToByteArray(),
        )
        val second = Message(
            topic = "test/second",
            payload = "second".encodeToByteArray(),
        )

        val messages = flowOf(
            SubscriptionEvent.Received(message = first),
            SubscriptionEvent.Ready,
            SubscriptionEvent.Ready,
            SubscriptionEvent.Received(message = second),
        ).messages().toList()

        expectThat(messages)
            .containsExactly(first, second)
    }
}
