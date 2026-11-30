package network.marsys.smarthome.hub.feature.entity.application.di

import kotlinx.coroutines.CoroutineScope
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityActionTimeoutScheduler
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.internal.EntitySynchronization
import network.marsys.smarthome.hub.feature.entity.application.internal.ExecuteEntityActionImpl
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import org.koin.dsl.binds
import org.koin.dsl.module
import kotlin.time.Duration.Companion.seconds

fun entityApplicationModule(
    entityCoroutineScope: CoroutineScope,
) = module {
    single {
        EntityActionTimeoutScheduler(
            processor = get<ProcessEntityEvent>(),
            scope = entityCoroutineScope,
            clock = get(),
            timeout = 15.seconds,
        )
    }

    single {
        EntitySynchronization()
    }

    single {
        ExecuteEntityActionImpl(
            dispatcher = get(),
            processor = get(),
            store = get(),
            synchronization = get(),
            scheduler = get(),
        )
    } binds arrayOf(
        ExecuteEntityAction::class,
    )

    single {
        EntityEventProcessor(
            store = get(),
            publisher = get(),
            synchronization = get(),
        )
    } binds arrayOf(
        ProcessEntityEvent::class,
    )
}
