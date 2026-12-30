package network.marsys.smarthome.hub.integration.shelly.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isEmpty
import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

val ShellyEntityRecognizerTest by testSuite(
    name = "Shelly entity recognizer tests",
) {
    val recognizer = ShellyEntityRecognizer()

    test(name = "Recognizes a Shelly Plug S with a custom MQTT ID") {
        val device = ShellyDevice(
            id = "woonkamer",
            model = "SHPLG-S",
            mac = "E098069DD816",
        )

        expectThat(recognizer.recognize(device))
            .containsExactly(
                ShellyEntityDefinition(
                    component = "relay:0",
                    type = SmartPlug,
                ),
            )
    }

    test(name = "Does not recognize an unknown model by its MQTT ID") {
        val device = ShellyDevice(
            id = "shellyplug-s-9DCC3F",
            model = "UNKNOWN",
            mac = "E098069DCC3F",
        )

        expectThat(recognizer.recognize(device))
            .isEmpty()
    }
}
