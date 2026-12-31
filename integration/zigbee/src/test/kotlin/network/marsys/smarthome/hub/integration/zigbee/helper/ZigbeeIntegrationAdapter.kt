package network.marsys.smarthome.hub.integration.zigbee.helper

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import kotlinx.coroutines.test.TestScope
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.VerifyEntityActions
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityQuery
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityQuery
import network.marsys.smarthome.hub.infrastructure.mqtt.FakeMqttClient
import network.marsys.smarthome.hub.integration.zigbee.ZigbeeIntegrationAdapter
import kotlin.time.Clock
import kotlin.time.Instant

internal suspend fun TestScope.withZigbeeIntegrationAdapter(
    identifier: IntegrationIdentifier = IntegrationIdentifier("integration.zigbee"),
    instant: Instant = Instant.parse("2026-01-01T12:00:00Z"),
    query: EntityQuery = FakeEntityQuery(),
    publisher: FakeEntityEventPublisher = FakeEntityEventPublisher(),
    dispatchEntityAction: DispatchEntityAction = { _, block ->
        block.invoke()
        DispatchEntityAction.Result.Dispatched
    },
    verifyEntityActions: VerifyEntityActions = { _, _, _ -> emptyList() },
    clock: Clock = object : Clock {
        override fun now(): Instant = instant
    },
    block: suspend ReceiveTurbine<Event>.(FakeMqttClient, ZigbeeIntegrationAdapter) -> Unit,
) {
    val client = FakeMqttClient()

    val adapter = ZigbeeIntegrationAdapter(
        identifier = identifier,
        client = client,
        query = query,
        publisher = publisher,
        dispatchEntityAction = dispatchEntityAction,
        verifyEntityActions = verifyEntityActions,
        scope = backgroundScope,
        clock = clock,
    )

    publisher.events.test {
        try {
            adapter.start()

            expectThat(client.subscription.await())
                .containsExactly("zigbee2mqtt/#")

            block.invoke(this, client, adapter)
        } finally {
            adapter.stop()
        }
    }
}
