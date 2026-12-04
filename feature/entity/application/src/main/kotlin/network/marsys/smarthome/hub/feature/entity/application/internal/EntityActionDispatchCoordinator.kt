package network.marsys.smarthome.hub.feature.entity.application.internal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction

internal class EntityActionDispatchCoordinator(
    private val scope: CoroutineScope,
) {
    private val tails = mutableMapOf<EntityIdentifier, Job>()

    fun schedule(
        entity: EntityIdentifier,
        block: suspend () -> ExecuteEntityAction.Result,
    ): ScheduledDispatch {
        val task = synchronized(tails) {
            val previous = tails[entity]

            scope.async(start = CoroutineStart.LAZY) {
                previous?.join()
                block.invoke()
            }.also { current ->
                tails[entity] = current

                current.invokeOnCompletion {
                    synchronized(tails) {
                        if (tails[entity] === current) {
                            tails.remove(entity)
                        }
                    }
                }
            }
        }

        task.start()

        return ScheduledDispatch {
            task.await()
        }
    }

    fun interface ScheduledDispatch {
        suspend fun await(): ExecuteEntityAction.Result
    }
}
