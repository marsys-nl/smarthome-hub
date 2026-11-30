package network.marsys.smarthome.hub.feature.entity.application.internal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal class EntityActionTimeoutScheduler(
    private val processor: ProcessEntityEvent,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val timeout: Duration = 15.seconds,
) {
    init {
        require(timeout.isFinite() && timeout > Duration.ZERO) {
            "The action timeout must be positive and finite."
        }
    }

    fun schedule(accepted: EntityActionAccepted) {
        scope.launch {
            delay(timeout)

            processor.invoke(
                event = EntityActionFailed(
                    accepted = accepted,
                    occurredAt = clock.now(),
                ),
            )
        }
    }
}
