package network.marsys.smarthome.hub.feature.entity.domain.decider

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.with
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.Light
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

                else ->
                    EntityActionValidation.Rejected(
                        reason = EntityActionDecision.Reason.Unsupported,
                    )
            }
        }

        fun <T : Any, S : Capability<T, S>> validate(
            state: Entity.State,
            action: Capability.Action.SetValue<T, S>,
        ): EntityActionValidation {
            if (state is Entity.State.Unknown) {
                return EntityActionValidation.Accepted
            }

            val current = state.get(action.type with action.context)
                ?: return EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.Unsupported,
                )

            return if (current.matches(other = action.value)) {
                EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.DuplicateState,
                )
            } else {
                EntityActionValidation.Accepted
            }
        }
    }
}
