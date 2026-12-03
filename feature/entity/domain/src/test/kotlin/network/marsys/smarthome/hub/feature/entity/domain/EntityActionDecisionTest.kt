package network.marsys.smarthome.hub.feature.entity.domain

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isEmpty
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import kotlin.time.Instant

val EntityActionDecisionTest by testSuite(
    name = "Entity action decision tests",
) {
    test(name = "Accepted decision should contain the accepted event") {
        val accepted = EntityActionAccepted(
            action = Brightness.SetBrightness(
                entity = EntityIdentifier("light.living-room"),
                brightness = 76.percent,
            ),
            occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
        )

        val decision = EntityActionDecision.Accepted(
            accepted = accepted,
        )

        expectThat(decision)
            .with(EntityActionDecision.Accepted::superseded) {
                isEmpty()
            }
            .with(EntityActionDecision.Accepted::events) {
                containsExactly(accepted)
            }
    }

    test(name = "Superseded events should precede the accepted event") {
        val identifier = EntityIdentifier("light.living-room")

        val previous = EntityActionAccepted(
            action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 80.percent,
            ),
            occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
        )

        val accepted = EntityActionAccepted(
            action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 70.percent,
            ),
            occurredAt = Instant.parse("2026-01-01T12:00:01Z"),
        )

        val superseded = EntityActionSuperseded(
            accepted = previous,
            occurredAt = accepted.occurredAt,
        )

        val decision = EntityActionDecision.Accepted(
            accepted = accepted,
            superseded = listOf(superseded),
        )

        expectThat(decision.events)
            .containsExactly(superseded, accepted)
    }
}
