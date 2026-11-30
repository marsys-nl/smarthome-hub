package network.marsys.smarthome.hub.feature.entity.domain.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Camera
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityBecameUnavailable
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.internal.EntityActionSatisfaction.satisfiedBy

val EntityActionSatisfactionTest by testSuite(
    name = "Entity action satisfaction tests",
) {
    val fixture = EntityActionSatisfactionFixture

    test(name = "An on action should be satisfied by an on capability update") {
        expectThat(
            subject = fixture.on.satisfiedBy(
                event = fixture.updated(on = true),
            ),
        ).isEqualTo(true)
    }

    test(name = "An on action should not be satisfied by an off capability update") {
        expectThat(
            subject = fixture.on.satisfiedBy(
                event = fixture.updated(on = false),
            ),
        ).isEqualTo(false)
    }

    test(name = "An off action should be satisfied by an off capability update") {
        expectThat(
            subject = fixture.off.satisfiedBy(
                event = fixture.updated(on = false),
            ),
        ).isEqualTo(true)
    }

    test(name = "An off action should not be satisfied by an on capability update") {
        expectThat(
            subject = fixture.off.satisfiedBy(
                event = fixture.updated(on = true),
            ),
        ).isEqualTo(false)
    }

    test(name = "An on action should be satisfied by a discovered on state") {
        expectThat(
            subject = fixture.on.satisfiedBy(
                event = fixture.discovered(on = true),
            ),
        ).isEqualTo(true)
    }

    test(name = "An on action should not be satisfied by a discovered off state") {
        expectThat(
            subject = fixture.on.satisfiedBy(
                event = fixture.discovered(on = false),
            ),
        ).isEqualTo(false)
    }

    test(name = "An off action should be satisfied by a discovered off state") {
        expectThat(
            subject = fixture.off.satisfiedBy(
                event = fixture.discovered(on = false),
            ),
        ).isEqualTo(true)
    }

    test(name = "An off action should not be satisfied by a discovered on state") {
        expectThat(
            subject = fixture.off.satisfiedBy(
                event = fixture.discovered(on = true),
            ),
        ).isEqualTo(false)
    }

    test(name = "An on action should not be satisfied by an unrelated capability update") {
        val event = CapabilityUpdated(
            identifier = fixture.identifier,
            capability = Brightness(current = 75.0.percent),
            occurredAt = fixture.observedAt,
        )

        expectThat(subject = fixture.on.satisfiedBy(event = event))
            .isEqualTo(false)
    }

    test(name = "An unsupported action should not be satisfied by a capability update") {
        expectThat(
            subject = fixture.brightness.satisfiedBy(
                event = fixture.updated(on = true),
            ),
        ).isEqualTo(false)
    }

    test(name = "An unsupported action should not be satisfied by a discovered state") {
        expectThat(
            subject = fixture.brightness.satisfiedBy(
                event = fixture.discovered(on = true),
            ),
        ).isEqualTo(false)
    }

    test(name = "An action should not be satisfied by a provisioned event") {
        expectThat(subject = fixture.on.satisfiedBy(event = fixture.provisioned))
            .isEqualTo(false)
    }

    test(name = "An action should not be satisfied by an unavailable event") {
        val event = EntityBecameUnavailable(
            identifier = fixture.identifier,
            occurredAt = fixture.observedAt,
        )

        expectThat(subject = fixture.on.satisfiedBy(event = event))
            .isEqualTo(false)
    }

    test(name = "An action should not be satisfied by an action accepted event") {
        expectThat(
            subject = fixture.on.satisfiedBy(
                event = fixture.accepted(),
            ),
        ).isEqualTo(false)
    }

    test(name = "An action should not be satisfied by an action completed event") {
        val event = fixture.completed(
            accepted = fixture.accepted(),
        )

        expectThat(subject = fixture.on.satisfiedBy(event = event))
            .isEqualTo(false)
    }

    test(name = "An action should not be satisfied by an action failed event") {
        val event = fixture.failed(
            accepted = fixture.accepted(),
        )

        expectThat(subject = fixture.on.satisfiedBy(event = event))
            .isEqualTo(false)
    }

    test(name = "An on action should not be satisfied by a discovered camera state") {
        val event = EntityDiscovered(
            identifier = fixture.identifier,
            state = Camera.State.Known(
                onOff = required(OnOff(current = false)),
            ),
            occurredAt = fixture.observedAt,
        )

        expectThat(subject = fixture.on.satisfiedBy(event = event))
            .isEqualTo(false)
    }
}
