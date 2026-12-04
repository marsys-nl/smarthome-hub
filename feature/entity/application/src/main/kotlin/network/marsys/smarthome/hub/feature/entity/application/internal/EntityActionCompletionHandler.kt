package network.marsys.smarthome.hub.feature.entity.application.internal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.satisfiedBy
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.VerifyEntityActions
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFinished
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal class EntityActionCompletionHandler(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val synchronization: EntitySynchronization,
    private val timeout: Duration = 15.seconds,
) : RegisterEntityAction, DispatchEntityAction, VerifyEntityActions, FinishEntityAction {
    private val actions = mutableMapOf<EntityActionAccepted, Entry>()

    init {
        require(timeout.isFinite() && timeout > Duration.ZERO) {
            "The action timeout must be positive and finite."
        }
    }

    override fun register(
        decision: EntityActionDecision.Accepted,
        onTimeout: suspend (EntityActionFailed) -> Unit,
    ) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            delay(timeout)

            val occurredAt = clock.now()

            val expired = synchronized(actions) {
                (actions[decision.accepted]?.job === coroutineContext.job)
                    .onTrue {
                        actions.remove(decision.accepted)
                    }
            }

            if (expired) {
                onTimeout.invoke(
                    EntityActionFailed(
                        accepted = decision.accepted,
                        occurredAt = occurredAt,
                    ),
                )
            }
        }

        synchronized(actions) {
            decision.superseded
                .mapNotNull {
                    actions.remove(it.accepted)
                }
                .also {
                    actions[decision.accepted] = Entry.Registered(job = job)
                }
        }.forEach {
            it.job.cancel()
        }

        job.start()
    }

    override suspend fun dispatch(
        accepted: EntityActionAccepted,
        block: suspend () -> Unit,
    ): DispatchEntityAction.Result {
        val entry = claim(accepted = accepted)
            ?: return DispatchEntityAction.Result.Skipped

        block.invoke()

        dispatched(
            accepted = accepted,
            entry = entry,
        )

        return DispatchEntityAction.Result.Dispatched
    }

    override fun verify(
        identifier: EntityIdentifier,
        capabilities: List<Capability<*, *>>,
        receivedAt: Instant,
    ): List<EntityActionCompleted> =
        synchronized(actions) {
            actions.mapNotNull { (accepted, entry) ->
                if (
                    entry is Entry.Started &&
                    accepted.identifier == identifier &&
                    receivedAt >= entry.dispatchedAt &&
                    capabilities.any {
                        accepted.action.satisfiedBy(observed = it)
                    }
                ) {
                    EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = receivedAt,
                    )
                } else {
                    null
                }
            }
        }

    override fun finish(event: EntityActionFinished) {
        val job = synchronized(actions) {
            actions.remove(event.accepted)?.job
        }

        job?.cancel()
    }

    private suspend fun claim(accepted: EntityActionAccepted): Entry.Dispatching? =
        synchronization.withLock(entity = accepted.identifier) {
            synchronized(actions) {
                val entry = actions[accepted] as? Entry.Registered
                    ?: return@synchronized null

                Entry.Dispatching(
                    job = entry.job,
                    dispatchedAt = clock.now(),
                ).also {
                    actions[accepted] = it
                }
            }
        }

    private fun dispatched(accepted: EntityActionAccepted, entry: Entry.Dispatching): Unit =
        synchronized(actions) {
            if (actions[accepted] === entry) {
                actions[accepted] = Entry.Dispatched(
                    job = entry.job,
                    dispatchedAt = entry.dispatchedAt,
                )
            }
        }

    private inline fun Boolean.onTrue(action: () -> Unit): Boolean {
        if (this) action.invoke()
        return this
    }

    private sealed interface Entry {
        val job: Job

        data class Registered(
            override val job: Job,
        ) : Entry

        sealed interface Started : Entry {
            val dispatchedAt: Instant
        }

        data class Dispatching(
            override val dispatchedAt: Instant,
            override val job: Job,
        ) : Started

        data class Dispatched(
            override val dispatchedAt: Instant,
            override val job: Job,
        ) : Started
    }
}
