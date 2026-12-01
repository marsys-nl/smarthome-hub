package network.marsys.smarthome.hub.feature.integration.application.ports.inbound

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted

fun interface IntegrationActionPreparer {
    fun prepare(action: Entity.Action): Result

    fun interface Execution {
        suspend fun execute(accepted: EntityActionAccepted)
    }

    sealed interface Result {
        data class Prepared(
            val execution: Execution,
        ) : Result

        data object NotResponsible : Result
        data object Unsupported : Result
    }
}
