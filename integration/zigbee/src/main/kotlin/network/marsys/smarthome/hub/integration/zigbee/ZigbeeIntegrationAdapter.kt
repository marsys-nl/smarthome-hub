package network.marsys.smarthome.hub.integration.zigbee

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromStream
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.EntityNaming
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.VerifyEntityActions
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.integration.application.IntegrationAdapter
import network.marsys.smarthome.hub.feature.integration.application.IntegrationLifecycleController
import network.marsys.smarthome.hub.feature.integration.application.comparison.EntityStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.LightStateComparator
import network.marsys.smarthome.hub.feature.integration.application.comparison.ThermostatStateComparator
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationActionExecutor
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityQuery
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import network.marsys.smarthome.hub.infrastructure.mqtt.Message
import network.marsys.smarthome.hub.infrastructure.mqtt.MqttClient
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.infrastructure.mqtt.messages
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.ZigbeeDeviceRegistry
import network.marsys.smarthome.hub.integration.zigbee.internal.ZigbeeDeviceStateRegistry
import network.marsys.smarthome.hub.integration.zigbee.internal.ZigbeeEntityRecognizer
import network.marsys.smarthome.hub.integration.zigbee.internal.ZigbeeEntityStateHandler
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.ZigbeeEntityIdentifierMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action.ZigbeeEntityActionMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action.ZigbeeLightActionMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action.ZigbeeThermostatActionMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state.ZigbeeLightStateMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state.ZigbeeThermostatStateMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.stateHandlerFor
import network.marsys.smarthome.hub.integration.zigbee.internal.stateRequestPayload
import kotlin.time.Clock

