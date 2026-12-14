package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

internal val ZigbeeCapabilityAccess.control: Control
    get() = when {
        set -> Control.Controllable
        else -> Control.ReadOnly
    }
