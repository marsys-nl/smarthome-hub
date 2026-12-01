package network.marsys.smarthome.hub.integration.zigbee

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.Assertion
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.filter
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationActionPreparer
import network.marsys.smarthome.hub.infrastructure.mqtt.Message
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState
import network.marsys.smarthome.hub.integration.zigbee.helper.FakeEntityQuery
import network.marsys.smarthome.hub.integration.zigbee.helper.entity
import network.marsys.smarthome.hub.integration.zigbee.helper.withZigbeeIntegrationAdapter
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val ZigbeeIntegrationAdapterEntityActionTest by testSuite(
    name = "Zigbee integration adapter entity action tests",
) {
    test(name = "Executing an action for an unrelated entity should return not responsible") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = OnOff.Toggle.On(entity = EntityIdentifier("system.host"))
                val result = adapter.prepare(action = action)

                expectThat(result)
                    .isA<IntegrationActionPreparer.Result.NotResponsible>()

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for an unknown Zigbee device should return not responsible") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = OnOff.Toggle.On(entity = EntityIdentifier("zigbee.0x0000000000000001"))
                val result = adapter.prepare(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionPreparer.Result.NotResponsible)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                expectNoEvents()
            }
        }
    }

    test(name = "Executing an on action should publish an on command") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                adapter.prepareAndExecute(
                    accepted = ZigbeeEntityActionFixture.accepted(
                        action = ZigbeeEntityActionFixture.on(),
                    ),
                )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()
                    .with(Message::topic) {
                        isEqualTo("zigbee2mqtt/light.kitchen/set")
                    }
                    .with(Message::payload) {
                        isEqualTo(
                            buildJsonObject {
                                put("state", "ON")
                            },
                        )
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an off action should publish an off command") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                adapter.prepareAndExecute(
                    accepted = ZigbeeEntityActionFixture.accepted(
                        action = ZigbeeEntityActionFixture.off(),
                    ),
                )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()
                    .with(Message::topic) {
                        isEqualTo("zigbee2mqtt/light.kitchen/set")
                    }
                    .with(Message::payload) {
                        isEqualTo(
                            buildJsonObject {
                                put("state", "OFF")
                            },
                        )
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for a renamed device should use its current friendly name") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(entity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(light(friendlyName = "light.kitchen"))

                runCurrent()

                client.receive(light(friendlyName = "light.living-room"))

                runCurrent()

                adapter.prepareAndExecute(
                    accepted = ZigbeeEntityActionFixture.accepted(
                        action = ZigbeeEntityActionFixture.on(),
                    ),
                )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()
                    .with(Message::topic) {
                        isEqualTo("zigbee2mqtt/light.living-room/set")
                    }
                    .with(Message::payload) {
                        isEqualTo(
                            buildJsonObject {
                                put("state", "ON")
                            },
                        )
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Preparing an action for a device that became unsupported should return unsupported") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(entity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(light(supported = true))

                runCurrent()

                client.receive(light(supported = false))

                runCurrent()

                val action = OnOff.Toggle.On(
                    entity = ZigbeeEntityActionFixture.identifier,
                )

                expectThat(adapter.prepare(action = action))
                    .isEqualTo(IntegrationActionPreparer.Result.Unsupported)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for a disabled device should fail the action") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(entity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(light(disabled = false))

                runCurrent()

                client.receive(light(disabled = true))

                runCurrent()

                val action = OnOff.Toggle.On(
                    entity = ZigbeeEntityActionFixture.identifier,
                )

                expectThat(adapter.prepare(action = action))
                    .isEqualTo(IntegrationActionPreparer.Result.Unsupported)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for an unsuccessfully interviewed device should fail the action") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(entity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(light(state = ZigbeeInterviewState.SUCCESSFUL))

                runCurrent()

                client.receive(light(state = ZigbeeInterviewState.FAILED))

                runCurrent()

                val action = OnOff.Toggle.On(
                    entity = ZigbeeEntityActionFixture.identifier,
                )

                expectThat(adapter.prepare(action = action))
                    .isEqualTo(IntegrationActionPreparer.Result.Unsupported)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an unsupported action should fail the action") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = TargetTemperature.SetTargetTemperature(
                    entity = ZigbeeEntityActionFixture.identifier,
                    temperature = 22.0.celsius,
                )

                expectThat(adapter.prepare(action = action))
                    .isEqualTo(IntegrationActionPreparer.Result.Unsupported)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for a non-writable capability should fail the action") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light(stateAccess = 5))

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = OnOff.Toggle.On(
                    entity = ZigbeeEntityActionFixture.identifier,
                )

                expectThat(adapter.prepare(action = action))
                    .isEqualTo(IntegrationActionPreparer.Result.Unsupported)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Failing to publish an action should fail the action") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                client.onPublish = { _, _ ->
                    throw PublishException("Failed to publish message")
                }

                val accepted = ZigbeeEntityActionFixture.accepted(
                    action = ZigbeeEntityActionFixture.on(),
                )

                adapter.prepareAndExecute(accepted = accepted)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = accepted,
                            occurredAt = ZigbeeEntityActionFixture.instant,
                        ),
                    )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Failing to execute an action should not prevent subsequent actions") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                client.onPublish = { _, _ ->
                    throw PublishException("Failed to publish message")
                }

                val first = ZigbeeEntityActionFixture.accepted(
                    action = ZigbeeEntityActionFixture.on(),
                )

                adapter.prepareAndExecute(accepted = first)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = first,
                            occurredAt = ZigbeeEntityActionFixture.instant,
                        ),
                    )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                client.onPublish = { _, _ -> }

                adapter.prepareAndExecute(
                    accepted = ZigbeeEntityActionFixture.accepted(
                        action = ZigbeeEntityActionFixture.off(),
                    ),
                )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()
                    .get(Message::payload)
                    .isEqualTo(
                        buildJsonObject {
                            put("state", "OFF")
                        },
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action should only update entity state after receiving device state") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(
                    entity = entity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = false)),
                            brightness = optional(Brightness(current = 50.0.percent)),
                        ),
                    ),
                )
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(light())

                runCurrent()
                expectNoEvents()

                adapter.prepareAndExecute(
                    accepted = ZigbeeEntityActionFixture.accepted(
                        action = ZigbeeEntityActionFixture.on(),
                    ),
                )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()

                runCurrent()

                expectNoEvents()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "ON"
                        }
                    """.trimIndent(),
                )

                expectThat(awaitItem())
                    .isEqualTo(
                        CapabilityUpdated(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            capability = OnOff(current = true),
                            occurredAt = ZigbeeEntityActionFixture.instant,
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Preparing an action should not publish a command or entity event") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                client.receive(light())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = ZigbeeEntityActionFixture.on()

                val prepared = expectThat(adapter.prepare(action = action))
                    .isA<IntegrationActionPreparer.Result.Prepared>()
                    .subject

                runCurrent()

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                expectNoEvents()

                prepared.execution.execute(
                    accepted = ZigbeeEntityActionFixture.accepted(
                        action = action,
                    ),
                )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()
                    .get(Message::payload)
                    .isEqualTo(
                        buildJsonObject {
                            put("state", "ON")
                        },
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }
}

private object ZigbeeEntityActionFixture {
    val identifier = EntityIdentifier("zigbee.0x943469fffeb3c843")

    val instant: Instant =
        Instant.parse("2026-01-01T12:00:00Z")

    fun on(): OnOff.Toggle.On =
        OnOff.Toggle.On(entity = identifier)

    fun off(): OnOff.Toggle.Off =
        OnOff.Toggle.Off(entity = identifier)

    fun accepted(
        action: Entity.Action,
    ): EntityActionAccepted =
        EntityActionAccepted(
            action = action,
            occurredAt = instant,
        )
}

private suspend fun IntegrationActionPreparer.prepareAndExecute(
    accepted: EntityActionAccepted,
) {
    expectThat(prepare(action = accepted.action))
        .isA<IntegrationActionPreparer.Result.Prepared>()
        .subject
        .execution
        .execute(accepted = accepted)
}

fun Assertion.Builder<ByteArray>.isEqualTo(expected: JsonObject): Assertion.Builder<ByteArray> = assert(
    description = "is equal to {}",
    expected = expected,
) {
    when (it.decodeToString()) {
        expected.toString() -> pass()
        else -> fail()
    }
}
