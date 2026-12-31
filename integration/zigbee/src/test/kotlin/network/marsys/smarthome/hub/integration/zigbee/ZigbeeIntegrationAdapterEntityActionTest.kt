package network.marsys.smarthome.hub.integration.zigbee

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.Assertion
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.containsExactlyInAnyOrder
import dev.nmarsman.expect.assertions.filter
import dev.nmarsman.expect.assertions.hasSize
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityQuery
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationActionExecutor
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.infrastructure.mqtt.Message
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState
import network.marsys.smarthome.hub.integration.zigbee.helper.FakeDispatchEntityAction
import network.marsys.smarthome.hub.integration.zigbee.helper.FakeVerifyEntityActions
import network.marsys.smarthome.hub.integration.zigbee.helper.lightEntity
import network.marsys.smarthome.hub.integration.zigbee.helper.receive
import network.marsys.smarthome.hub.integration.zigbee.helper.thermostatEntity
import network.marsys.smarthome.hub.integration.zigbee.helper.thermostatState
import network.marsys.smarthome.hub.integration.zigbee.helper.withZigbeeIntegrationAdapter
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val ZigbeeIntegrationAdapterEntityActionTest by testSuite(
    name = "Zigbee integration adapter entity action tests",
) {
    test(name = "Executing an action for an unrelated entity should return not responsible") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val result = adapter.execute(
                    action = onAction(
                        identifier = EntityIdentifier("system.host"),
                    ),
                )

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.NotResponsible)

                expectThat(dispatcher.requested)
                    .isEmpty()

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for an unknown Zigbee device should return not responsible") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val result = adapter.execute(
                    action = onAction(
                        identifier = EntityIdentifier("zigbee.0x0000000000000001"),
                    ),
                )

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.NotResponsible)

                expectThat(dispatcher.requested)
                    .isEmpty()

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                expectNoEvents()
            }
        }
    }

    test(name = "Executing an on action should publish its command through the action dispatcher") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = onAction()

                client.onPublish = { _, _ ->
                    expectThat(dispatcher.requested)
                        .containsExactly(action)
                }

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(dispatcher.requested)
                    .containsExactly(action)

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
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val result = adapter.execute(
                    action = offAction(),
                )

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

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

    test(name = "Skipping an action dispatch should not publish its command or produce lifecycle events") {
        runTest {
            val dispatcher = FakeDispatchEntityAction(
                result = DispatchEntityAction.Result.Skipped,
            )

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                client.onPublish = { _, _ ->
                    error("A skipped action should not publish a command.")
                }

                val action = onAction()

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(dispatcher.requested)
                    .containsExactly(action)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Executing an action for a renamed device should use its current friendly name") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(lightJson(friendlyName = "light.kitchen"))

                runCurrent()

                client.receive(lightJson(friendlyName = "light.living-room"))

                runCurrent()

                val result = adapter.execute(
                    action = onAction(),
                )

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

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

    test(name = "Executing an action for a device that became unsupported should fail the action") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson(supported = true))

                runCurrent()

                client.receive(lightJson(supported = false))

                runCurrent()

                val action = onAction()

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(dispatcher.requested)
                    .isEmpty()

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = action,
                            occurredAt = instant,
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

    test(name = "Executing an action for a disabled device should fail the action") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson(disabled = false))

                runCurrent()

                client.receive(lightJson(disabled = true))

                runCurrent()

                val action = onAction()

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(dispatcher.requested)
                    .isEmpty()

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = action,
                            occurredAt = instant,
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

    test(name = "Executing an action for an unsuccessfully interviewed device should fail the action") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson(state = ZigbeeInterviewState.SUCCESSFUL))

                runCurrent()

                client.receive(lightJson(state = ZigbeeInterviewState.FAILED))

                runCurrent()

                val action = onAction()

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(dispatcher.requested)
                    .isEmpty()

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = action,
                            occurredAt = instant,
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

    test(name = "Executing an unsupported action should fail the action") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = acceptedAction(
                    action = TargetTemperature.SetTargetTemperature(
                        entity = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                        temperature = 22.0.celsius,
                    ),
                )

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = action,
                            occurredAt = instant,
                        ),
                    )

                expectThat(dispatcher.requested)
                    .isEmpty()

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
            val dispatcher = FakeDispatchEntityAction()

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson(stateAccess = 5))

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                val action = onAction()

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = action,
                            occurredAt = instant,
                        ),
                    )

                expectThat(dispatcher.requested)
                    .isEmpty()

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Failing to publish an action command should fail the action") {
        runTest {
            val dispatcher = FakeDispatchEntityAction()

            withZigbeeIntegrationAdapter(
                dispatchEntityAction = dispatcher,
            ) { client, adapter ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                client.onPublish = { _, _ ->
                    throw PublishException("Failed to publish message")
                }

                val action = onAction()

                val result = adapter.execute(action = action)

                expectThat(result)
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(dispatcher.requested)
                    .containsExactly(action)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = action,
                            occurredAt = instant,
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
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                client.onPublish = { _, _ ->
                    throw PublishException("Failed to publish message")
                }

                val first = onAction()

                expectThat(adapter.execute(action = first))
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityActionFailed(
                            accepted = first,
                            occurredAt = instant,
                        ),
                    )

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .isEmpty()

                client.onPublish = { _, _ -> }

                val second = offAction()

                expectThat(adapter.execute(action = second))
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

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

    test(name = "Executing an action should only update state and complete the action after receiving device state") {
        runTest {
            val action = onAction()

            val query = FakeEntityQuery().apply {
                register(
                    entity = lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = false)),
                            brightness = optional(
                                Brightness(current = 50.percent),
                            ),
                        ),
                    ),
                )
            }

            val completed = EntityActionCompleted(
                accepted = action,
                occurredAt = instant,
            )

            val verifier = FakeVerifyEntityActions(
                completed = listOf(completed),
            )

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, adapter ->
                client.receive(lightJson())

                runCurrent()
                expectNoEvents()

                expectThat(adapter.execute(action = action))
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                expectThat(client.published)
                    .filter { it.topic.endsWith("/set") }
                    .single()

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .isEmpty()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isEqualTo(
                        CapabilityUpdated(
                            identifier = action.identifier,
                            capability = OnOff(current = true),
                            occurredAt = instant,
                        ),
                    )

                expectThat(awaitItem())
                    .isEqualTo(completed)

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        FakeVerifyEntityActions.Verification(
                            identifier = action.identifier,
                            capabilities = listOf(
                                OnOff(current = true),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    test(name = "Receiving an unchanged state should still verify and complete actions") {
        runTest {
            val action = onAction()

            val query = FakeEntityQuery().apply {
                register(
                    entity = lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(
                                Brightness(current = 50.percent),
                            ),
                        ),
                    ),
                )
            }

            val completed = EntityActionCompleted(
                accepted = action,
                occurredAt = instant,
            )

            val verifier = FakeVerifyEntityActions(
                completed = listOf(completed),
            )

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, adapter ->
                client.receive(lightJson())

                runCurrent()
                expectNoEvents()

                expectThat(adapter.execute(action = action))
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .isEmpty()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "ON",
                            "brightness": 127
                        }
                    """.trimIndent(),
                )

                expectThat(awaitItem())
                    .isEqualTo(completed)

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        FakeVerifyEntityActions.Verification(
                            identifier = action.identifier,
                            capabilities = listOf(
                                OnOff(current = true),
                                Brightness(current = 50.percent),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    test(name = "Action verification should preserve the original state observation timestamp") {
        runTest {
            var currentTime = instant

            val clock = object : Clock {
                override fun now(): Instant = currentTime
            }

            val action = onAction()

            val query = FakeEntityQuery().apply {
                register(
                    entity = lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = false)),
                            brightness = optional(
                                Brightness(current = 50.percent),
                            ),
                        ),
                    ),
                )
            }

            val completed = EntityActionCompleted(
                accepted = action,
                occurredAt = instant,
            )

            val verifier = FakeVerifyEntityActions(
                completed = listOf(completed),
            )

            val publisher = FakeEntityEventPublisher { event ->
                if (event is CapabilityUpdated) {
                    expectThat(verifier.verifications)
                        .isEmpty()

                    currentTime += 5.seconds
                }

                EntityEventPublisher.Result.Accepted
            }

            withZigbeeIntegrationAdapter(
                query = query,
                publisher = publisher,
                verifyEntityActions = verifier,
                clock = clock,
            ) { client, adapter ->
                client.receive(lightJson())

                runCurrent()
                expectNoEvents()

                expectThat(adapter.execute(action = action))
                    .isEqualTo(IntegrationActionExecutor.Result.Claimed)

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "ON",
                            "brightness": 127
                        }
                    """.trimIndent(),
                )

                expectThat(awaitItem())
                    .isEqualTo(
                        CapabilityUpdated(
                            identifier = action.identifier,
                            capability = OnOff(current = true),
                            occurredAt = instant,
                        ),
                    )

                expectThat(awaitItem())
                    .isEqualTo(completed)

                runCurrent()
                expectNoEvents()

                expectThat(clock.now())
                    .isEqualTo(instant + 5.seconds)

                expectThat(verifier.verifications)
                    .containsExactly(
                        FakeVerifyEntityActions.Verification(
                            identifier = action.identifier,
                            capabilities = listOf(
                                OnOff(current = true),
                                Brightness(current = 50.percent),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    testSuite(
        name = "Executing thermostat actions",
    ) {
        val identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e")

        listOf(
            OnOff.Toggle.Off(entity = identifier) to
                buildJsonObject {
                    put("system_mode", "off")
                },

            ScheduledMode.Toggle.On(entity = identifier) to
                buildJsonObject {
                    put("system_mode", "auto")
                },

            TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 22.5.celsius,
            ) to buildJsonObject {
                put("occupied_heating_setpoint", 22.5)
            },

            ChildLock.Toggle.On(entity = identifier) to
                buildJsonObject {
                    put("child_lock", "LOCK")
                },

            WindowDetection.Toggle.Off(entity = identifier) to
                buildJsonObject {
                    put("open_window", "OFF")
                },
        ).forEach { (action, expected) ->
            test(name = "Executing $action should publish the corresponding MQTT command") {
                runTest {
                    val dispatch = FakeDispatchEntityAction()

                    val query = FakeEntityQuery().apply {
                        register(
                            entity = thermostatEntity(
                                state = thermostatState,
                            ),
                        )
                    }

                    withZigbeeIntegrationAdapter(
                        query = query,
                        dispatchEntityAction = dispatch,
                    ) { client, adapter ->
                        client.receive(thermostatJson())

                        runCurrent()
                        expectNoEvents()

                        val accepted = EntityActionAccepted(
                            action = action,
                            occurredAt = instant,
                        )

                        expectThat(adapter.execute(accepted))
                            .isEqualTo(
                                IntegrationActionExecutor.Result.Claimed,
                            )

                        expectThat(dispatch.requested)
                            .containsExactly(accepted)

                        expectThat(
                            client.published.filter {
                                it.topic == "zigbee2mqtt/thermostat.office/set"
                            },
                        ).single()
                            .with(Message::payload) {
                                get {
                                    Json.parseToJsonElement(
                                        string = decodeToString(),
                                    )
                                }.isEqualTo(expected)
                            }

                        runCurrent()
                        expectNoEvents()
                    }
                }
            }
        }

        test(name = "Executing an unsupported thermostat action should fail without dispatching") {
            runTest {
                val dispatch = FakeDispatchEntityAction()

                val query = FakeEntityQuery().apply {
                    register(
                        entity = thermostatEntity(
                            state = thermostatState,
                        ),
                    )
                }

                withZigbeeIntegrationAdapter(
                    query = query,
                    dispatchEntityAction = dispatch,
                ) { client, adapter ->
                    client.receive(thermostatJson())

                    runCurrent()
                    expectNoEvents()

                    val accepted = EntityActionAccepted(
                        action = Brightness.SetBrightness(
                            entity = identifier,
                            brightness = 50.percent,
                        ),
                        occurredAt = instant,
                    )

                    expectThat(adapter.execute(accepted))
                        .isEqualTo(
                            IntegrationActionExecutor.Result.Claimed,
                        )

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityActionFailed(
                                accepted = accepted,
                                occurredAt = instant,
                            ),
                        )

                    expectThat(dispatch.requested)
                        .isEmpty()

                    expectThat(
                        client.published.filter {
                            it.topic.endsWith("/set")
                        },
                    ).isEmpty()

                    runCurrent()
                    expectNoEvents()
                }
            }
        }

        test(name = "Changing the target temperature should process the reported scheduled mode change independently") {
            runTest {
                val dispatch = FakeDispatchEntityAction()
                val verifier = FakeVerifyEntityActions()

                val query = FakeEntityQuery().apply {
                    register(
                        entity = thermostatEntity(
                            state = thermostatState,
                        ),
                    )
                }

                withZigbeeIntegrationAdapter(
                    query = query,
                    dispatchEntityAction = dispatch,
                    verifyEntityActions = verifier,
                ) { client, adapter ->
                    client.receive(thermostatJson())

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = thermostatPayload(),
                    )

                    runCurrent()
                    expectNoEvents()

                    val accepted = EntityActionAccepted(
                        action = TargetTemperature.SetTargetTemperature(
                            entity = identifier,
                            temperature = 22.5.celsius,
                        ),
                        occurredAt = instant,
                    )

                    expectThat(adapter.execute(accepted))
                        .isEqualTo(
                            IntegrationActionExecutor.Result.Claimed,
                        )

                    expectThat(dispatch.requested)
                        .containsExactly(accepted)

                    runCurrent()
                    expectNoEvents()

                    // The device reports the requested temperature and
                    // automatically switches from scheduled to manual mode.
                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """
                            {
                                "occupied_heating_setpoint": 22.5,
                                "system_mode": "heat"
                            }
                        """.trimIndent(),
                    )

                    val targetTemperature =
                        thermostatState.temperatures.target.value.copy(
                            current = 22.5.celsius,
                        )

                    val scheduledMode = ScheduledMode(current = false)

                    val events = listOf(
                        awaitItem(),
                        awaitItem(),
                    )

                    expectThat(events)
                        .containsExactlyInAnyOrder(
                            CapabilityUpdated(
                                identifier = identifier,
                                capability = targetTemperature,
                                occurredAt = instant,
                            ),
                            CapabilityUpdated(
                                identifier = identifier,
                                capability = scheduledMode,
                                occurredAt = instant,
                            ),
                        )

                    runCurrent()
                    expectNoEvents()

                    expectThat(verifier.verifications)
                        .hasSize(2)

                    expectThat(
                        verifier.verifications.last().capabilities.toSet(),
                    ).isEqualTo(
                        setOf(
                            targetTemperature,
                            scheduledMode,
                            OnOff(current = true),
                            thermostatState.mode.value,
                        ),
                    )

                    expectThat(verifier.verifications.last().identifier)
                        .isEqualTo(identifier)
                }
            }
        }
    }
}

private val instant: Instant =
    Instant.parse("2026-01-01T12:00:00Z")

private fun acceptedAction(
    action: Entity.Action,
): EntityActionAccepted =
    EntityActionAccepted(
        action = action,
        occurredAt = instant,
    )

private fun onAction(
    identifier: EntityIdentifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
): EntityActionAccepted =
    acceptedAction(
        action = OnOff.Toggle.On(entity = identifier),
    )

private fun offAction(
    identifier: EntityIdentifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
): EntityActionAccepted =
    acceptedAction(
        action = OnOff.Toggle.Off(entity = identifier),
    )

fun Assertion.Builder<ByteArray>.isEqualTo(expected: JsonObject): Assertion.Builder<ByteArray> = assert(
    description = "is equal to {}",
    expected = expected,
) {
    when (it.decodeToString()) {
        expected.toString() -> pass()
        else -> fail()
    }
}
