package network.marsys.smarthome.hub.integration.shelly.helper

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import kotlinx.coroutines.test.TestScope
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityQuery
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityQuery
import network.marsys.smarthome.hub.infrastructure.mqtt.FakeMqttClient
import network.marsys.smarthome.hub.integration.shelly.ShellyIntegrationAdapter
import kotlin.time.Clock
import kotlin.time.Instant

internal suspend fun TestScope.withShellyIntegrationAdapter(
    identifier: IntegrationIdentifier = IntegrationIdentifier("integration.shelly"),
    instant: Instant = Instant.parse("2026-01-01T12:00:00Z"),
    client: FakeMqttClient = FakeMqttClient(),
    query: EntityQuery = FakeEntityQuery(),
    publisher: FakeEntityEventPublisher = FakeEntityEventPublisher(),
    clock: Clock = object : Clock {
        override fun now(): Instant = instant
    },
    block: suspend ReceiveTurbine<Event>.(FakeMqttClient, ShellyIntegrationAdapter) -> Unit,
) {
    val adapter = ShellyIntegrationAdapter(
        identifier = identifier,
        client = client,
        publisher = publisher,
        query = query,
        clock = clock,
        scope = backgroundScope,
    )

    publisher.events.test {
        try {
            adapter.start()

            expectThat(client.subscription.await())
                .containsExactly("shellies/announce")

            block.invoke(this, client, adapter)
        } finally {
            adapter.stop()
        }
    }
}
