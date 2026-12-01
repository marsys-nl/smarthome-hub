package network.marsys.smarthome.hub.feature.entity.application.ports.outbound

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted

fun interface EntityActionPreparer {
    fun prepare(action: Entity.Action): Result

    fun interface Execution {
        suspend fun execute(accepted: EntityActionAccepted)
    }

    sealed interface Result {
        data class Prepared(val execution: Execution) : Result

        data object Ambiguous : Result
        data object Unclaimed : Result
        data object Unsupported : Result
    }
}
