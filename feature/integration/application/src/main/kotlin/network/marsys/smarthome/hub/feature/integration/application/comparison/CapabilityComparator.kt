package network.marsys.smarthome.hub.feature.integration.application.comparison

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.Entity

object CapabilityComparator {
    fun <C : Capability<*, *>> compare(
        capability: Capability.Required<C>,
        received: Capability.Required<C>,
    ): Result = compareValues(
        capability = capability.value,
        received = received.value,
    )

    fun <C : Capability<*, *>> compare(
        capability: Capability.Optional<C>,
        received: Capability.Optional<C>,
    ): Result = compareValues(
        capability = capability.value(),
        received = received.value(),
    )

    private fun <C : Capability<*, *>> compareValues(
        capability: C?,
        received: C?,
    ): Result = when {
        received == null ->
            Result.Unchanged

        capability == null ->
            Result.Discovered

        capability.current != received.current ->
            Result.Changed(
                capability = received,
            )

        else ->
            Result.Unchanged
    }

    private fun <C : Capability<*, *>> Capability.Optional<C>.value(): C? =
        when (this) {
            is Capability.Available -> value
            is Capability.Unsupported -> null
        }

    sealed interface Result {
        data object Unchanged : Result
        data object Discovered : Result

        data class Changed(
            val capability: Capability<*, *>,
        ) : Result

        companion object {
            fun combine(
                vararg comparisons: Result,
                discoveryState: () -> Entity.State.Known,
            ): EntityStateComparator.Result {
                if (comparisons.any { it is Discovered }) {
                    return EntityStateComparator.Result.DiscoveryRequired(
                        state = discoveryState.invoke(),
                    )
                }

                val capabilities = comparisons
                    .filterIsInstance<Changed>()
                    .map { it.capability }

                return if (capabilities.isEmpty()) {
                    EntityStateComparator.Result.Unchanged
                } else {
                    EntityStateComparator.Result.CapabilitiesChanged(
                        capabilities = capabilities,
                    )
                }
            }
        }
    }
}
