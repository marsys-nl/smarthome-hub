package network.marsys.smarthome.hub.feature.entity.application.ports.inbound

import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import kotlin.time.Instant

fun interface DispatchEntityAction {
    suspend fun dispatch(
        accepted: EntityActionAccepted,
        block: suspend () -> Unit,
    ): Result

    sealed interface Result {
        data object Dispatched : Result
        data object Skipped : Result
    }
}
