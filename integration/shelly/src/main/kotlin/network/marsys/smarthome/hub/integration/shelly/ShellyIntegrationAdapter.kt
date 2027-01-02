package network.marsys.smarthome.hub.integration.shelly

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.integration.application.IntegrationAdapter
import network.marsys.smarthome.hub.feature.integration.application.IntegrationLifecycleController
import network.marsys.smarthome.hub.feature.integration.application.comparison.EntityStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.SmartPlugStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.compareState
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityQuery
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import network.marsys.smarthome.hub.infrastructure.mqtt.Message
import network.marsys.smarthome.hub.infrastructure.mqtt.MqttClient
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.infrastructure.mqtt.SubscriptionEvent
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice
import network.marsys.smarthome.hub.integration.shelly.internal.ShellyDeviceRegistry
import network.marsys.smarthome.hub.integration.shelly.internal.ShellyEntityIdentifierMapper
import network.marsys.smarthome.hub.integration.shelly.internal.ShellyEntityRecognizer
import kotlin.time.Clock

class ShellyIntegrationAdapter(
    override val identifier: IntegrationIdentifier = IntegrationIdentifier("integration.shelly"),
    private val configuration: ShellyIntegrationConfiguration = ShellyIntegrationConfiguration(),
    private val client: MqttClient,
    private val publisher: EntityEventPublisher,
    private val query: EntityQuery,
    private val clock: Clock,
    scope: CoroutineScope,
) : IntegrationAdapter {
    private val logger = KotlinLogging.logger { }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val lifecycle = IntegrationLifecycleController(
        scope = scope,
        onStart = {
            registry.clear()

            launch {
                client.subscribe("${configuration.baseTopic}/#")
                    .collect { event ->
                        when (event) {
                            SubscriptionEvent.Ready ->
                                requestAnnouncement()

                            is SubscriptionEvent.Received ->
                                process(message = event.message)
                        }
                    }
            }
        },
    )

    override val status: StateFlow<Integration.Status> = lifecycle.status

    override suspend fun start() = lifecycle.start()
    override suspend fun stop() = lifecycle.stop()
    override suspend fun restart() = lifecycle.restart()

    private val registry = ShellyDeviceRegistry()
    private val recognizer = ShellyEntityRecognizer()
    private val entityIdentifierMapper = ShellyEntityIdentifierMapper(
        prefix = configuration.integrationPrefix,
    )

    private suspend fun requestAnnouncement() {
        try {
            client.publish(
                topic = "${configuration.baseTopic}/command",
                payload = "announce".encodeToByteArray(),
            )
        } catch (exception: PublishException) {
            logger.warn(exception) {
                "Failed to request Shelly device announcements."
            }
        }
    }

    private suspend fun process(message: Message) {
        when (message.topic) {
            "${configuration.baseTopic}/announce" ->
                processAnnouncement(message = message)

            else ->
                processDeviceMessage(message = message)
        }
    }

    private suspend fun processAnnouncement(message: Message) {
        val device = try {
            json.decodeFromString<ShellyDevice>(message.payload.decodeToString())
        } catch (exception: SerializationException) {
            logger.warn(exception) {
                "Failed to deserialize Shelly device announcement."
            }
            return
        }

        registry.handle(device = device)

        val type = recognizer.recognize(device = device)
            ?: return

        val identifier = entityIdentifierMapper.from(device = device)

        if (query.findByIdentifier(identifier = identifier) != null) {
            return
        }

        publisher.publish(
            event = EntityProvisioned(
                identifier = identifier,
                type = type,
                naming = type.naming(),
                occurredAt = clock.now(),
            ),
        )
    }

    private suspend fun processDeviceMessage(message: Message) {
        val device = registry.findByTopic(topic = message.topic, base = configuration.baseTopic)
            ?: return

        val identifier = entityIdentifierMapper.from(device = device)
        val entity = query.findByIdentifier(identifier = identifier)
            ?: return

        val comparison = when (message.topic) {
            "${configuration.baseTopic}/${device.id}/relay/0" ->
                processRelayState(entity = entity, message = message)

            else -> return
        }

        val occurredAt = clock.now()

        when (val comparison = comparison ?: return) {
            is EntityStateComparator.Result.DiscoveryRequired ->
                publisher.publish(
                    event = EntityDiscovered(
                        identifier = identifier,
                        state = comparison.state,
                        occurredAt = occurredAt,
                    ),
                )

            is EntityStateComparator.Result.CapabilitiesChanged ->
                comparison.capabilities
                    .forEach { capability ->
                        publisher.publish(
                            event = CapabilityUpdated(
                                identifier = identifier,
                                capability = capability,
                                occurredAt = occurredAt,
                            ),
                        )
                    }

            is EntityStateComparator.Result.Unchanged -> Unit
        }
    }

    private fun processRelayState(entity: Entity, message: Message): EntityStateComparator.Result? {
        val current = when (message.payload.decodeToString()) {
            "on" -> true
            "off" -> false
            else -> return null
        }

        return SmartPlugStateComparator.compareState(
            current = entity.state,
            received = SmartPlug.State.Known(
                onOff = required(OnOff(current = current)),
            ),
        )
    }
}

internal fun ShellyDeviceRegistry.findByTopic(topic: String, base: String = "shellies"): ShellyDevice? {
    val prefix = "$base/"

    if (!topic.startsWith(prefix)) {
        return null
    }

    val identifier = topic.removePrefix(prefix)
        .substringBefore('/', missingDelimiterValue = "")

    if (identifier.isEmpty()) {
        return null
    }

    return findById(id = identifier)
}
