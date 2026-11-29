package network.marsys.smarthome.hub.integration.zigbee.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal sealed interface AddressableZigbeeDeviceCapability : ZigbeeDeviceCapability {
    @SerialName("access")
    override val access: ZigbeeCapabilityAccess

    @SerialName("name")
    val name: String

    @SerialName("property")
    override val property: String
}
