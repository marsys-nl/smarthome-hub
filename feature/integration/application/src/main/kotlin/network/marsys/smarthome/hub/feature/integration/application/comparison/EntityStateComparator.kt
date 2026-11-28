package network.marsys.smarthome.hub.feature.integration.application.comparison

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.Entity

fun interface EntityStateComparator<S : Entity.State.Known> {
    fun compare(current: S, received: S): Result

    fun <C : Capability<*, *>> retainSupported(
        current: Capability.Optional<C>,
        received: Capability.Optional<C>,
    ): Capability.Optional<C> =
        when (received) {
            is Capability.Available -> received
            is Capability.Unsupported -> current
        }

    sealed interface Result {
        data object Unchanged : Result

        data class DiscoveryRequired(
            val state: Entity.State.Known,
        ) : Result

        data class CapabilitiesChanged(
            val capabilities: List<Capability<*, *>>,
        ) : Result
    }
}

inline fun <reified S : Entity.State.Known> EntityStateComparator<S>.compareState(
    current: Entity.State,
    received: S,
): EntityStateComparator.Result? =
    when (current) {
        is Entity.State.Unknown ->
            EntityStateComparator.Result.DiscoveryRequired(
                state = received,
            )

        is S ->
            compare(
                current = current,
                received = received,
            )

        else -> null
    }
