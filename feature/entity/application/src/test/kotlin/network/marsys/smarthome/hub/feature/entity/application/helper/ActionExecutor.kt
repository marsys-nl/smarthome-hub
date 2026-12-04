package network.marsys.smarthome.hub.feature.entity.application.helper

import kotlinx.coroutines.test.TestScope
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityActionCompletionHandler
import network.marsys.smarthome.hub.feature.entity.application.internal.EntitySynchronization
import network.marsys.smarthome.hub.feature.entity.application.internal.ExecuteEntityActionImpl
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import kotlin.time.Clock
import kotlin.time.Duration

internal fun TestScope.actionExecutor(
    store: EventStore,
    processor: ProcessEntityEvent,
    timeout: Duration,
    clock: Clock = Clock.System,
    dispatch: suspend (EntityActionAccepted) -> EntityActionDispatcher.Result = {
        EntityActionDispatcher.Result.Unclaimed
    },
): ExecuteEntityActionImpl {
    val dispatcher = EntityActionDispatcher { accepted ->
        dispatch.invoke(accepted)
    }

    return ExecuteEntityActionImpl(
        dispatcher = dispatcher,
        processor = processor,
        store = store,
        synchronization = EntitySynchronization(),
        registerer = EntityActionCompletionHandler(
            scope = backgroundScope,
            clock = clock,
            timeout = timeout,
        ),
        clock = clock,
    )
}
