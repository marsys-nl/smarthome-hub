package network.marsys.smarthome.hub.integration.shelly.internal

import network.marsys.smarthome.domain.entity.Entity

internal data class ShellyEntityDefinition(
    val component: String,
    val type: Entity.Type<*>,
)
