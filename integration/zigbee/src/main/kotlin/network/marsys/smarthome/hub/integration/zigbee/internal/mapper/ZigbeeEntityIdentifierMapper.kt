package network.marsys.smarthome.hub.integration.zigbee.internal.mapper

import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice

internal class ZigbeeEntityIdentifierMapper(
    private val prefix: String,
) {
    fun from(device: ZigbeeDevice): EntityIdentifier =
        EntityIdentifier(value = "$prefix.${device.ieeeAddress.lowercase()}")

    fun ieeeAddressOf(identifier: EntityIdentifier): String? =
        identifier.value.takeIf { it.startsWith(prefix = "$prefix.") }
            ?.removePrefix(prefix = "$prefix.")
}
