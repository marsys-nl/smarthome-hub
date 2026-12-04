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
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.MarkEntityActionDispatched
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
    private val timeout: Duration = 15.seconds,
) : RegisterEntityAction, MarkEntityActionDispatched, VerifyEntityActions, FinishEntityAction {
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

    override fun dispatched(accepted: EntityActionAccepted, dispatchedAt: Instant): Unit =
        synchronized(actions) {
            val entry = actions[accepted] as? Entry.Registered
                ?: return

            actions[accepted] = Entry.Dispatched(
                dispatchedAt = dispatchedAt,
                job = entry.job,
            )
        }

    override fun verify(
        identifier: EntityIdentifier,
        capabilities: List<Capability<*, *>>,
        receivedAt: Instant,
    ): List<EntityActionCompleted> =
        synchronized(actions) {
            actions.mapNotNull { (accepted, entry) ->
                if (
                    entry is Entry.Dispatched &&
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

    private inline fun Boolean.onTrue(action: () -> Unit): Boolean {
        if (this) action.invoke()
        return this
    }

    private sealed interface Entry {
        val job: Job

        data class Registered(
            override val job: Job,
        ) : Entry

        data class Dispatched(
            val dispatchedAt: Instant,
            override val job: Job,
        ) : Entry
    }
}
