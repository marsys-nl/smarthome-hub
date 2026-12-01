package network.marsys.smarthome.hub.integration.zigbee.internal.mapper

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.integration.zigbee.helper.device

val ZigbeeEntityIdentifierMapperTest by testSuite(
    name = "Zigbee entity identifier mapper tests",
) {
    val mapper = ZigbeeEntityIdentifierMapper(prefix = "zigbee")

    test(name = "Creating an entity identifier should use the IEEE address") {
        expectThat(
            subject = mapper.from(
                device = device(ieeeAddress = "0x943469fffeb3c843"),
            ),
        ).isEqualTo(
            expected = EntityIdentifier("zigbee.0x943469fffeb3c843"),
        )
    }

    test(name = "Creating an entity identifier should normalize the IEEE address") {
        expectThat(
            subject = mapper.from(
                device = device(ieeeAddress = "0x943469FFFEB3C843"),
            ),
        ).isEqualTo(
            expected = EntityIdentifier("zigbee.0x943469fffeb3c843"),
        )
    }

    test(name = "Creating an entity identifier should be independent of the friendly name") {
        val first = device(friendlyName = "light.kitchen")
        val second = device(friendlyName = "light.living-room")

        expectThat(mapper.from(first))
            .isEqualTo(mapper.from(second))
    }

    test(name = "Extracting an IEEE address should remove the Zigbee prefix") {
        expectThat(
            subject = mapper.ieeeAddressOf(
                identifier = EntityIdentifier("zigbee.0x943469fffeb3c843"),
            ),
        ).isEqualTo(
            expected = "0x943469fffeb3c843",
        )
    }

    test(name = "Extracting an IEEE address from an unrelated entity identifier should return null") {
        expectThat(
            subject = mapper.ieeeAddressOf(
                identifier = EntityIdentifier("system.host"),
            ),
        ).isNull()
    }

    test(name = "Creating and resolving an entity identifier should preserve the normalized IEEE address") {
        val device = device(ieeeAddress = "0x943469FFFEB3C843")

        val identifier = mapper.from(device)

        expectThat(mapper.ieeeAddressOf(identifier))
            .isEqualTo("0x943469fffeb3c843")
    }
}
