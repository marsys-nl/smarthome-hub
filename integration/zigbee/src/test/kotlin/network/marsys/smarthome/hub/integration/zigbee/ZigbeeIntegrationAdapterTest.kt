package network.marsys.smarthome.hub.integration.zigbee

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.contains
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasSize
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.map
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.EntityNaming
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.System
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.FakeEntityQuery
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.infrastructure.mqtt.Message
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState
import network.marsys.smarthome.hub.integration.zigbee.helper.FakeVerifyEntityActions
import network.marsys.smarthome.hub.integration.zigbee.helper.lightEntity
import network.marsys.smarthome.hub.integration.zigbee.helper.receive
import network.marsys.smarthome.hub.integration.zigbee.helper.thermostatEntity
import network.marsys.smarthome.hub.integration.zigbee.helper.thermostatState
import network.marsys.smarthome.hub.integration.zigbee.helper.withZigbeeIntegrationAdapter
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val ZigbeeIntegrationAdapterTest by testSuite(
    name = "Zigbee integration adapter tests",
) {
    test(name = "Receiving a light device should provision a Light entity") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(lightJson())

                val event = awaitItem()

                expectThat(event)
                    .isEqualTo(
                        EntityProvisioned(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            type = Light,
                            naming = EntityNaming(
                                key = TranslationKey("light.kitchen"),
                            ),
                            occurredAt = instant,
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving multiple light devices should provision multiple Light entities") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    devices = arrayOf(
                        lightJson(
                            ieeeAddress = "0x001",
                            friendlyName = "light.kitchen",
                        ),
                        lightJson(
                            ieeeAddress = "0x002",
                            friendlyName = "light.living-room",
                        ),
                    ),
                )

                val events = listOf(awaitItem(), awaitItem())

                expectThat(events)
                    .contains(
                        listOf(
                            EntityProvisioned(
                                identifier = EntityIdentifier("zigbee.0x001"),
                                type = Light,
                                naming = EntityNaming(
                                    key = TranslationKey("light.kitchen"),
                                ),
                                occurredAt = instant,
                            ),
                            EntityProvisioned(
                                identifier = EntityIdentifier("zigbee.0x002"),
                                type = Light,
                                naming = EntityNaming(
                                    key = TranslationKey("light.living-room"),
                                ),
                                occurredAt = instant,
                            ),
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving different device types should only provision recognized entities") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    devices = arrayOf(
                        lightJson(),
                        unrecognizedJson(),
                    ),
                )

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityProvisioned(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            type = Light,
                            naming = EntityNaming(
                                key = TranslationKey("light.kitchen"),
                            ),
                            occurredAt = instant,
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an unsupported device should not provision an entity") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    lightJson(supported = false),
                )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving a disabled device should not provision an entity") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    lightJson(disabled = true),
                )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an unrecognized device should not provision an entity") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(unrecognizedJson())

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an empty device snapshot should not provision entities") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive()

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving a light without a semantic friendly name should use default naming") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    lightJson(
                        friendlyName = "0x943469fffeb3c843",
                    ),
                )

                expectThat(awaitItem()).isEqualTo(
                    EntityProvisioned(
                        identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                        type = Light,
                        naming = Light.naming(),
                        occurredAt = instant,
                    ),
                )
            }
        }
    }

    test(name = "Receiving a light with an unrelated friendly name should use default naming") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    lightJson(
                        friendlyName = "dimmer_123",
                    ),
                )

                expectThat(awaitItem()).isEqualTo(
                    EntityProvisioned(
                        identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                        type = Light,
                        naming = Light.naming(),
                        occurredAt = instant,
                    ),
                )
            }
        }
    }

    test(name = "Renaming an unprovisioned device should not change the entity identifier") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    lightJson(
                        friendlyName = "light.kitchen",
                    ),
                )

                val original = awaitItem() as EntityProvisioned

                client.receive(
                    lightJson(
                        friendlyName = "light.kitchen-ceiling",
                    ),
                )

                val renamed = awaitItem() as EntityProvisioned

                expectThat(renamed.identifier)
                    .isEqualTo(original.identifier)

                expectThat(renamed.naming)
                    .isEqualTo(
                        EntityNaming(
                            key = TranslationKey("light.kitchen-ceiling"),
                        ),
                    )
            }
        }
    }

    test(name = "Devices with identical friendly names should have different entity identifiers") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    devices = arrayOf(
                        lightJson(
                            ieeeAddress = "0x001",
                            friendlyName = "light.kitchen",
                        ),
                        lightJson(
                            ieeeAddress = "0x002",
                            friendlyName = "light.kitchen",
                        ),
                    ),
                )

                val first = awaitItem() as EntityProvisioned
                val second = awaitItem() as EntityProvisioned

                expectThat(first.identifier)
                    .isEqualTo(EntityIdentifier("zigbee.0x001"))

                expectThat(second.identifier)
                    .isEqualTo(EntityIdentifier("zigbee.0x002"))
            }
        }
    }

    test(name = "Receiving an identical snapshot before successful provisioning should propose provisioning again") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                val device = lightJson()

                client.receive(device)
                val first = awaitItem()

                client.receive(device)
                val second = awaitItem()

                expectThat(second)
                    .isEqualTo(first)

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving device information on an unrelated topic should be ignored") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    topic = "zigbee2mqtt/bridge/other",
                    payload = "[${lightJson()}]",
                )

                runCurrent()
                expectNoEvents()

                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()
            }
        }
    }

    test(name = "Receiving invalid device information should not stop message processing") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    topic = "zigbee2mqtt/bridge/devices",
                    payload = "invalid-json",
                )

                runCurrent()
                expectNoEvents()

                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()
            }
        }
    }

    test(name = "Restarting the integration should resubscribe to Zigbee2MQTT") {
        runTest {
            withZigbeeIntegrationAdapter { client, adapter ->
                adapter.restart()

                client.subscription.await()

                client.receive(lightJson())

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityProvisioned(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            type = Light,
                            naming = EntityNaming(
                                key = TranslationKey("light.kitchen"),
                            ),
                            occurredAt = instant,
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an already provisioned device should not provision an entity") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(entity = lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(devices = arrayOf(lightJson()))

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an already discovered device should not provision an entity") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(
                    entity = lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(Brightness(current = 50.0.percent)),
                        ),
                    ),
                )
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving provisioned and unprovisioned devices should only provision unknown entities") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(entity = lightEntity(ieeeAddress = "0x001"))
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(
                    devices = arrayOf(
                        lightJson(
                            ieeeAddress = "0x001",
                            friendlyName = "light.kitchen",
                        ),
                        lightJson(
                            ieeeAddress = "0x002",
                            friendlyName = "light.living-room",
                        ),
                    ),
                )

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityProvisioned(
                            identifier = EntityIdentifier("zigbee.0x002"),
                            type = Light,
                            naming = EntityNaming(
                                key = TranslationKey("light.living-room"),
                            ),
                            occurredAt = instant,
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an identical snapshot after successful provisioning should not propose provisioning again") {
        runTest {
            val query = FakeEntityQuery()

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                val device = lightJson()

                client.receive(device)

                expectThat(awaitItem())
                    .isEqualTo(
                        EntityProvisioned(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            type = Light,
                            naming = EntityNaming(
                                key = TranslationKey("light.kitchen"),
                            ),
                            occurredAt = instant,
                        ),
                    )

                query.register(entity = lightEntity())

                client.receive(device)

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Renaming a provisioned device should not propose provisioning again") {
        runTest {
            val query = FakeEntityQuery()

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(
                    lightJson(
                        friendlyName = "light.kitchen",
                    ),
                )

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                query.register(entity = lightEntity())

                client.receive(
                    lightJson(
                        friendlyName = "light.kitchen-ceiling",
                    ),
                )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving state for a provisioned light should discover the entity") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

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
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        FakeVerifyEntityActions.Verification(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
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

    test(name = "Receiving state without an optional capability should discover the entity") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Unsupported>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an incomplete state should verify capabilities without discovering the entity") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        FakeVerifyEntityActions.Verification(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            capabilities = listOf(
                                Brightness(current = 50.percent),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    test(name = "Receiving complementary partial states should discover the entity and verify each observation independently") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                runCurrent()
                expectNoEvents()

                val identifier = EntityIdentifier("zigbee.0x943469fffeb3c843")

                val brightnessVerification = FakeVerifyEntityActions.Verification(
                    identifier = identifier,
                    capabilities = listOf(
                        Brightness(current = 50.percent),
                    ),
                    receivedAt = instant,
                )

                expectThat(verifier.verifications)
                    .containsExactly(brightnessVerification)

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isEqualTo(
                        Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(
                                Brightness(current = 50.percent),
                            ),
                        ),
                    )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        brightnessVerification,
                        FakeVerifyEntityActions.Verification(
                            identifier = identifier,
                            capabilities = listOf(
                                OnOff(current = true),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    test(name = "Receiving state before successful provisioning should postpone discovery") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery()

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .isEmpty()

                query.register(lightEntity())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving changed state for a discovered entity should publish capability updates") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(
                    lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(Brightness(current = 50.0.percent)),
                        ),
                    ),
                )
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "OFF",
                            "brightness": 254
                        }
                    """.trimIndent(),
                )

                val events = listOf(awaitItem(), awaitItem())

                expectThat(events)
                    .hasSize(2)
                    .contains(
                        listOf(
                            CapabilityUpdated(
                                identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                                capability = OnOff(current = false),
                                occurredAt = instant,
                            ),
                            CapabilityUpdated(
                                identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                                capability = Brightness(current = 100.0.percent),
                                occurredAt = instant,
                            ),
                        ),
                    )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        FakeVerifyEntityActions.Verification(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            capabilities = listOf(
                                OnOff(current = false),
                                Brightness(current = 100.percent),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    test(name = "Receiving invalid device state should preserve previously received state and not stop message processing") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                runCurrent()
                expectNoEvents()

                val brightnessVerification = FakeVerifyEntityActions.Verification(
                    identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                    capabilities = listOf(
                        Brightness(current = 50.percent),
                    ),
                    receivedAt = instant,
                )

                expectThat(verifier.verifications)
                    .containsExactly(brightnessVerification)

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = "invalid-json",
                )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(brightnessVerification)

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .containsExactly(
                        brightnessVerification,
                        FakeVerifyEntityActions.Verification(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            capabilities = listOf(
                                OnOff(current = true),
                            ),
                            receivedAt = instant,
                        ),
                    )
            }
        }
    }

    test(name = "Receiving state for an unknown device should not register its state") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .isEmpty()

                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Unsupported>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving state for an unsupported device should not discover the entity") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(
                    lightJson(supported = false),
                )

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "ON",
                            "brightness": 127
                        }
                    """.trimIndent(),
                )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .isEmpty()
            }
        }
    }

    test(name = "Rediscovering a removed device should not use previously received device state") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                runCurrent()
                expectNoEvents()

                // Remove all devices from the snapshot.
                client.receive()

                runCurrent()
                expectNoEvents()

                // Register the device again.
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Unsupported>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Restarting the integration should discard previously received device state") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                runCurrent()
                expectNoEvents()

                adapter.restart()

                expectThat(client.subscription.await())
                    .containsExactly("zigbee2mqtt/#")

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "OFF"}""",
                )

                runCurrent()
                expectNoEvents()

                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Unsupported>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving state for an entity of a mismatched type should not discover the entity") {
        runTest {
            val verifier = FakeVerifyEntityActions()
            val query = FakeEntityQuery().apply {
                register(
                    System(
                        identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                        naming = System.naming(),
                        state = System.State.Unknown,
                    ),
                )
            }

            withZigbeeIntegrationAdapter(
                query = query,
                verifyEntityActions = verifier,
            ) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "ON",
                            "brightness": 127
                        }
                    """.trimIndent(),
                )

                runCurrent()
                expectNoEvents()

                expectThat(verifier.verifications)
                    .isEmpty()
            }
        }
    }

    test(name = "Receiving state during provisioning should discover the entity after provisioning has completed") {
        runTest {
            val query = FakeEntityQuery()

            val started = CompletableDeferred<Unit>()
            val completed = CompletableDeferred<Unit>()

            val publisher = FakeEntityEventPublisher { event ->
                if (event is EntityProvisioned) {
                    started.complete(Unit)
                    completed.await()
                    query.register(lightEntity())
                }

                EntityEventPublisher.Result.Accepted
            }

            withZigbeeIntegrationAdapter(
                query = query,
                publisher = publisher,
            ) { client, _ ->
                client.receive(lightJson())

                started.await()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "ON",
                            "brightness": 127
                        }
                    """.trimIndent(),
                )

                runCurrent()
                expectNoEvents()

                completed.complete(Unit)

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving state during discovery should not discover the entity again after discovery has completed") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            val started = CompletableDeferred<Unit>()
            val completed = CompletableDeferred<Unit>()

            val state = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(
                    Brightness(current = 50.0.percent),
                ),
            )

            val publisher = FakeEntityEventPublisher { event ->
                if (event is EntityDiscovered) {
                    started.complete(Unit)

                    completed.await()

                    query.register(
                        entity = lightEntity(
                            state = state,
                        ),
                    )
                }

                EntityEventPublisher.Result.Accepted
            }

            withZigbeeIntegrationAdapter(
                query = query,
                publisher = publisher,
            ) { client, _ ->
                client.receive(lightJson())

                val payload = """
                    {
                        "state": "ON",
                        "brightness": 127
                    }
                """.trimIndent()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = payload,
                )

                started.await()

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = payload,
                )

                runCurrent()
                expectNoEvents()

                completed.complete(Unit)

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving a previously undiscovered capability should discover the entity again") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"state": "ON"}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Unsupported>()
                    }

                query.register(
                    lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(null),
                        ),
                    ),
                )

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """{"brightness": 127}""",
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Discovering a new capability should include updated values of existing capabilities") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(
                    entity = lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(null),
                        ),
                    ),
                )
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                client.receive(
                    topic = "zigbee2mqtt/light.kitchen",
                    payload = """
                        {
                            "state": "OFF",
                            "brightness": 127
                        }
                    """.trimIndent(),
                )

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<Light.State.Known>()
                    .with(Light.State.Known::onOff) {
                        isA<Capability.Required<OnOff>>()
                    }
                    .with(Light.State.Known::brightness) {
                        isA<Capability.Available<Brightness>>()
                    }

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving a new device should request its readable state") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(lightJson())

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                expectThat(client.published)
                    .single()
                    .with(Message::topic) {
                        isEqualTo("zigbee2mqtt/light.kitchen/get")
                    }
                    .with(Message::payload) {
                        get { Json.parseToJsonElement(string = decodeToString()) }
                            .isEqualTo(
                                buildJsonObject {
                                    put("state", "")
                                    put("brightness", "")
                                },
                            )
                    }

                expectNoEvents()
            }
        }
    }

    test(name = "Failing to request device state should not stop message processing") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.onPublish = { _, _ ->
                    throw PublishException("Failed to request device state.")
                }

                client.receive(lightJson())

                runCurrent()

                expectThat(client.published)
                    .isEmpty()

                expectNoEvents()

                client.onPublish = { _, _ -> }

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
                        EntityDiscovered(
                            identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
                            state = Light.State.Known(
                                onOff = required(OnOff(current = true)),
                                brightness = optional(
                                    Brightness(current = 50.percent),
                                ),
                            ),
                            occurredAt = instant,
                        ),
                    )

                runCurrent()
                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an already provisioned device should still request its state") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                runCurrent()

                expectNoEvents()

                expectThat(client.published)
                    .single()
                    .get(Message::topic)
                    .isEqualTo("zigbee2mqtt/light.kitchen/get")
            }
        }
    }

    test(name = "Receiving an already discovered device should still request its state") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(
                    lightEntity(
                        state = Light.State.Known(
                            onOff = required(OnOff(current = true)),
                            brightness = optional(
                                Brightness(current = 50.0.percent),
                            ),
                        ),
                    ),
                )
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                runCurrent()

                expectNoEvents()

                expectThat(client.published)
                    .single()
                    .get(Message::topic)
                    .isEqualTo("zigbee2mqtt/light.kitchen/get")
            }
        }
    }

    test(name = "Receiving multiple recognized device types should provision them and request their state") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    devices = arrayOf(
                        lightJson(),
                        thermostatJson(),
                    ),
                )

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                expectNoEvents()

                expectThat(client.published)
                    .hasSize(2)
                    .map { it.topic }
                    .contains(
                        "zigbee2mqtt/light.kitchen/get",
                        "zigbee2mqtt/thermostat.office/get",
                    )
            }
        }
    }

    testSuite(name = "Receiving devices that cannot be initialized") {
        val scenarios = mapOf(
            "unsupported device" to lightJson(
                supported = false,
            ),
            "disabled device" to lightJson(
                disabled = true,
            ),
            "unsuccessfully interviewed device" to lightJson(
                state = ZigbeeInterviewState.FAILED,
            ),
        )

        scenarios.forEach { (name, device) ->
            test(name = "Receiving an $name should not request its state") {
                runTest {
                    withZigbeeIntegrationAdapter { client, _ ->
                        client.receive(device)

                        runCurrent()

                        expectNoEvents()

                        expectThat(client.published)
                            .isEmpty()
                    }
                }
            }
        }
    }

    test(name = "Receiving a device without readable properties should not request its state") {
        runTest {
            withZigbeeIntegrationAdapter { client, _ ->
                client.receive(
                    lightJson(
                        stateAccess = 3,
                        brightnessAccess = 3,
                    ),
                )

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()

                runCurrent()

                expectThat(client.published)
                    .isEmpty()

                expectNoEvents()
            }
        }
    }

    test(name = "Receiving an identical snapshot should not request device state again") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                val device = lightJson()

                client.receive(device)

                runCurrent()

                expectThat(client.published)
                    .single()

                client.receive(device)

                runCurrent()

                expectThat(client.published)
                    .single()

                expectNoEvents()
            }
        }
    }

    test(name = "Receiving a previously removed device should request its state again") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson())

                runCurrent()

                expectThat(client.published)
                    .single()

                client.receive()

                runCurrent()

                expectThat(client.published)
                    .single()

                client.receive(lightJson())

                runCurrent()

                expectThat(client.published)
                    .hasSize(2)

                expectNoEvents()
            }
        }
    }

    test(name = "Restarting the integration should request device state after receiving a new snapshot") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, adapter ->
                client.receive(lightJson())

                runCurrent()

                expectThat(client.published)
                    .single()

                adapter.restart()

                expectThat(client.subscription.await())
                    .containsExactly("zigbee2mqtt/#")

                expectThat(client.published)
                    .single()

                client.receive(lightJson())

                runCurrent()

                expectThat(client.published)
                    .hasSize(2)

                expectNoEvents()
            }
        }
    }

    test(name = "Receiving a device with newly readable properties should request its state again") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(
                    lightJson(brightnessAccess = 3),
                )

                runCurrent()

                expectThat(client.published)
                    .single()

                client.receive(
                    lightJson(brightnessAccess = 7),
                )

                runCurrent()

                expectThat(client.published)
                    .hasSize(2)

                expectThat(
                    subject = Json.parseToJsonElement(
                        string = client.published.last()
                            .payload.decodeToString(),
                    ),
                ).isEqualTo(
                    buildJsonObject {
                        put("state", "")
                        put("brightness", "")
                    },
                )

                expectNoEvents()
            }
        }
    }

    test(name = "Enabling a registered device should request its state") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(lightJson(disabled = true))

                runCurrent()

                expectThat(client.published)
                    .isEmpty()

                client.receive(lightJson(disabled = false))

                runCurrent()

                expectThat(client.published)
                    .single()

                expectNoEvents()
            }
        }
    }

    test(name = "Renaming a registered device should not request its state again") {
        runTest {
            val query = FakeEntityQuery().apply {
                register(lightEntity())
            }

            withZigbeeIntegrationAdapter(query = query) { client, _ ->
                client.receive(
                    lightJson(friendlyName = "light.kitchen"),
                )

                runCurrent()

                expectThat(client.published)
                    .single()

                client.receive(
                    lightJson(friendlyName = "light.living-room"),
                )

                runCurrent()

                expectThat(client.published)
                    .single()

                expectNoEvents()
            }
        }
    }

    testSuite(
        name = "Thermostat integration",
    ) {
        test(name = "Receiving a thermostat device should provision a Thermostat entity and request its readable state") {
            runTest {
                withZigbeeIntegrationAdapter { client, _ ->
                    client.receive(thermostatJson())

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityProvisioned(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                type = Thermostat,
                                naming = EntityNaming(
                                    key = TranslationKey("thermostat.office"),
                                ),
                                occurredAt = instant,
                            ),
                        )

                    runCurrent()

                    expectThat(client.published)
                        .single()
                        .with(Message::topic) {
                            isEqualTo("zigbee2mqtt/thermostat.office/get")
                        }
                        .with(Message::payload) {
                            get {
                                Json.parseToJsonElement(
                                    string = decodeToString(),
                                )
                            }.isEqualTo(
                                buildJsonObject {
                                    put("system_mode", "")
                                    put("running_state", "")
                                    put("local_temperature", "")
                                    put("occupied_heating_setpoint", "")
                                    put("child_lock", "")
                                    put("open_window", "")
                                },
                            )
                        }

                    expectNoEvents()
                }
            }
        }

        test(name = "Receiving state for a provisioned thermostat should discover the entity") {
            runTest {
                val verifier = FakeVerifyEntityActions()
                val query = FakeEntityQuery().apply {
                    register(entity = thermostatEntity())
                }

                withZigbeeIntegrationAdapter(
                    query = query,
                    verifyEntityActions = verifier,
                ) { client, _ ->
                    client.receive(thermostatJson())

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = thermostatPayload(),
                    )

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityDiscovered(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                state = thermostatState,
                                occurredAt = instant,
                            ),
                        )

                    runCurrent()
                    expectNoEvents()

                    val verification = verifier.verifications.single()

                    expectThat(verification.identifier)
                        .isEqualTo(
                            EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                        )

                    expectThat(verification.capabilities.toSet())
                        .isEqualTo(
                            thermostatState.capabilities
                                .map { it.value }
                                .toSet(),
                        )

                    expectThat(verification.receivedAt)
                        .isEqualTo(instant)
                }
            }
        }

        test(name = "Receiving complementary thermostat states should discover the entity and verify each observation independently") {
            runTest {
                val verifier = FakeVerifyEntityActions()
                val query = FakeEntityQuery().apply {
                    register(entity = thermostatEntity())
                }

                withZigbeeIntegrationAdapter(
                    query = query,
                    verifyEntityActions = verifier,
                ) { client, _ ->
                    client.receive(thermostatJson())

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """
                            {
                                "local_temperature": 19.4,
                                "running_state": "idle"
                            }
                        """.trimIndent(),
                    )

                    runCurrent()
                    expectNoEvents()

                    val firstCapabilities = setOf(
                        thermostatState.temperatures.current.value,
                        thermostatState.status.value,
                    )

                    expectThat(verifier.verifications)
                        .single()
                        .with(FakeVerifyEntityActions.Verification::capabilities) {
                            get { toSet() }
                                .isEqualTo(firstCapabilities)
                        }

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """
                            {
                                "system_mode": "auto",
                                "occupied_heating_setpoint": 18,
                                "child_lock": "UNLOCK",
                                "open_window": "ON"
                            }
                        """.trimIndent(),
                    )

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityDiscovered(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                state = thermostatState,
                                occurredAt = instant,
                            ),
                        )

                    runCurrent()
                    expectNoEvents()

                    expectThat(verifier.verifications)
                        .hasSize(2)

                    val secondCapabilities = thermostatState.capabilities
                        .map { it.value }
                        .toSet() - firstCapabilities

                    expectThat(
                        verifier.verifications.last().capabilities.toSet(),
                    ).isEqualTo(secondCapabilities)
                }
            }
        }

        test(name = "Receiving a changed thermostat temperature should publish a contextual capability update") {
            runTest {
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
                    verifyEntityActions = verifier,
                ) { client, _ ->
                    client.receive(thermostatJson())

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = thermostatPayload(),
                    )

                    runCurrent()
                    expectNoEvents()

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """{"local_temperature": 19.8}""",
                    )

                    val temperature = MeasureTemperature(
                        current = 19.8.celsius,
                        context = TemperatureType.Current,
                    )

                    expectThat(awaitItem())
                        .isEqualTo(
                            CapabilityUpdated(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                capability = temperature,
                                occurredAt = instant,
                            ),
                        )

                    runCurrent()
                    expectNoEvents()

                    expectThat(verifier.verifications)
                        .hasSize(2)

                    expectThat(verifier.verifications.last())
                        .isEqualTo(
                            FakeVerifyEntityActions.Verification(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                capabilities = listOf(temperature),
                                receivedAt = instant,
                            ),
                        )
                }
            }
        }

        test(name = "Receiving a changed system mode should publish updates for all affected capabilities") {
            runTest {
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
                    verifyEntityActions = verifier,
                ) { client, _ ->
                    client.receive(thermostatJson())

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = thermostatPayload(),
                    )

                    runCurrent()
                    expectNoEvents()

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """{"system_mode": "off"}""",
                    )

                    val identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e")

                    val events = listOf(
                        awaitItem(),
                        awaitItem(),
                    )

                    expectThat(events)
                        .hasSize(2)
                        .contains(
                            listOf(
                                CapabilityUpdated(
                                    identifier = identifier,
                                    capability = OnOff(current = false),
                                    occurredAt = instant,
                                ),
                                CapabilityUpdated(
                                    identifier = identifier,
                                    capability = ScheduledMode(current = false),
                                    occurredAt = instant,
                                ),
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
                            OnOff(current = false),
                            ScheduledMode(current = false),
                            thermostatState.mode.value,
                        ),
                    )
                }
            }
        }

        test(name = "Receiving a previously undiscovered thermostat capability should discover the entity again") {
            runTest {
                val query = FakeEntityQuery().apply {
                    register(entity = thermostatEntity())
                }

                withZigbeeIntegrationAdapter(query = query) { client, _ ->
                    client.receive(thermostatJson())

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = thermostatPayload(
                            childLock = null,
                            openWindow = null,
                        ),
                    )

                    val initialState = thermostatState.copy(
                        childLock = Capability.Unsupported,
                        windowDetection = Capability.Unsupported,
                    )

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityDiscovered(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                state = initialState,
                                occurredAt = instant,
                            ),
                        )

                    query.register(
                        entity = thermostatEntity(
                            state = initialState,
                        ),
                    )

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """{"child_lock": "UNLOCK"}""",
                    )

                    val discoveredState = initialState.copy(
                        childLock = optional(ChildLock(current = false)),
                    )

                    expectThat(awaitItem())
                        .isEqualTo(
                            EntityDiscovered(
                                identifier = EntityIdentifier("zigbee.0xc09b9efffeadb91e"),
                                state = discoveredState,
                                occurredAt = instant,
                            ),
                        )

                    query.register(
                        entity = thermostatEntity(
                            state = discoveredState,
                        ),
                    )

                    client.receive(
                        topic = "zigbee2mqtt/thermostat.office",
                        payload = """{"child_lock": "UNLOCK"}""",
                    )

                    runCurrent()
                    expectNoEvents()
                }
            }
        }
    }
}

private val instant: Instant =
    Instant.parse("2026-01-01T12:00:00Z")

internal fun lightJson(
    ieeeAddress: String = "0x943469fffeb3c843",
    friendlyName: String = "light.kitchen",
    supported: Boolean = true,
    disabled: Boolean = false,
    stateAccess: Int = 7,
    brightnessAccess: Int = 7,
    state: ZigbeeInterviewState = ZigbeeInterviewState.SUCCESSFUL,
): String = """
    {
        "ieee_address": "$ieeeAddress",
        "friendly_name": "$friendlyName",
        "supported": $supported,
        "disabled": $disabled,
        "interview_state": "$state",
        "definition": {
            "model": "ROB_200-011-0",
            "vendor": "ROBB",
            "description": "Zigbee AC phase-cut dimmer",
            "exposes": [
                {
                    "type": "light",
                    "features": [
                        {
                            "type": "binary",
                            "name": "state",
                            "property": "state",
                            "access": $stateAccess,
                            "value_on": "ON",
                            "value_off": "OFF"
                        },
                        {
                            "type": "numeric",
                            "name": "brightness",
                            "property": "brightness",
                            "access": $brightnessAccess,
                            "value_min": 0,
                            "value_max": 254
                        }
                    ]
                }
            ]
        }
    }
""".trimIndent()

internal fun thermostatJson(
    ieeeAddress: String = "0xc09b9efffeadb91e",
    friendlyName: String = "thermostat.office",
    state: ZigbeeInterviewState = ZigbeeInterviewState.SUCCESSFUL,
): String = """
    {
        "ieee_address": "$ieeeAddress",
        "friendly_name": "$friendlyName",
        "supported": true,
        "disabled": false,
        "interview_state": "$state",
        "definition": {
            "model": "TRVZB",
            "vendor": "SONOFF",
            "description": "Zigbee thermostatic radiator valve",
            "exposes": [
                {
                    "type": "climate",
                    "features": [
                        {
                            "type": "numeric",
                            "name": "local_temperature",
                            "property": "local_temperature",
                            "access": 5,
                            "unit": "°C"
                        },
                        {
                            "type": "numeric",
                            "name": "occupied_heating_setpoint",
                            "property": "occupied_heating_setpoint",
                            "access": 7,
                            "unit": "°C",
                            "value_min": 4,
                            "value_max": 35,
                            "value_step": 0.5
                        },
                        {
                            "type": "enum",
                            "name": "system_mode",
                            "property": "system_mode",
                            "access": 7,
                            "values": ["off", "auto", "heat"]
                        },
                        {
                            "type": "enum",
                            "name": "running_state",
                            "property": "running_state",
                            "access": 5,
                            "values": ["idle", "heat"]
                        }
                    ]
                },
                {
                    "type": "binary",
                    "name": "child_lock",
                    "property": "child_lock",
                    "access": 7,
                    "value_on": "LOCK",
                    "value_off": "UNLOCK"
                },
                {
                    "type": "binary",
                    "name": "open_window",
                    "property": "open_window",
                    "access": 7,
                    "value_on": "ON",
                    "value_off": "OFF"
                },
                {
                    "type": "numeric",
                    "name": "battery",
                    "property": "battery",
                    "access": 1,
                    "unit": "%",
                    "value_min": 0,
                    "value_max": 100
                }
            ]
        }
    }
""".trimIndent()

internal fun unrecognizedJson(
    ieeeAddress: String = "0x0000000000000000",
    friendlyName: String = "unrecognized.device",
    state: ZigbeeInterviewState = ZigbeeInterviewState.SUCCESSFUL,
): String = """
    {
        "ieee_address": "$ieeeAddress",
        "friendly_name": "$friendlyName",
        "supported": true,
        "disabled": false,
        "interview_state": "$state",
        "definition": {
            "model": "UNRECOGNIZED",
            "vendor": "UNKNOWN",
            "description": "Unrecognized Zigbee device",
            "exposes": []
        }
    }
""".trimIndent()

internal fun thermostatPayload(
    childLock: String? = "UNLOCK",
    openWindow: String? = "ON",
): String = buildJsonObject {
    put("system_mode", "auto")
    put("running_state", "idle")
    put("local_temperature", 19.4)
    put("occupied_heating_setpoint", 18)

    childLock?.let {
        put("child_lock", childLock)
    }

    openWindow?.let {
        put("open_window", openWindow)
    }
}.toString()
