package network.marsys.smarthome.hub.integration.zigbee

data class ZigbeeIntegrationConfiguration(
    val integrationPrefix: String = "zigbee",
    val baseTopic: String = "zigbee2mqtt",
)
