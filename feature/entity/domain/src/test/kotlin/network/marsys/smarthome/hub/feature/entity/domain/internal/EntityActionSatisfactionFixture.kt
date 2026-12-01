package network.marsys.smarthome.hub.feature.entity.domain.internal

import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.EntityNaming
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import kotlin.time.Instant

internal object EntityActionSatisfactionFixture {
    val identifier = EntityIdentifier("light.kitchen")

    val acceptedAt = Instant.parse("2026-01-01T12:00:00Z")
    val observedAt = Instant.parse("2026-01-01T12:00:01Z")
    val earlierAt = Instant.parse("2026-01-01T11:59:59Z")

    val on = OnOff.Toggle.On(entity = identifier)
    val off = OnOff.Toggle.Off(entity = identifier)

    val brightness = Brightness.SetBrightness(
        entity = identifier,
        brightness = 75.0.percent,
    )

    val provisioned = EntityProvisioned(
        identifier = identifier,
        type = Light,
        naming = EntityNaming(
            key = TranslationKey("light.kitchen"),
        ),
        occurredAt = earlierAt,
    )

    fun state(on: Boolean): Light.State.Known =
        Light.State.Known(
            onOff = required(OnOff(current = on)),
            brightness = optional(Brightness(current = 50.0.percent)),
        )

    fun discovered(
        on: Boolean,
        occurredAt: Instant = observedAt,
    ): EntityDiscovered =
        EntityDiscovered(
            identifier = identifier,
            state = state(on = on),
            occurredAt = occurredAt,
        )

    fun accepted(
        action: Entity.Action = on,
        occurredAt: Instant = acceptedAt,
    ): EntityActionAccepted =
        EntityActionAccepted(
            action = action,
            occurredAt = occurredAt,
        )

    fun updated(
        on: Boolean,
        occurredAt: Instant = observedAt,
        identifier: EntityIdentifier = this.identifier,
    ): CapabilityUpdated =
        CapabilityUpdated(
            identifier = identifier,
            capability = OnOff(current = on),
            occurredAt = occurredAt,
        )

    fun completed(
        accepted: EntityActionAccepted,
        occurredAt: Instant = observedAt,
    ): EntityActionCompleted =
        EntityActionCompleted(
            accepted = accepted,
            occurredAt = occurredAt,
        )

    fun failed(
        accepted: EntityActionAccepted,
        occurredAt: Instant = observedAt,
    ): EntityActionFailed =
        EntityActionFailed(
            accepted = accepted,
            occurredAt = occurredAt,
        )
}
