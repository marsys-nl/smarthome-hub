package network.marsys.smarthome.hub.integration.shelly.internal

import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

internal class ShellyEntityRecognizer {
    fun recognize(device: ShellyDevice): Entity.Type<*>? =
        when (device.model) {
            "SHPLG-S" -> SmartPlug
            else -> null
        }
}
