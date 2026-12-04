package network.marsys.smarthome.hub.feature.entity.application.di

import kotlinx.coroutines.CoroutineScope
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityActionCompletionHandler
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityActionDispatchCoordinator
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.internal.EntitySynchronization
import network.marsys.smarthome.hub.feature.entity.application.internal.ExecuteEntityActionImpl
import network.marsys.smarthome.hub.feature.entity.application.internal.FinishEntityAction
import network.marsys.smarthome.hub.feature.entity.application.internal.RegisterEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.VerifyEntityActions
import org.koin.dsl.binds
import org.koin.dsl.module
import kotlin.time.Duration.Companion.seconds

fun entityApplicationModule(
    entityCoroutineScope: CoroutineScope,
) = module {
    single {
        EntityActionDispatchCoordinator(
            scope = entityCoroutineScope,
        )
    } binds arrayOf(
        EntityActionDispatchCoordinator::class,
    )

    single {
        EntityActionCompletionHandler(
            scope = entityCoroutineScope,
            clock = get(),
            synchronization = get(),
            timeout = 15.seconds,
        )
    } binds arrayOf(
        RegisterEntityAction::class,
        DispatchEntityAction::class,
        VerifyEntityActions::class,
        FinishEntityAction::class,
    )

    single {
        EntitySynchronization()
    }

    single {
        ExecuteEntityActionImpl(
            dispatcher = get(),
            processor = get(),
            store = get(),
            synchronization = get(),
            registerer = get(),
            coordinator = get(),
            clock = get(),
        )
    } binds arrayOf(
        ExecuteEntityAction::class,
    )

    single {
        EntityEventProcessor(
            store = get(),
            publisher = get(),
            synchronization = get(),
            finisher = get(),
        )
    } binds arrayOf(
        ProcessEntityEvent::class,
    )
}
