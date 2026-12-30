package network.marsys.smarthome.hub.integration.shelly.internal

import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

internal class ShellyEntityRecognizer {
    fun recognize(device: ShellyDevice): List<ShellyEntityDefinition> =
        when (device.model) {
            SHELLY_PLUG_MODEL -> listOf(
                ShellyEntityDefinition(
                    component = "relay:0",
                    type = SmartPlug,
                ),
            )

            else -> emptyList()
        }

    companion object {
        private const val SHELLY_PLUG_MODEL = "SHPLG-S"
    }
}
