package network.marsys.smarthome.hub.integration.shelly

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.map
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityQuery
import network.marsys.smarthome.hub.infrastructure.mqtt.FakeMqttClient
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.integration.shelly.helper.withShellyIntegrationAdapter
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val ShellyIntegrationAdapterTest by testSuite(
    name = "Shelly integration adapter tests",
) {
    val instant = Instant.parse("2026-01-01T12:00:00Z")

    val plug = SmartPlug(
        identifier = EntityIdentifier("shelly.e098069dd816"),
    )

    fun announcement(
        id: String = "shellyplug-s-9DD816",
        model: String = "SHPLG-S",
    ) = """
        |{
        |    "id": "$id",
        |    "mac": "E098069DD816",
        |    "model": "$model",
        |    "ip": "192.168.1.67"
        |}
    """.trimMargin()

    test(name = "The shelly integration uses the default identifier when none is provided") {
        runTest {
            withShellyIntegrationAdapter { _, adapter ->
                expectThat(adapter.identifier)
                    .isEqualTo(IntegrationIdentifier("integration.shelly"))
            }
        }
    }

    test(name = "The shelly integration uses the provided identifier") {
        runTest {
            val identifier = IntegrationIdentifier("integration.shelly-test")

            withShellyIntegrationAdapter(identifier = identifier) { _, adapter ->
                expectThat(adapter.identifier)
                    .isEqualTo(identifier)
            }
        }
    }

    testSuite(
        name = "Requesting announcements",
    ) {
        val announcement = "shellies/command" to "announce"

        test(name = "Announcements should not be requested before the subscription is ready") {
            runTest {
                withShellyIntegrationAdapter { client, _ ->
                    expectThat(client.published)
                        .isEmpty()
                }
            }
        }

        test(name = "Receiving an announcement should not request announcements") {
            runTest {
                withShellyIntegrationAdapter { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = """
                            |{
                            |    "id": "shellyplug-s-9DD816",
                            |    "mac": "E098069DD816",
                            |    "model": "SHPLG-S",
                            |    "ip": "192.168.1.67",
                            |    "new_fw": false
                            |}
                        """.trimMargin(),
                    )

                    runCurrent()
                    skipItems(1)

                    expectThat(client.published)
                        .isEmpty()
                }
            }
        }

        test(name = "Announcements should be requested when the subscription becomes ready") {
            runTest {
                withShellyIntegrationAdapter { client, _ ->
                    client.ready()

                    runCurrent()

                    expectThat(client.published)
                        .map { it.topic to it.payload.decodeToString() }
                        .single()
                        .isEqualTo(announcement)
                }
            }
        }

        test(name = "Announcements should be requested again each time the subscription becomes ready") {
            runTest {
                withShellyIntegrationAdapter { client, _ ->
                    client.ready()
                    client.ready()

                    runCurrent()

                    expectThat(client.published)
                        .map { it.topic to it.payload.decodeToString() }
                        .containsExactly(announcement, announcement)
                }
            }
        }

        test(name = "The shelly integration requests announcements when restarted") {
            runTest {
                val identifier = IntegrationIdentifier("integration.shelly-test")

                withShellyIntegrationAdapter(identifier = identifier) { client, adapter ->
                    client.ready()

                    runCurrent()

                    expectThat(client.published)
                        .map { it.topic to it.payload.decodeToString() }
                        .single()
                        .isEqualTo(announcement)

                    adapter.restart()
                    client.ready()

                    runCurrent()

                    expectThat(client.published)
                        .map { it.topic to it.payload.decodeToString() }
                        .containsExactly(announcement, announcement)
                }
            }
        }

        test(name = "A failed announcement request should not stop listening for a ready subscription") {
            runTest {
                var failed = false
                val client = FakeMqttClient()
                    .apply {
                        onPublish = { _, _ ->
                            if (!failed) {
                                failed = true
                                throw PublishException(message = "Failed to publish")
                            }
                        }
                    }

                withShellyIntegrationAdapter(client = client) { client, _ ->
                    client.ready()
                    client.ready()

                    runCurrent()

                    expectThat(client.published)
                        .map { it.topic to it.payload.decodeToString() }
                        .single()
                        .isEqualTo(announcement)
                }
            }
        }
    }

    testSuite(
        name = "Provisioning",
    ) {
        test(name = "Announcing a new Shelly Plug S should provision a smart plug") {
            runTest {
                withShellyIntegrationAdapter(instant = instant) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(),
                    )

                    runCurrent()

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityProvisioned(
                                identifier = EntityIdentifier("shelly.e098069dd816"),
                                type = SmartPlug,
                                naming = SmartPlug.naming(),
                                occurredAt = instant,
                            ),
                        )
                }
            }
        }

        test(name = "Announcing a new unknown model should not provision an entity") {
            runTest {
                val instant = Instant.parse("2026-01-01T12:00:00Z")
                withShellyIntegrationAdapter(instant = instant) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(model = "UNKNOWN"),
                    )

                    runCurrent()
                    expectNoEvents()
                }
            }
        }

        test(name = "Announcing an existing smart plug with unknown state should not provision it again") {
            runTest {
                val query = FakeEntityQuery().apply {
                    register(entity = plug)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(),
                    )

                    runCurrent()
                    expectNoEvents()
                }
            }
        }

        test(name = "Repeating an announcement after successful provisioning should not provision the plug again") {
            runTest {
                val query = FakeEntityQuery()

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(),
                    )

                    skipItems(1)
                    query.register(entity = plug)

                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(),
                    )

                    runCurrent()
                    expectNoEvents()
                }
            }
        }

        test(name = "Changing the MQTT ID of an existing smart plug should not provision it again") {
            runTest {
                val query = FakeEntityQuery().apply {
                    register(entity = plug)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    runCurrent()
                    expectNoEvents()
                }
            }
        }
    }

    testSuite(
        name = "Discovery",
    ) {
        mapOf("on" to true, "off" to false)
            .forEach { (payload, current) ->
                test(name = "Receiving '$payload' on the renamed plug's topic should discover the original entity") {
                    runTest {
                        val query = FakeEntityQuery().apply {
                            register(entity = plug)
                        }

                        withShellyIntegrationAdapter(
                            query = query,
                            instant = instant,
                        ) { client, _ ->
                            client.receive(
                                topic = "shellies/announce",
                                payload = announcement(),
                            )

                            client.receive(
                                topic = "shellies/announce",
                                payload = announcement(id = "woonkamer"),
                            )

                            client.receive(
                                topic = "shellies/woonkamer/relay/0",
                                payload = payload,
                            )

                            runCurrent()

                            expectThat(awaitItem())
                                .isEqualTo(
                                    EntityDiscovered(
                                        identifier = plug.identifier,
                                        state = SmartPlug.State.Known(
                                            onOff = required(OnOff(current = current)),
                                        ),
                                        occurredAt = instant,
                                    ),
                                )
                        }
                    }
                }
            }

        test(name = "Receiving an on command should not discover a smart plug") {
            runTest {
                val query = FakeEntityQuery().apply {
                    register(entity = plug)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(),
                    )

                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0/command",
                        payload = "on",
                    )

                    runCurrent()

                    expectNoEvents()
                }
            }
        }

        test(name = "Receiving an unchanged relay state should not discover the smart plug again") {
            runTest {
                val known = plug.copy(
                    state = SmartPlug.State.Known(
                        onOff = required(OnOff(current = true)),
                    ),
                )

                val query = FakeEntityQuery().apply {
                    register(entity = known)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "on",
                    )

                    runCurrent()

                    expectNoEvents()
                }
            }
        }
    }

    testSuite(
        name = "Capability updates",
    ) {
        test(name = "Receiving off for a smart plug that is on should update its on-off capability") {
            runTest {
                val known = plug.copy(
                    state = SmartPlug.State.Known(
                        onOff = required(OnOff(current = true)),
                    ),
                )

                val query = FakeEntityQuery().apply {
                    register(entity = known)
                }

                withShellyIntegrationAdapter(
                    query = query,
                    instant = instant,
                ) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "off",
                    )

                    runCurrent()

                    expectThat(awaitItem())
                        .isEqualTo(
                            CapabilityUpdated(
                                identifier = plug.identifier,
                                capability = OnOff(current = false),
                                occurredAt = instant,
                            ),
                        )
                }
            }
        }

        test(name = "Receiving on for a smart plug that is off should update its on-off capability") {
            runTest {
                val known = plug.copy(
                    state = SmartPlug.State.Known(
                        onOff = required(OnOff(current = false)),
                    ),
                )

                val query = FakeEntityQuery().apply {
                    register(entity = known)
                }

                withShellyIntegrationAdapter(
                    query = query,
                    instant = instant,
                ) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "on",
                    )

                    runCurrent()

                    expectThat(awaitItem())
                        .isEqualTo(
                            CapabilityUpdated(
                                identifier = plug.identifier,
                                capability = OnOff(current = true),
                                occurredAt = instant,
                            ),
                        )
                }
            }
        }

        test(name = "Receiving the current relay state should not publish an event") {
            runTest {
                val known = plug.copy(
                    state = SmartPlug.State.Known(
                        onOff = required(OnOff(current = true)),
                    ),
                )

                val query = FakeEntityQuery().apply {
                    register(entity = known)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "on",
                    )

                    runCurrent()

                    expectNoEvents()
                }
            }
        }

        test(name = "Receiving an invalid relay state should not publish an event") {
            runTest {
                val known = plug.copy(
                    state = SmartPlug.State.Known(
                        onOff = required(OnOff(current = true)),
                    ),
                )

                val query = FakeEntityQuery().apply {
                    register(entity = known)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(id = "woonkamer"),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "invalid",
                    )

                    runCurrent()

                    expectNoEvents()
                }
            }
        }

        test(name = "Receiving a relay state before the smart plug is provisioned should not publish an event") {
            runTest {
                val known = plug.copy(
                    state = SmartPlug.State.Known(
                        onOff = required(OnOff(current = true)),
                    ),
                )

                val query = FakeEntityQuery().apply {
                    register(entity = known)
                }

                withShellyIntegrationAdapter(query = query) { client, _ ->
                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "on",
                    )

                    runCurrent()

                    expectNoEvents()
                }
            }
        }

        test(name = "Receiving an related before the smart plug is provisioned should not publish an event") {
            runTest {
                withShellyIntegrationAdapter { client, _ ->
                    client.receive(
                        topic = "shellies/announce",
                        payload = announcement(
                            id = "woonkamer",
                            model = "UNKNOWN",
                        ),
                    )

                    client.receive(
                        topic = "shellies/woonkamer/relay/0",
                        payload = "on",
                    )

                    runCurrent()

                    expectNoEvents()
                }
            }
        }
    }
}
