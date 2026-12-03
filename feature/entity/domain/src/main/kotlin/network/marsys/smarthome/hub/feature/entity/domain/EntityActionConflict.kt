package network.marsys.smarthome.hub.feature.entity.domain

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.entity.Entity

internal fun Entity.Action.conflictsWith(other: Entity.Action): Boolean =
    this is Capability.Action.SetValue<*, *> &&
        other is Capability.Action.SetValue<*, *> &&
        this.entity == other.entity &&
        this.type == other.type &&
        this.context == other.context
