package network.marsys.smarthome.hub.feature.entity.application.helper

import kotlinx.coroutines.test.TestScope
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityActionTimeoutScheduler
import network.marsys.smarthome.hub.feature.entity.application.internal.EntitySynchronization
import network.marsys.smarthome.hub.feature.entity.application.internal.ExecuteEntityActionImpl
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionPreparer
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import kotlin.time.Clock
import kotlin.time.Duration

internal fun TestScope.actionExecutor(
    store: EventStore,
    processor: ProcessEntityEvent,
    timeout: Duration,
    prepare: (Entity.Action) -> EntityActionPreparer.Result = {
        EntityActionPreparer.Result.Unclaimed
    },
): ExecuteEntityActionImpl =
    ExecuteEntityActionImpl(
        preparer = { action ->
            prepare.invoke(action)
        },
        store = store,
        synchronization = EntitySynchronization(),
        scheduler = EntityActionTimeoutScheduler(
            processor = processor,
            scope = backgroundScope,
            clock = Clock.System,
            timeout = timeout,
        ),
    )
