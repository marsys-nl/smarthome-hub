package network.marsys.smarthome.hub.integration.zigbee.helper

import network.marsys.smarthome.hub.infrastructure.mqtt.FakeMqttClient

internal suspend fun FakeMqttClient.receive(vararg devices: String) {
    receive(
        topic = "zigbee2mqtt/bridge/devices",
        payload = devices.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ",",
        ),
    )
}
