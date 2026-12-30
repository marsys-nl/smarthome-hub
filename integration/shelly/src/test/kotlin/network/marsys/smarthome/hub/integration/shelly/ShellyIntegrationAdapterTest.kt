package network.marsys.smarthome.hub.integration.shelly

import app.cash.turbine.test
import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import network.marsys.smarthome.hub.infrastructure.mqtt.FakeMqttClient
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException

@OptIn(ExperimentalCoroutinesApi::class)
val ShellyIntegrationAdapterTest by testSuite(
    name = "Shelly integration adapter tests",
) {
    test(name = "The Shelly integration uses the default identifier when none is provided") {
        runTest {
            val adapter = ShellyIntegrationAdapter(
                client = FakeMqttClient(),
                scope = backgroundScope,
            )

            expectThat(adapter.identifier)
                .isEqualTo(IntegrationIdentifier("integration.shelly"))
        }
    }

    test(name = "The Shelly integration uses the provided identifier") {
        runTest {
            val identifier = IntegrationIdentifier("integration.shelly-test")
            val adapter = ShellyIntegrationAdapter(
                identifier = identifier,
                client = FakeMqttClient(),
                scope = backgroundScope,
            )

            expectThat(adapter.identifier)
                .isEqualTo(identifier)
        }
    }

    test(name = "The Shelly integration is initially stopped") {
        runTest {
            val adapter = ShellyIntegrationAdapter(
                client = FakeMqttClient(),
                scope = backgroundScope,
            )

            expectThat(adapter.status.value)
                .isEqualTo(Integration.Status.Stopped)
        }
    }

    test(name = "Starting and stopping the Shelly integration updates its status") {
        runTest {
            val adapter = ShellyIntegrationAdapter(
                client = FakeMqttClient(),
                scope = backgroundScope,
            )

            adapter.start()

            expectThat(adapter.status.value)
                .isEqualTo(Integration.Status.Running)

            adapter.stop()

            expectThat(adapter.status.value)
                .isEqualTo(Integration.Status.Stopped)
        }
    }

    test(name = "Restarting a running Shelly integration stops and starts it again") {
        runTest {
            val adapter = ShellyIntegrationAdapter(
                client = FakeMqttClient(),
                scope = backgroundScope,
            )

            adapter.start()

            adapter.status.test {
                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Running)

                adapter.restart()

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Stopping)

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Stopped)

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Starting)

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Running)
            }

            adapter.stop()
        }
    }

    test(name = "Requests announcements only when the subscription becomes ready") {
        runTest {
            val client = FakeMqttClient()
            val adapter = ShellyIntegrationAdapter(
                client = client,
                scope = backgroundScope,
            )

            adapter.start()
            runCurrent()

            expectThat(client.subscription.await())
                .isEqualTo(listOf("shellies/announce"))

            expectThat(client.published)
                .isEmpty()

            client.receive(
                topic = "shellies/announce",
                payload = """{"id":"shellyplug-s-ABC123"}""",
            )
            runCurrent()

            expectThat(client.published)
                .isEmpty()

            client.ready()
            runCurrent()

            val announcement = "shellies/command" to "announce"

            expectThat(client.published.map { it.topic to it.payload.decodeToString() })
                .isEqualTo(listOf(announcement))

            client.ready()
            runCurrent()

            expectThat(client.published.map { it.topic to it.payload.decodeToString() })
                .isEqualTo(listOf(announcement, announcement))

            adapter.stop()
        }
    }

    test(name = "Continues listening after an announcement request fails") {
        runTest {
            var attempts = 0

            val client = FakeMqttClient().apply {
                onPublish = { _, _ ->
                    attempts++

                    if (attempts == 1) {
                        throw PublishException(message = "Failed to publish")
                    }
                }
            }

            val adapter = ShellyIntegrationAdapter(
                client = client,
                scope = backgroundScope,
            )

            adapter.start()
            runCurrent()

            client.ready()
            runCurrent()

            expectThat(attempts)
                .isEqualTo(1)

            expectThat(client.published)
                .isEmpty()

            client.ready()
            runCurrent()

            expectThat(attempts)
                .isEqualTo(2)

            expectThat(client.published.map { it.topic to it.payload.decodeToString() })
                .isEqualTo(listOf("shellies/command" to "announce"))

            adapter.stop()
        }
    }
}
