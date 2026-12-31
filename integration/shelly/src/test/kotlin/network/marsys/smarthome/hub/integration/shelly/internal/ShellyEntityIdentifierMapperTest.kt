package network.marsys.smarthome.hub.integration.shelly.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNotEqualTo
import dev.nmarsman.expect.assertions.isNull
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

val ShellyEntityIdentifierMapperTest by testSuite(
    name = "Shelly entity identifier mapper tests",
) {
    val mapper = ShellyEntityIdentifierMapper(prefix = "shelly")
    val dotted = ShellyEntityIdentifierMapper(prefix = "hub.shelly")

    val device = ShellyDevice(
        id = "shellyplug-s-9DD816",
        model = "SHPLG-S",
        mac = "E098069DD816",
    )

    testSuite(name = "Creating an entity identifier") {
        test(name = "Creating an entity identifier should combine the prefix with the lowercase MAC address") {
            expectThat(mapper.from(device = device))
                .isEqualTo(EntityIdentifier("shelly.e098069dd816"))
        }

        test(name = "Creating an entity identifier should be independent of the MAC address casing") {
            val lowercase = device.copy(mac = "e098069dd816")

            expectThat(mapper.from(device = lowercase))
                .isEqualTo(mapper.from(device = device))
        }

        test(name = "Creating an entity identifier should be independent of the MQTT ID") {
            val renamed = device.copy(id = "woonkamer")

            expectThat(mapper.from(device = renamed))
                .isEqualTo(mapper.from(device = device))
        }

        test(name = "Creating an entity identifier should distinguish devices that share an MQTT ID") {
            val other = device.copy(mac = "E098069DCC3F")

            expectThat(mapper.from(device = other))
                .isNotEqualTo(mapper.from(device = device))
        }

        test(name = "Creating an entity identifier should use a dotted prefix as is") {
            expectThat(dotted.from(device = device))
                .isEqualTo(EntityIdentifier("hub.shelly.e098069dd816"))
        }
    }

    testSuite(name = "Extracting a MAC address") {
        test(name = "Extracting a MAC address should remove the prefix") {
            expectThat(mapper.macOf(identifier = EntityIdentifier("shelly.e098069dd816")))
                .isEqualTo("e098069dd816")
        }

        test(name = "Extracting a MAC address should remove a dotted prefix") {
            expectThat(dotted.macOf(identifier = EntityIdentifier("hub.shelly.e098069dd816")))
                .isEqualTo("e098069dd816")
        }

        test(name = "Extracting a MAC address should not treat a dot in the prefix as a wildcard") {
            expectThat(dotted.macOf(identifier = EntityIdentifier("hubxshelly.e098069dd816")))
                .isNull()
        }

        test(name = "Creating and extracting should preserve the normalized MAC address") {
            val identifier = mapper.from(device = device)

            expectThat(mapper.macOf(identifier = identifier))
                .isEqualTo("e098069dd816")
        }

        mapOf(
            "from another integration" to "zigbee.e098069dd816",
            "with a MAC address that is too short" to "shelly.e098069dd81",
            "with a MAC address that is too long" to "shelly.e098069dd8160",
            "with a non-hexadecimal MAC address" to "shelly.e098069dd81g",
            "with a trailing segment" to "shelly.e098069dd816.extra",
        ).forEach { (description, value) ->
            test(name = "Extracting a MAC address from an identifier $description should return null") {
                expectThat(mapper.macOf(identifier = EntityIdentifier(value)))
                    .isNull()
            }
        }
    }
}
