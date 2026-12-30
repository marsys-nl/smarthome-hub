package network.marsys.smarthome.hub.integration.shelly

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.integration.application.IntegrationAdapter
import network.marsys.smarthome.hub.feature.integration.application.IntegrationLifecycleController
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import network.marsys.smarthome.hub.infrastructure.mqtt.MqttClient
import network.marsys.smarthome.hub.infrastructure.mqtt.PublishException
import network.marsys.smarthome.hub.infrastructure.mqtt.SubscriptionEvent

class ShellyIntegrationAdapter(
    override val identifier: IntegrationIdentifier = IntegrationIdentifier("integration.shelly"),
    private val client: MqttClient,
    scope: CoroutineScope,
) : IntegrationAdapter {
    private val logger = KotlinLogging.logger { }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val lifecycle = IntegrationLifecycleController(
        scope = scope,
        onStart = {
            launch {
                client.subscribe("shellies/announce")
                    .collect { event ->
                        when (event) {
                            SubscriptionEvent.Ready -> requestAnnouncement()
                            is SubscriptionEvent.Received -> Unit
                        }
                    }
            }
        },
    )

    override val status: StateFlow<Integration.Status> = lifecycle.status

    override suspend fun start() = lifecycle.start()
    override suspend fun stop() = lifecycle.stop()
    override suspend fun restart() = lifecycle.restart()

    private suspend fun requestAnnouncement() {
        try {
            client.publish(
                topic = "shellies/command",
                payload = "announce".encodeToByteArray(),
            )
        } catch (exception: PublishException) {
            logger.warn(exception) {
                "Failed to request Shelly device announcements."
            }
        }
    }
}
