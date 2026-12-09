package network.marsys.smarthome.hub.feature.entity.domain.decider

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Speaker
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.Dimension
import network.marsys.smarthome.domain.unit.Quantity
import network.marsys.smarthome.domain.unit.fraction
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionValidation

val EntityActionValidatorTest by testSuite(
    name = "Entity action decider tests",
) {
    val identifier = EntityIdentifier("light.kitchen")

    test(
        name = "Applying an entity action to an entity with a different identifier " +
            "should return a rejected decision with reason being mismatched entity",
    ) {
        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        val entity = Light(
            identifier = EntityIdentifier("light.living-room"),
            naming = Light.naming(),
            state = Light.State.Unknown,
        )

        expectThat(EntityActionValidator.validate(entity, action))
            .isA<EntityActionValidation.Rejected>()
            .get(EntityActionValidation.Rejected::reason)
            .isA<EntityActionDecision.Reason.MismatchedEntity>()
    }

    test(
        name = "Applying an entity action to an unsupported entity " +
            "should return a rejected decision with reason being unsupported",
    ) {
        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        val entity = Speaker(
            identifier = identifier,
            naming = Speaker.naming(),
            state = Speaker.State.Unknown,
        )

        expectThat(EntityActionValidator.validate(entity, action))
            .isA<EntityActionValidation.Rejected>()
            .get(EntityActionValidation.Rejected::reason)
            .isA<EntityActionDecision.Reason.Unsupported>()
    }

    testSuite(
        name = "Set value action validation",
    ) {
        fun state(
            onOff: Boolean = true,
            brightness: Quantity<Dimension.Ratio>? = 75.percent,
        ) = Light.State.Known(
            onOff = required(OnOff(current = onOff)),
            brightness = optional(brightness?.let { Brightness(current = it) }),
        )

        test(name = "An action on an unknown state should be rejected") {
            val action = Brightness.SetBrightness(
                entity = EntityIdentifier("light.test"),
                brightness = 75.percent,
            )

            expectThat(
                EntityActionValidator.validate(
                    state = Light.State.Unknown,
                    action = action,
                ),
            ).isEqualTo(
                EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.UnknownState,
                ),
            )
        }

        test(name = "An action for an unsupported capability should be rejected") {
            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.percent,
            )

            expectThat(
                subject = EntityActionValidator.validate(
                    state = state(brightness = null),
                    action = action,
                ),
            ).isEqualTo(
                expected = EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.Unsupported,
                ),
            )
        }

        test(name = "An action with a matching capability should be rejected as duplicate state") {
            val action = OnOff.Toggle.On(entity = identifier)

            expectThat(
                subject = EntityActionValidator.validate(
                    state = state(onOff = true),
                    action = action,
                ),
            ).isEqualTo(
                expected = EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.DuplicateState,
                ),
            )
        }

        test(name = "An action with a different capability value should be accepted") {
            val action = OnOff.Toggle.On(entity = identifier)

            expectThat(
                subject = EntityActionValidator.validate(
                    state = state(onOff = false),
                    action = action,
                ),
            ).isEqualTo(
                expected = EntityActionValidation.Accepted,
            )
        }

        test(name = "An action with a semantically equivalent capability value should be rejected") {
            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 0.75.fraction,
            )

            expectThat(
                subject = EntityActionValidator.validate(
                    state = state(brightness = 75.percent),
                    action = action,
                ),
            ).isEqualTo(
                expected = EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.DuplicateState,
                ),
            )
        }

        test(name = "An action on a read-only capability should be rejected") {
            val state = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(
                    Brightness(
                        current = 50.percent,
                        control = Capability.Control.ReadOnly,
                    ),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = EntityIdentifier("light.test"),
                brightness = 75.percent,
            )

            expectThat(
                EntityActionValidator.validate(
                    state = state,
                    action = action,
                ),
            ).isEqualTo(
                EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.ReadOnly,
                ),
            )
        }

        test(name = "An action on a read-only capability should be rejected even when the value matches") {
            val state = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(
                    Brightness(
                        current = 50.percent,
                        control = Capability.Control.ReadOnly,
                    ),
                ),
            )

            val action = Brightness.SetBrightness(
                entity = EntityIdentifier("light.test"),
                brightness = 50.percent,
            )

            expectThat(
                EntityActionValidator.validate(
                    state = state,
                    action = action,
                ),
            ).isEqualTo(
                EntityActionValidation.Rejected(
                    reason = EntityActionDecision.Reason.ReadOnly,
                ),
            )
        }

        test(name = "An action on a controllable computed capability should be accepted") {
            val state = Light.State.Known(
                onOff = required(OnOff(current = true)),
                brightness = optional(
                    value = Brightness(
                        current = 50.percent,
                        control = Capability.Control.Controllable,
                    ),
                    origin = Capability.Origin.Computed,
                ),
            )

            val action = Brightness.SetBrightness(
                entity = EntityIdentifier("light.test"),
                brightness = 75.percent,
            )

            expectThat(
                EntityActionValidator.validate(
                    state = state,
                    action = action,
                ),
            ).isEqualTo(EntityActionValidation.Accepted)
        }
    }

    test(name = "An action should be validated against a capability with a matching context") {
        val state = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = Capability.Unsupported,
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        expectThat(
            subject = EntityActionValidator.validate(
                state = state,
                action = action,
            ),
        ).isEqualTo(
            expected = EntityActionValidation.Rejected(
                reason = EntityActionDecision.Reason.DuplicateState,
            ),
        )
    }

    test(name = "An action for a capability with a different context should be rejected") {
        val state = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = Capability.Unsupported,
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
            context = Channel(1),
        )

        expectThat(
            subject = EntityActionValidator.validate(
                state = state,
                action = action,
            ),
        ).isEqualTo(
            expected = EntityActionValidation.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            ),
        )
    }

    test(name = "An action with a non-empty context should be rejected for a light with an unknown state") {
        val entity = Light(
            identifier = identifier,
            naming = Light.naming(),
            state = Light.State.Unknown,
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
            context = Channel(1),
        )

        expectThat(
            subject = LightEntityActionValidator.validate(
                entity = entity,
                action = action,
            ),
        ).isEqualTo(
            expected = EntityActionValidation.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            ),
        )
    }

    test(name = "A non-capability action should be rejected for a light") {
        val entity = Light(
            identifier = identifier,
            naming = Light.naming(),
            state = Light.State.Unknown,
        )

        val action = Restart(entity = identifier)

        expectThat(
            subject = LightEntityActionValidator.validate(
                entity = entity,
                action = action,
            ),
        ).isEqualTo(
            expected = EntityActionValidation.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            ),
        )
    }
}

private data class Channel(val number: Int) : Capability.Context.Element {
    override val key: Capability.Context.Key<*>
        get() = Key

    data object Key : Capability.Context.Key<Channel>
}

private data class Restart(
    override val entity: EntityIdentifier,
) : Entity.Action
