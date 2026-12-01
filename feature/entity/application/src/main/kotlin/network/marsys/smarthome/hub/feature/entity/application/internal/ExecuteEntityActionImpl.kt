package network.marsys.smarthome.hub.feature.entity.application.internal

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionPreparer
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import kotlin.time.Clock

internal class ExecuteEntityActionImpl(
    private val preparer: EntityActionPreparer,
    private val store: EventStore,
    private val synchronization: EntitySynchronization,
    private val scheduler: EntityActionTimeoutScheduler,
) : ExecuteEntityAction {
    override suspend fun invoke(action: Entity.Action): ExecuteEntityAction.Result =
        synchronization.withLock(entity = action.entity) {
            prepare(action = action)
        }.let { preparation ->
            handle(preparation = preparation)
        }

    private suspend fun prepare(action: Entity.Action): Preparation {
        val history = store.load(entity = action.entity)

        if (history.isEmpty()) {
            return Preparation.Rejected(
                result = ExecuteEntityAction.Result.NotFound,
            )
        }

        val decision = EntityAggregate(history = history)
            .apply(action = action)

        return when (decision) {
            is EntityActionDecision.Accepted ->
                prepare(accepted = decision.accepted)

            is EntityActionDecision.Rejected ->
                reject(reason = decision.reason)
        }
    }

    @Suppress("ktlint:standard:trailing-comma-on-declaration-site")
    private suspend fun prepare(accepted: EntityActionAccepted): Preparation =
        when (val result = preparer.prepare(action = accepted.action)) {
            is EntityActionPreparer.Result.Prepared -> {
                store.append(accepted)
                scheduler.schedule(accepted = accepted)

                Preparation.Prepared(
                    accepted = accepted,
                    execution = result.execution,
                )
            }

            is EntityActionPreparer.Result.Unclaimed ->
                Preparation.Rejected(
                    result = ExecuteEntityAction.Result.NotFound,
                )

            is EntityActionPreparer.Result.Ambiguous,
            is EntityActionPreparer.Result.Unsupported ->
                reject(
                    reason = EntityActionDecision.Reason.Unsupported,
                )
        }

    private fun reject(
        reason: EntityActionDecision.Reason,
    ): Preparation.Rejected =
        Preparation.Rejected(
            result = ExecuteEntityAction.Result.Rejected(
                reason = reason,
            ),
        )

    private suspend fun handle(preparation: Preparation): ExecuteEntityAction.Result =
        when (preparation) {
            is Preparation.Prepared -> {
                preparation.execution.execute(accepted = preparation.accepted)
                ExecuteEntityAction.Result.Accepted
            }

            is Preparation.Rejected ->
                preparation.result
        }

    private sealed interface Preparation {
        data class Prepared(
            val accepted: EntityActionAccepted,
            val execution: EntityActionPreparer.Execution,
        ) : Preparation

        data class Rejected(
            val result: ExecuteEntityAction.Result,
        ) : Preparation
    }
}
