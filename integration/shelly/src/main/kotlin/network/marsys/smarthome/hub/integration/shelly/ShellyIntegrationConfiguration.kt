package network.marsys.smarthome.hub.integration.shelly

data class ShellyIntegrationConfiguration(
    val integrationPrefix: String = "shelly",
    val baseTopic: String = "shellies",
)
