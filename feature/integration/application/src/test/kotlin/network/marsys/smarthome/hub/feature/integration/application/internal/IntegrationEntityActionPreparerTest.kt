package network.marsys.smarthome.hub.feature.integration.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionPreparer
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationActionPreparer
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import kotlin.time.Clock

val IntegrationEntityActionPreparerTest by testSuite(
    name = "Integration entity action preparer tests",
) {
    test(name = "Preparing an action when no integrations are known should return Unclaimed") {
        val fixture = PreparerFixture()

        expectThat(fixture.prepare())
            .isEqualTo(EntityActionPreparer.Result.Unclaimed)
    }

    test(name = "Preparing an action when no integration claims it should return Unclaimed") {
        val fixture = PreparerFixture(
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.NotResponsible
            },
        )

        expectThat(fixture.prepare())
            .isEqualTo(EntityActionPreparer.Result.Unclaimed)
    }

    test(name = "Preparing an action claimed by one integration should return Prepared without executing it") {
        val executed = mutableListOf<EntityActionAccepted>()

        val fixture = PreparerFixture(
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Prepared(
                    execution = { accepted ->
                        executed.add(accepted)
                    },
                )
            },
        )

        expectThat(fixture.prepare())
            .isA<EntityActionPreparer.Result.Prepared>()

        expectThat(executed)
            .isEmpty()
    }

    test(name = "Executing a prepared action should execute the integration action") {
        val executed = mutableListOf<EntityActionAccepted>()

        val fixture = PreparerFixture(
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Prepared(
                    execution = { accepted ->
                        executed.add(accepted)
                    },
                )
            },
        )

        val prepared = expectThat(fixture.prepare())
            .isA<EntityActionPreparer.Result.Prepared>()
            .subject

        expectThat(executed)
            .isEmpty()

        prepared.execution.execute(
            accepted = fixture.accepted,
        )

        expectThat(executed)
            .containsExactly(fixture.accepted)
    }

    test(name = "Preparing an unsupported action claimed by one integration should return Unsupported") {
        val fixture = PreparerFixture(
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Unsupported
            },
        )

        expectThat(fixture.prepare())
            .isEqualTo(EntityActionPreparer.Result.Unsupported)
    }

    for (count in 2..10) {
        test(name = "Preparing an action claimed by $count integrations should return Ambiguous") {
            val executed = mutableListOf<EntityActionAccepted>()

            val integrations = List(count) {
                FakePreparingIntegration {
                    IntegrationActionPreparer.Result.Prepared(
                        execution = { accepted ->
                            executed.add(accepted)
                        },
                    )
                }
            }

            val fixture = PreparerFixture(
                *integrations.toTypedArray(),
            )

            expectThat(fixture.prepare())
                .isEqualTo(EntityActionPreparer.Result.Ambiguous)

            expectThat(executed)
                .isEmpty()
        }
    }

    test(name = "Preparing an action claimed by a prepared and an unsupported integration should return Ambiguous") {
        val executed = mutableListOf<EntityActionAccepted>()

        val fixture = PreparerFixture(
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Prepared(
                    execution = { accepted ->
                        executed.add(accepted)
                    },
                )
            },
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Unsupported
            },
        )

        expectThat(fixture.prepare())
            .isEqualTo(EntityActionPreparer.Result.Ambiguous)

        expectThat(executed)
            .isEmpty()
    }

    test(name = "Preparing an action claimed by multiple unsupported integrations should return Ambiguous") {
        val fixture = PreparerFixture(
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Unsupported
            },
            FakePreparingIntegration {
                IntegrationActionPreparer.Result.Unsupported
            },
        )

        expectThat(fixture.prepare())
            .isEqualTo(EntityActionPreparer.Result.Ambiguous)
    }

    test(name = "All integrations should be consulted before returning a prepared action") {
        val operations = mutableListOf<String>()

        val fixture = PreparerFixture(
            FakePreparingIntegration {
                operations.add("prepare.first")

                IntegrationActionPreparer.Result.NotResponsible
            },
            FakePreparingIntegration {
                operations.add("prepare.second")

                IntegrationActionPreparer.Result.Prepared(
                    execution = {
                        operations.add("execute.second")
                    },
                )
            },
            FakePreparingIntegration {
                operations.add("prepare.third")

                IntegrationActionPreparer.Result.NotResponsible
            },
        )

        val prepared = expectThat(fixture.prepare())
            .isA<EntityActionPreparer.Result.Prepared>()
            .subject

        expectThat(operations)
            .containsExactly(
                "prepare.first",
                "prepare.second",
                "prepare.third",
            )

        prepared.execution.execute(
            accepted = fixture.accepted,
        )

        expectThat(operations)
            .containsExactly(
                "prepare.first",
                "prepare.second",
                "prepare.third",
                "execute.second",
            )
    }

    test(name = "Preparing an action should pass the original action to all integrations") {
        val received = mutableListOf<Entity.Action>()

        val fixture = PreparerFixture(
            FakePreparingIntegration { action ->
                received.add(action)

                IntegrationActionPreparer.Result.NotResponsible
            },
            FakePreparingIntegration { action ->
                received.add(action)

                IntegrationActionPreparer.Result.NotResponsible
            },
        )

        expectThat(fixture.prepare())
            .isEqualTo(EntityActionPreparer.Result.Unclaimed)

        expectThat(received)
            .containsExactly(
                fixture.action,
                fixture.action,
            )
    }
}

private class FakePreparingIntegration(
    preparer: IntegrationActionPreparer,
) : Integration, IntegrationActionPreparer by preparer {
    override val identifier: IntegrationIdentifier =
        IntegrationIdentifier("integration.fake")

    override val status: StateFlow<Integration.Status> =
        MutableStateFlow(value = Integration.Status.Running)
}

private class PreparerFixture(
    vararg integrations: Integration,
) {
    val action = OnOff.Toggle.On(
        entity = EntityIdentifier("light.living-room"),
    )

    val accepted = EntityActionAccepted(
        action = action,
        occurredAt = Clock.System.now(),
    )

    val preparer = IntegrationEntityActionPreparer(
        query = { integrations.toList() },
    )

    fun prepare(): EntityActionPreparer.Result =
        preparer.prepare(action = action)
}
