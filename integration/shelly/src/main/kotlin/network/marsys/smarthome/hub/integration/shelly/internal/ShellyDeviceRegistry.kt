package network.marsys.smarthome.hub.integration.shelly.internal

import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

internal class ShellyDeviceRegistry {
    private val devices = mutableMapOf<String, ShellyDevice>()

    @Synchronized
    fun handle(device: ShellyDevice) {
        devices[device.mac.lowercase()] = device
    }

    @Synchronized
    fun findByMac(mac: String): ShellyDevice? =
        devices[mac.lowercase()]

    @Synchronized
    fun findById(id: String): ShellyDevice? =
        devices.values.singleOrNull { it.id == id }

    @Synchronized
    fun clear() {
        devices.clear()
    }
}
