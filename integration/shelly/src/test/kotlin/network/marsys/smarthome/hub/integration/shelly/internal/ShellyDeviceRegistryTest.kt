package network.marsys.smarthome.hub.integration.shelly.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice
import network.marsys.smarthome.hub.integration.shelly.findByTopic

val ShellyDeviceRegistryTest by testSuite(
    name = "Shelly device registry tests",
) {
    val first = ShellyDevice(
        id = "shellyplug-s-9DD816",
        model = "SHPLG-S",
        mac = "E098069DD816",
        ip = "192.168.1.67",
    )

    val second = ShellyDevice(
        id = "shellyplug-s-9DCC3F",
        model = "SHPLG-S",
        mac = "E098069DCC3F",
        ip = "192.168.1.104",
    )

    fun registryOf(vararg devices: ShellyDevice) =
        ShellyDeviceRegistry().apply {
            devices.forEach { handle(device = it) }
        }

    testSuite(name = "Finding a device") {
        test(name = "Finding a device by MAC address should return the matching device") {
            val registry = registryOf(first, second)

            expectThat(registry.findByMac(mac = second.mac))
                .isEqualTo(second)
        }

        test(name = "Finding a device by MAC address should ignore casing") {
            val registry = registryOf(first, second)

            expectThat(registry.findByMac(mac = first.mac.lowercase()))
                .isEqualTo(first)
        }

        test(name = "Finding a device by MQTT ID should return the matching device") {
            val registry = registryOf(first, second)

            expectThat(registry.findById(id = second.id))
                .isEqualTo(second)
        }

        test(name = "Finding a device by an unknown MAC address should return null") {
            val registry = registryOf(first)

            expectThat(registry.findByMac(mac = second.mac))
                .isNull()
        }

        test(name = "Finding a device by an unknown MQTT ID should return null") {
            val registry = registryOf(first)

            expectThat(registry.findById(id = second.id))
                .isNull()
        }
    }

    testSuite(name = "Handling an announcement") {
        test(name = "Repeating an announcement should not make the MQTT ID ambiguous") {
            val registry = registryOf(first, first.copy())

            expectThat(registry.findById(id = first.id))
                .isEqualTo(first)
        }

        test(name = "Announcing a known MAC address in another casing should replace the previous record") {
            val updated = first.copy(mac = first.mac.lowercase(), id = "keuken")
            val registry = registryOf(first, updated)

            expectThat(registry.findByMac(mac = first.mac))
                .isEqualTo(updated)
        }

        test(name = "Announcing a known MAC address in another casing should release the previous MQTT ID") {
            val updated = first.copy(mac = first.mac.lowercase(), id = "keuken")
            val registry = registryOf(first, updated)

            expectThat(registry.findById(id = first.id))
                .isNull()
        }

        test(name = "Announcing a new IP address should update the device found by MAC address") {
            val updated = first.copy(ip = "192.168.1.80")
            val registry = registryOf(first, updated)

            expectThat(registry.findByMac(mac = first.mac))
                .isEqualTo(updated)
        }

        test(name = "Announcing a new IP address should update the device found by MQTT ID") {
            val updated = first.copy(ip = "192.168.1.80")
            val registry = registryOf(first, updated)

            expectThat(registry.findById(id = first.id))
                .isEqualTo(updated)
        }
    }

    testSuite(name = "Changing the MQTT ID") {
        val renamed = first.copy(id = "woonkamer")

        test(name = "Changing the MQTT ID should keep resolving the original entity identifier") {
            val mapper = ShellyEntityIdentifierMapper(prefix = "shelly")
            val registry = registryOf(first, second, renamed)

            val mac = checkNotNull(mapper.macOf(identifier = mapper.from(device = first)))

            expectThat(registry.findByMac(mac = mac))
                .isEqualTo(renamed)
        }

        test(name = "Changing the MQTT ID should stop routing the old topic") {
            val registry = registryOf(first, second, renamed)

            expectThat(registry.findByTopic(topic = "shellies/${first.id}/relay/0"))
                .isNull()
        }

        test(name = "Changing the MQTT ID should route the new topic") {
            val registry = registryOf(first, second, renamed)

            expectThat(registry.findByTopic(topic = "shellies/woonkamer/relay/0"))
                .isEqualTo(renamed)
        }

        test(name = "Changing the MQTT ID should not affect other devices") {
            val registry = registryOf(first, second, renamed)

            expectThat(registry.findByTopic(topic = "shellies/${second.id}/info"))
                .isEqualTo(second)
        }
    }

    testSuite(name = "Handling an ambiguous MQTT ID") {
        val conflict = second.copy(id = first.id)

        test(name = "Finding a device by an ambiguous MQTT ID should return null") {
            val registry = registryOf(first, conflict)

            expectThat(registry.findById(id = first.id))
                .isNull()
        }

        test(name = "Finding a device by a topic with an ambiguous MQTT ID should return null") {
            val registry = registryOf(first, conflict)

            expectThat(registry.findByTopic(topic = "shellies/${first.id}/relay/0"))
                .isNull()
        }

        test(name = "Finding the original device by MAC address should still succeed") {
            val registry = registryOf(first, conflict)

            expectThat(registry.findByMac(mac = first.mac))
                .isEqualTo(first)
        }

        test(name = "Finding the conflicting device by MAC address should still succeed") {
            val registry = registryOf(first, conflict)

            expectThat(registry.findByMac(mac = second.mac))
                .isEqualTo(conflict)
        }

        test(name = "Resolving the conflict should route the original MQTT ID again") {
            val registry = registryOf(first, conflict, second)

            expectThat(registry.findById(id = first.id))
                .isEqualTo(first)
        }

        test(name = "Resolving the conflict should route the new MQTT ID") {
            val registry = registryOf(first, conflict, second)

            expectThat(registry.findById(id = second.id))
                .isEqualTo(second)
        }
    }

    testSuite(name = "Finding a device by topic") {
        val nested = "home/shelly/${first.id}/relay/0/power"

        test(name = "Finding a device by a nested topic under a custom base should return the device") {
            val registry = registryOf(first)

            expectThat(registry.findByTopic(topic = nested, base = "home/shelly"))
                .isEqualTo(first)
        }

        test(name = "Finding a device by a topic under a custom base should not match the default base") {
            val registry = registryOf(first)

            expectThat(registry.findByTopic(topic = nested))
                .isNull()
        }

        mapOf(
            "the announce topic" to "shellies/announce",
            "a topic without a device ID" to "shellies//relay/0",
            "a topic without a subtopic" to "shellies/${first.id}",
            "a topic of an unknown device" to "shellies/${second.id}/info",
        ).forEach { (description, topic) ->
            test(name = "Finding a device by $description should return null") {
                val registry = registryOf(first)

                expectThat(registry.findByTopic(topic = topic))
                    .isNull()
            }
        }
    }

    testSuite(name = "Clearing the registry") {
        test(name = "Clearing the registry should remove devices by MAC address") {
            val registry = registryOf(first, second).apply { clear() }

            expectThat(registry.findByMac(mac = first.mac))
                .isNull()
        }

        test(name = "Clearing the registry should remove devices by MQTT ID") {
            val registry = registryOf(first, second).apply { clear() }

            expectThat(registry.findById(id = first.id))
                .isNull()
        }

        test(name = "Clearing the registry should remove MQTT routes") {
            val registry = registryOf(first, second).apply { clear() }

            expectThat(registry.findByTopic(topic = "shellies/${second.id}/info"))
                .isNull()
        }
    }
}
