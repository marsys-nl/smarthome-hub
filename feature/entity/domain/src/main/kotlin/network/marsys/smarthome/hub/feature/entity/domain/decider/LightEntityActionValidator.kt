package network.marsys.smarthome.hub.feature.entity.domain.decider

import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionValidation

internal object LightEntityActionValidator : EntityActionValidator<Light> {
    override fun validate(
        entity: Light,
        action: Entity.Action,
    ): EntityActionValidation =
        when (action) {
            is Capability.Action if action.context != Capability.Context.Empty ->
                EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.Unsupported,
                )

            is OnOff.Toggle -> EntityActionValidator.validate(
                state = entity.state,
                action = action,
            )

            is Brightness.SetBrightness -> EntityActionValidator.validate(
                state = entity.state,
                action = action,
            )

            else -> EntityActionValidation.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            )
        }
}
