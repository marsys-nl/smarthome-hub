package network.marsys.smarthome.hub.feature.entity.domain

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isFalse
import dev.nmarsman.expect.assertions.isTrue
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.System
import network.marsys.smarthome.domain.unit.percent

val EntityActionConflictTest by testSuite(
    name = "Entity action conflict tests",
) {
    val identifier = EntityIdentifier("light.living-room")

    val action = Brightness.SetBrightness(
        entity = identifier,
        brightness = 76.percent,
    )

    test(name = "Actions targeting the same capability should conflict") {
        val other = Brightness.SetBrightness(
            entity = identifier,
            brightness = 77.percent,
        )

        expectThat(action.conflictsWith(other))
            .isTrue()
    }

    test(name = "Identical SetValue actions should conflict") {
        val other = Brightness.SetBrightness(
            entity = identifier,
            brightness = 76.percent,
        )

        expectThat(action.conflictsWith(other))
            .isTrue()
    }

    test(name = "Actions targeting different entities should not conflict") {
        val other = Brightness.SetBrightness(
            entity = EntityIdentifier("light.kitchen"),
            brightness = 76.percent,
        )

        expectThat(action.conflictsWith(other))
            .isFalse()
    }

    test(name = "Actions targeting different capabilities should not conflict") {
        val other = OnOff.Toggle.On(
            entity = identifier,
        )

        expectThat(action.conflictsWith(other))
            .isFalse()
    }

    test(name = "Actions targeting different contexts should not conflict") {
        val other = Brightness.SetBrightness(
            entity = identifier,
            brightness = 76.percent,
            context = System.MemoryType.Total,
        )

        expectThat(action.conflictsWith(other))
            .isFalse()
    }

    test(name = "Actions targeting the same non-empty context should conflict") {
        val first = Brightness.SetBrightness(
            entity = identifier,
            brightness = 76.percent,
            context = System.MemoryType.Total,
        )

        val second = Brightness.SetBrightness(
            entity = identifier,
            brightness = 77.percent,
            context = System.MemoryType.Total,
        )

        expectThat(first.conflictsWith(second))
            .isTrue()
    }

    test(name = "On and off actions targeting the same capability should conflict") {
        val on = OnOff.Toggle.On(entity = identifier)
        val off = OnOff.Toggle.Off(entity = identifier)

        expectThat(on.conflictsWith(off))
            .isTrue()

        expectThat(off.conflictsWith(on))
            .isTrue()
    }

    test(name = "Conflict detection should be symmetric") {
        val other = Brightness.SetBrightness(
            entity = identifier,
            brightness = 77.percent,
        )

        expectThat(action.conflictsWith(other))
            .isEqualTo(other.conflictsWith(action))
    }

    testSuite(name = "Entity actions that don't target a capability") {
        val other = FakeEntityAction(
            entity = identifier,
        )

        test(name = "A normal entity action should not conflict with a capability targeting entity action") {
            expectThat(other.conflictsWith(action))
                .isFalse()
        }

        test(name = "A capability targeting entity action should not conflict with a normal entity action") {
            expectThat(action.conflictsWith(other))
                .isFalse()
        }

        test(name = "Normal entity actions should not conflict with each other") {
            expectThat(other.conflictsWith(other))
                .isFalse()
        }
    }
}

private data class FakeEntityAction(
    override val entity: EntityIdentifier,
) : Entity.Action
