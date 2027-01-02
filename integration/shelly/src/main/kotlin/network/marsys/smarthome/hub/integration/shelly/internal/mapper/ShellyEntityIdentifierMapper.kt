package network.marsys.smarthome.hub.integration.shelly.internal

import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

internal class ShellyEntityIdentifierMapper(
    private val prefix: String,
) {
    private val pattern = Regex("${Regex.escape(prefix)}\\.([0-9a-f]{12})")

    fun from(device: ShellyDevice): EntityIdentifier =
        EntityIdentifier("$prefix.${device.mac.lowercase()}")

    fun macOf(identifier: EntityIdentifier): String? =
        pattern.matchEntire(identifier.value)
            ?.let { match -> match.groupValues[1] }
}