class ZigbeeIntegrationAdapter(
    override val identifier: IntegrationIdentifier = IntegrationIdentifier("integration.zigbee"),
    private val configuration: ZigbeeIntegrationConfiguration = ZigbeeIntegrationConfiguration(),
    private val client: MqttClient,
    private val publisher: EntityEventPublisher,
    private val query: EntityQuery,
    private val dispatchEntityAction: DispatchEntityAction,
    private val verifyEntityActions: VerifyEntityActions,
    private val clock: Clock,
    scope: CoroutineScope,
) : IntegrationAdapter, IntegrationActionExecutor {
    private val logger = KotlinLogging.logger { }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val deviceRegistry = ZigbeeDeviceRegistry()
    private val deviceStateRegistry = ZigbeeDeviceStateRegistry()
    private val entityRecognizer = ZigbeeEntityRecognizer()
    private val entityIdentifierMapper = ZigbeeEntityIdentifierMapper(prefix = configuration.integrationPrefix)

    private val actionMappers = mapOf<Entity.Type<*>, ZigbeeEntityActionMapper>(
        Light to ZigbeeLightActionMapper,
        Thermostat to ZigbeeThermostatActionMapper,
    )

    private val stateHandlers = mapOf(
        stateHandlerFor(
            type = Light,
            mapper = ZigbeeLightStateMapper,
            comparator = LightStateComparator,
        ),
        stateHandlerFor(
            type = Thermostat,
            mapper = ZigbeeThermostatStateMapper,
            comparator = ThermostatStateComparator,
        ),
    )

    private val lifecycle = IntegrationLifecycleController(
        scope = scope,
        onStart = {
            deviceRegistry.clear()
            deviceStateRegistry.clear()

            launch {
                client.subscribe("${configuration.baseTopic}/#")
                    .messages()
                    .collect { process(it) }
            }
        },
    )

    override val status: StateFlow<Integration.Status> = lifecycle.status

    override suspend fun execute(action: EntityActionAccepted): IntegrationActionExecutor.Result {
        val device = deviceFor(identifier = action.identifier)
            ?: return IntegrationActionExecutor.Result.NotResponsible

        val command = commandFor(
            device = device,
            action = action.action,
        )

        if (command == null) {
            publisher.publish(
                event = EntityActionFailed(
                    accepted = action,
                    occurredAt = clock.now(),
                ),
            )

            return IntegrationActionExecutor.Result.Claimed
        }

        try {
            dispatchEntityAction.dispatch(accepted = action) {
                client.publish(
                    topic = "${configuration.baseTopic}/${command.device.friendlyName}/set",
                    payload = command.payload
                        .toString()
                        .encodeToByteArray(),
                )
            }
        } catch (exception: PublishException) {
            logger.warn(exception) {
                "Failed to execute action for Zigbee device '${device.ieeeAddress}'."
            }

            publisher.publish(
                event = EntityActionFailed(
                    accepted = action,
                    occurredAt = clock.now(),
                ),
            )
        }

        return IntegrationActionExecutor.Result.Claimed
    }

    override suspend fun start() = lifecycle.start()
    override suspend fun stop() = lifecycle.stop()
    override suspend fun restart() = lifecycle.restart()

    private suspend fun process(message: Message) {
        when (message.topic) {
            "${configuration.baseTopic}/bridge/devices" ->
                processDevices(message)

            else ->
                processPotentialDeviceState(message)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun processDevices(message: Message) {
        val devices = try {
            json.decodeFromStream<List<ZigbeeDevice>>(stream = message.payload.inputStream())
        } catch (exception: SerializationException) {
            logger.warn(exception) {
                "Failed to deserialize Zigbee devices."
            }
            return
        }

        val requests = stateRequestsFor(devices = devices)
        val changes = deviceRegistry.reconcile(snapshot = devices)

        changes.removed.forEach { device ->
            deviceStateRegistry.remove(ieeeAddress = device.ieeeAddress)
        }

        devices.forEach { device ->
            provisionedEventFor(device = device)?.let { event ->
                publisher.publish(event = event)
            }
        }

        requests.forEach { request ->
            requestDeviceState(request = request)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun processPotentialDeviceState(message: Message) {
        val device = deviceRegistry.findByTopic(topic = message.topic, base = configuration.baseTopic)
            ?: return

        val state = try {
            json.decodeFromStream<ZigbeeDeviceState>(stream = message.payload.inputStream())
        } catch (exception: SerializationException) {
            logger.warn(exception) {
                "Failed to deserialize Zigbee device state for device '${device.ieeeAddress}'."
            }
            return
        }

        processDeviceState(device, state)
    }

    private suspend fun processDeviceState(device: ZigbeeDevice, state: ZigbeeDeviceState) {
        val occurredAt = clock.now()

        val merged = deviceStateRegistry.update(
            ieeeAddress = device.ieeeAddress,
            state = state,
        )

        val evaluation = evaluateDeviceState(
            device = device,
            state = state,
            merged = merged,
        ) ?: return

        val identifier = entityIdentifierMapper.from(device)

        when (val comparison = evaluation.comparison) {
            is EntityStateComparator.Result.DiscoveryRequired ->
                publisher.publish(
                    EntityDiscovered(
                        identifier = identifier,
                        state = comparison.state,
                        occurredAt = occurredAt,
                    ),
                )

            is EntityStateComparator.Result.CapabilitiesChanged -> {
                comparison.capabilities.forEach { capability ->
                    publisher.publish(
                        CapabilityUpdated(
                            identifier = identifier,
                            capability = capability,
                            occurredAt = occurredAt,
                        ),
                    )
                }
            }

            is EntityStateComparator.Result.Unchanged, null -> Unit
        }

        verifyEntityActions.verify(
            identifier = identifier,
            capabilities = evaluation.capabilities,
            receivedAt = occurredAt,
        ).forEach {
            publisher.publish(event = it)
        }
    }

    private fun stateRequestsFor(
        devices: List<ZigbeeDevice>,
    ): List<DeviceStateRequest> =
        devices.mapNotNull { device ->
            val previous = deviceRegistry.findByIeeeAddress(
                ieeeAddress = device.ieeeAddress,
            )

            val payload = device.stateRequestPayload(
                previous = previous,
            ) ?: return@mapNotNull null

            DeviceStateRequest(
                device = device,
                payload = payload,
            )
        }

    private fun entityNamingOf(
        device: ZigbeeDevice,
        type: Entity.Type<*>,
    ): EntityNaming =
        when {
            device.friendlyName.startsWith("light.") ||
                device.friendlyName.startsWith("thermostat.") ->
                type.naming(
                    key = TranslationKey(device.friendlyName),
                )

            else -> type.naming()
        }

    private suspend fun provisionedEventFor(
        device: ZigbeeDevice,
    ): EntityProvisioned? {
        val type = entityRecognizer.recognize(device)
            ?: return null

        val identifier = entityIdentifierMapper.from(device)

        if (query.findByIdentifier(identifier = identifier) != null) {
            return null
        }

        return EntityProvisioned(
            identifier = identifier,
            type = type,
            naming = entityNamingOf(device, type),
            occurredAt = clock.now(),
        )
    }

    private suspend fun evaluateDeviceState(
        device: ZigbeeDevice,
        state: ZigbeeDeviceState,
        merged: ZigbeeDeviceState,
    ): ZigbeeEntityStateHandler.Result? {
        val type = entityRecognizer.recognize(device)
            ?: return null

        val handler = stateHandlers
            .getValue(type)

        val entity = query.findByIdentifier(
            identifier = entityIdentifierMapper.from(device),
        ) ?: return null

        return handler.evaluate(
            entity = entity,
            device = device,
            changes = state,
            merged = merged,
        )
    }

    private suspend fun requestDeviceState(request: DeviceStateRequest) {
        val topic = "${configuration.baseTopic}/${request.device.friendlyName}/get"

        try {
            client.publish(
                topic = topic,
                payload = request.payload.toString().encodeToByteArray(),
            )
        } catch (exception: PublishException) {
            logger.warn(exception) {
                "Failed to request state for Zigbee device '${request.device.ieeeAddress}'."
            }
        }
    }

    private fun commandFor(device: ZigbeeDevice, action: Entity.Action): DeviceCommand? {
        val type = entityRecognizer.recognize(device)
            ?: return null

        return actionMappers.getValue(key = type)
            .map(device = device, action = action)
            ?.let {
                DeviceCommand(
                    device = device,
                    payload = it,
                )
            }
    }

    private fun deviceFor(identifier: EntityIdentifier): ZigbeeDevice? {
        val ieeeAddress = entityIdentifierMapper.ieeeAddressOf(
            identifier = identifier,
        ) ?: return null

        return deviceRegistry.findByIeeeAddress(
            ieeeAddress = ieeeAddress,
        )
    }

    private data class DeviceCommand(
        val device: ZigbeeDevice,
        val payload: JsonObject,
    )

    private data class DeviceStateRequest(
        val device: ZigbeeDevice,
        val payload: JsonObject,
    )
}

internal fun ZigbeeDeviceRegistry.findByTopic(topic: String, base: String = "zigbee2mqtt"): ZigbeeDevice? {
    val prefix = "${base}/"

    if (!topic.startsWith(prefix)) {
        return null
    }

    return findByFriendlyName(
        friendlyName = topic.removePrefix(prefix),
    )
}
