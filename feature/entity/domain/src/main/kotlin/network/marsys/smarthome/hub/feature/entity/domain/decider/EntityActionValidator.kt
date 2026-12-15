package network.marsys.smarthome.hub.feature.entity.domain.decider

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.current
import network.marsys.smarthome.domain.capability.with
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionValidation

internal sealed interface EntityActionValidator<E : Entity> {
    fun validate(entity: E, action: Entity.Action): EntityActionValidation

    companion object {
        fun validate(entity: Entity, action: Entity.Action): EntityActionValidation {
            if (entity.identifier != action.entity) {
                return EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.MismatchedEntity,
                )
            }

            return when (entity) {
                is Light ->
                    LightEntityActionValidator.validate(entity, action)

                is Thermostat ->
                    ThermostatEntityActionValidator.validate(entity, action)

                else ->
                    EntityActionValidation.Rejected(
                        reason = EntityActionDecision.Reason.Unsupported,
                    )
            }
        }

        fun <T : Any, S : Capability<T, S>> validate(
            state: Entity.State,
            action: Capability.Action.SetValue<T, S>,
            supports: (S, T) -> Boolean = { _, _ -> true },
        ): EntityActionValidation {
            if (state is Entity.State.Unknown) {
                return EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.UnknownState,
                )
            }

            val capability = state.get(action.type with action.context)
                ?: return EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.Unsupported,
                )

            if (capability.control == Capability.Control.ReadOnly) {
                return EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.ReadOnly,
                )
            }

            if (!supports.invoke(capability.value, action.value)) {
                return EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.Unsupported,
                )
            }

            return if (capability.value.matches(other = action.value)) {
                EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.DuplicateState,
                )
            } else {
                EntityActionValidation.Accepted
            }
        }
    }
}
