package network.marsys.smarthome.hub.feature.entity.application.internal

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import kotlin.time.Clock

internal class ExecuteEntityActionImpl(
    private val dispatcher: EntityActionDispatcher,
    private val processor: ProcessEntityEvent,
    private val store: EventStore,
    private val synchronization: EntitySynchronization,
    private val registerer: RegisterEntityAction,
    private val coordinator: EntityActionDispatchCoordinator,
    private val clock: Clock,
) : ExecuteEntityAction {
    override suspend fun invoke(action: Entity.Action): ExecuteEntityAction.Result {
        val execution = synchronization.withLock(entity = action.entity) {
            val history = store.load(entity = action.entity)

            if (history.isEmpty()) {
                return@withLock Execution.Immediate(
                    result = ExecuteEntityAction.Result.NotFound,
                )
            }

            when (
                val decision = EntityAggregate(history = history)
                    .apply(action = action)
            ) {
                is EntityActionDecision.Accepted ->
                    schedule(decision = decision)

                is EntityActionDecision.Rejected ->
                    Execution.Immediate(
                        result = when (decision.reason) {
                            is EntityActionDecision.Reason.MismatchedEntity ->
                                ExecuteEntityAction.Result.NotFound

                            else ->
                                ExecuteEntityAction.Result.Rejected(
                                    reason = decision.reason,
                                )
                        },
                    )
            }
        }

        return when (execution) {
            is Execution.Immediate -> execution.result
            is Execution.Scheduled -> execution.dispatch.await()
        }
    }

    private suspend fun schedule(decision: EntityActionDecision.Accepted): Execution.Scheduled {
        store.append(*decision.events.toTypedArray())

        registerer.register(
            decision = decision,
            onTimeout = { event ->
                processor.invoke(event = event)
            },
        )

        return Execution.Scheduled(
            dispatch = coordinator.schedule(
                entity = decision.accepted.identifier,
            ) {
                dispatch(accepted = decision.accepted)
            },
        )
    }

    private suspend fun dispatch(accepted: EntityActionAccepted): ExecuteEntityAction.Result =
        when (dispatcher.dispatch(accepted = accepted)) {
            is EntityActionDispatcher.Result.Claimed ->
                ExecuteEntityAction.Result.Accepted

            is EntityActionDispatcher.Result.Unclaimed -> {
                val result = processor.invoke(
                    event = EntityActionFailed(
                        accepted = accepted,
                        occurredAt = clock.now(),
                    ),
                )

                when (result) {
                    is ProcessEntityEvent.Result.Ignored ->
                        ExecuteEntityAction.Result.Accepted

                    else ->
                        ExecuteEntityAction.Result.NotFound
                }
            }
        }

    private sealed interface Execution {
        data class Immediate(val result: ExecuteEntityAction.Result) : Execution
        data class Scheduled(val dispatch: EntityActionDispatchCoordinator.ScheduledDispatch) : Execution
    }
}
