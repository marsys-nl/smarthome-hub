package network.marsys.smarthome.hub.integration.shelly.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import network.marsys.smarthome.domain.entity.SmartPlug
import network.marsys.smarthome.hub.integration.shelly.api.ShellyDevice

val ShellyEntityRecognizerTest by testSuite(
    name = "Shelly entity recognizer tests",
) {
    val recognizer = ShellyEntityRecognizer()

    val plug = ShellyDevice(
        id = "shellyplug-s-9DD816",
        model = "SHPLG-S",
        mac = "E098069DD816",
    )

    test(name = "Recognizes a smart plug") {
        expectThat(recognizer.recognize(device = plug))
            .isEqualTo(SmartPlug)
    }

    test(name = "Recognizes a smart plug with a custom identifier") {
        val renamed = plug.copy(id = "woonkamer")

        expectThat(recognizer.recognize(device = renamed))
            .isEqualTo(SmartPlug)
    }

    test(name = "Does not recognize an unknown model even with a smart plug identifier") {
        val unknown = plug.copy(model = "UNKNOWN")

        expectThat(recognizer.recognize(device = unknown))
            .isNull()
    }

    test(name = "Does not recognize a device without a model even with a smart plug identifier") {
        val device = plug.copy(model = null)

        expectThat(recognizer.recognize(device = device))
            .isNull()
    }
}
