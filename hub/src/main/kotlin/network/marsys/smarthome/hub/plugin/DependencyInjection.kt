@file:ExcludeFromCoverage(reason = "Dependency injection module")

package network.marsys.smarthome.hub.plugin

import io.ktor.server.application.Application
import io.ktor.server.application.install
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonBuilder
import kotlinx.serialization.modules.SerializersModule
import network.marsys.smarthome.api.apiModuleSerializersModule
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.common.annotations.ExcludeFromCoverage
import network.marsys.smarthome.hub.entity.EntityEventPublisherAdapter
import network.marsys.smarthome.hub.entity.EntityQueryAdapter
import network.marsys.smarthome.hub.feature.entity.infrastructure.di.entityFeatureModule
import network.marsys.smarthome.hub.feature.integration.application.IntegrationAdapter
import network.marsys.smarthome.hub.feature.integration.application.IntegrationLifecycleManager
import network.marsys.smarthome.hub.feature.integration.application.di.integrationApplicationModule
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationQueries
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.ManageIntegrationLifecycle
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityQuery
import network.marsys.smarthome.hub.feature.integration.infrastructure.SystemInfoIntegrationAdapter
import network.marsys.smarthome.hub.feature.platform.infrastructure.di.platformFeatureModule
import network.marsys.smarthome.hub.infrastructure.mqtt.MqttClient
import network.marsys.smarthome.hub.infrastructure.mqtt.MqttClientConfiguration
import network.marsys.smarthome.hub.integration.zigbee.di.zigbeeIntegrationModule
import org.koin.core.qualifier.named
import org.koin.dsl.binds
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.time.Clock

fun Application.initializeDependencyInjection() {
    install(Koin) {
        modules(
            applicationModule,

            entityFeatureModule(
                entityCoroutineScope = this@initializeDependencyInjection,
            ),

            integrationFeatureModule(
                integrationCoroutineScope = this@initializeDependencyInjection,
            ),

            platformFeatureModule(),
        )
    }
}

internal val applicationModule = module {
    single {
        EntityQueryAdapter(
            finder = get(),
        )
    } binds arrayOf(
        EntityQuery::class,
    )

    single {
        EntityEventPublisherAdapter(
            processor = get(),
        )
    } binds arrayOf(
        EntityEventPublisher::class,
    )

    factory<Json> { (builder: JsonBuilder.() -> Unit) ->
        Json {
            builder.invoke(this)

            serializersModule = SerializersModule {
                include(apiModuleSerializersModule)
            }
        }
    }
}

private fun Application.integrationFeatureModule(
    integrationCoroutineScope: CoroutineScope,
) = module {
    single<Clock> {
        Clock.System
    }

    single<MqttClient> {
        val broker = environment.config.property("smarthome.mqtt.broker.host").getString()
        val username = environment.config.propertyOrNull("smarthome.mqtt.broker.username")?.getString()
        val password = environment.config.propertyOrNull("smarthome.mqtt.broker.password")?.getString()

        MqttClient(
            configuration = MqttClientConfiguration(
                broker = broker,
                client = "smarthome-hub",
                username = username,
                password = password,
            ),
        )
    }

    val coroutineQualifier = named("integrationCoroutineScope")

    single(qualifier = coroutineQualifier) {
        integrationCoroutineScope
    }

    includes(
        module = arrayOf(
            integrationApplicationModule(),
            zigbeeIntegrationModule(),
        ),
    )

    single<IntegrationAdapter>(qualifier = named("integration.system")) {
        SystemInfoIntegrationAdapter(
            identifier = IntegrationIdentifier("integration.system"),
            publisher = get(),
            scope = get(coroutineQualifier),
        )
    }

    single {
        IntegrationLifecycleManager(
            integrations = getAll<IntegrationAdapter>(),
        )
    } binds arrayOf(
        IntegrationLifecycleManager::class,
        IntegrationQueries::class,
        ManageIntegrationLifecycle::class,
    )
}
