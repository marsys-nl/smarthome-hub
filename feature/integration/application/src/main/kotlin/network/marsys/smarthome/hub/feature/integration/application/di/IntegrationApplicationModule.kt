package network.marsys.smarthome.hub.feature.integration.application.di

import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionPreparer
import network.marsys.smarthome.hub.feature.integration.application.internal.IntegrationEntityActionPreparer
import org.koin.dsl.binds
import org.koin.dsl.module

fun integrationApplicationModule() = module {
    single {
        IntegrationEntityActionPreparer(
            query = get(),
        )
    } binds arrayOf(
        EntityActionPreparer::class,
    )
}
