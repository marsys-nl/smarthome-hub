package network.marsys.smarthome.hub.integration.shelly

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.integration.application.IntegrationAdapter
import network.marsys.smarthome.hub.feature.integration.application.IntegrationLifecycleController
import network.marsys.smarthome.hub.feature.integration.domain.Integration

class ShellyIntegrationAdapter(
    override val identifier: IntegrationIdentifier = IntegrationIdentifier("integration.shelly"),
    scope: CoroutineScope,
) : IntegrationAdapter {
    private val lifecycle = IntegrationLifecycleController(
        scope = scope,
    )

    override val status: StateFlow<Integration.Status> = lifecycle.status

    override suspend fun start() = lifecycle.start()
    override suspend fun stop() = lifecycle.stop()
    override suspend fun restart() = lifecycle.restart()
}
