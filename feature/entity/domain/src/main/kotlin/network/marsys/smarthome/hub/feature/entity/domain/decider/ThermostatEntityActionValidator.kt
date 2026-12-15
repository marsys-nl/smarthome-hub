package network.marsys.smarthome.hub.feature.entity.domain.decider

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionValidation

internal object ThermostatEntityActionValidator : EntityActionValidator<Thermostat> {
    override fun validate(
        entity: Thermostat,
        action: Entity.Action,
    ): EntityActionValidation =
        when (action) {
            is OnOff.Toggle -> EntityActionValidator.validate(
                state = entity.state,
                action = action,
            )

            is ScheduledMode.Toggle -> EntityActionValidator.validate(
                state = entity.state,
                action = action,
            )

            is ChildLock.Toggle -> EntityActionValidator.validate(
                state = entity.state,
                action = action,
            )

            is WindowDetection.Toggle -> EntityActionValidator.validate(
                state = entity.state,
                action = action,
            )

            is TargetTemperature.SetTargetTemperature ->
                EntityActionValidator.validate(
                    state = entity.state,
                    action = action,
                    supports = { capability, value ->
                        value in capability.configuration.range
                    },
                )

            else -> EntityActionValidation.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            )
        }
}
