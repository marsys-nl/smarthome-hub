package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action

import kotlinx.serialization.json.JsonObject
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice

internal fun interface ZigbeeEntityActionMapper {
    fun map(device: ZigbeeDevice, action: Entity.Action): JsonObject?
}
