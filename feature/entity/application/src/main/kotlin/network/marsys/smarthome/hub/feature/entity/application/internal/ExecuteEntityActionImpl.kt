package network.marsys.smarthome.hub.feature.entity.application.internal

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import kotlin.time.Clock

internal class ExecuteEntityActionImpl(
    private val dispatcher: EntityActionDispatcher,
    private val processor: ProcessEntityEvent,
    private val store: EventStore,
    private val synchronization: EntitySynchronization,
    private val registerer: RegisterEntityAction,
    private val clock: Clock,
) : ExecuteEntityAction {
    override suspend fun invoke(action: Entity.Action): ExecuteEntityAction.Result =
        synchronization.withLock(entity = action.entity) {
            val history = store.load(entity = action.entity)

            if (history.isEmpty()) {
                return@withLock EntityActionDecision.Rejected(
                    reason = EntityActionDecision.Reason.MismatchedEntity,
                )
            }

            EntityAggregate(history = history)
                .apply(action = action)
                .also { decision ->
                    if (decision is EntityActionDecision.Accepted) {
                        store.append(*decision.events.toTypedArray())
                        registerer.register(
                            decision = decision,
                            onTimeout = { event ->
                                processor.invoke(event = event)
                            },
                        )
                    }
                }
        }.let {
            dispatch(decision = it)
        }

    private suspend fun dispatch(decision: EntityActionDecision): ExecuteEntityAction.Result =
        when (decision) {
            is EntityActionDecision.Accepted -> {
                val result = dispatcher.dispatch(accepted = decision.accepted)

                when (result) {
                    is EntityActionDispatcher.Result.Unclaimed ->
                        processor.invoke(
                            event = EntityActionFailed(
                                accepted = decision.accepted,
                                occurredAt = clock.now(),
                            ),
                        ).let {
                            ExecuteEntityAction.Result.NotFound
                        }

                    is EntityActionDispatcher.Result.Claimed -> ExecuteEntityAction.Result.Accepted
                }
            }

            is EntityActionDecision.Rejected ->
                if (decision.reason is EntityActionDecision.Reason.MismatchedEntity) {
                    ExecuteEntityAction.Result.NotFound
                } else {
                    ExecuteEntityAction.Result.Rejected(reason = decision.reason)
                }
        }
}
