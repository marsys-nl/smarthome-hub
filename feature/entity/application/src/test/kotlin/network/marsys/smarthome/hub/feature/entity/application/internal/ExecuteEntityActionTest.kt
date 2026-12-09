package network.marsys.smarthome.hub.feature.entity.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEntityEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEventStore
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

val ExecuteEntityActionTest by testSuite(
    name = "Execute entity action tests",
) {
    val identifier = EntityIdentifier("light.living-room")

    val provisioned = EntityProvisioned(
        identifier = identifier,
        type = Light,
        naming = Light.naming(),
    )

    val discovered = EntityDiscovered(
        identifier = identifier,
        state = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = optional(Brightness(current = 50.percent)),
        ),
    )

    val action = OnOff.Toggle.Off(entity = identifier)

    test(name = "Action is not executed when entity does not exist") {
        runTest {
            val store = FakeEventStore()
            val dispatcher = FakeEntityActionDispatcher()
            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = dispatcher,
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.NotFound)

            expectThat(store.appended)
                .isEmpty()

            expectThat(dispatcher.dispatched)
                .isEmpty()

            expectThat(registerer.registrations)
                .isEmpty()

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "Accepted action is persisted, registered and dispatched in order") {
        runTest {
            val dispatched = mutableListOf<EntityActionAccepted>()

            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()
            val dispatcher: EntityActionDispatcher = { accepted ->
                expectThat(registerer.registrations)
                    .single()
                    .get { decision.accepted }
                    .isEqualTo(accepted)

                dispatched += accepted

                EntityActionDispatcher.Result.Claimed(count = 1)
            }

            val execute = ExecuteEntityActionImpl(
                dispatcher = dispatcher,
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = { decision, onTimeout ->
                    expectThat(store.appended)
                        .containsExactly(decision.events)

                    registerer.register(
                        decision = decision,
                        onTimeout = onTimeout,
                    )
                },
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            val accepted = expectThat(store.appended)
                .single()
                .isA<EntityActionAccepted>()
                .with(EntityActionAccepted::action) {
                    isEqualTo(action)
                }
                .subject

            expectThat(registerer.registrations)
                .single()
                .get(FakeEntityActionRegisterer.Registration::decision)
                .isEqualTo(
                    EntityActionDecision.Accepted(
                        accepted = accepted,
                    ),
                )

            expectThat(dispatched)
                .containsExactly(accepted)

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "Rejected action is neither persisted, registered nor dispatched") {
        runTest {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val dispatcher = FakeEntityActionDispatcher()
            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = dispatcher,
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            val unsupported = TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 20.celsius,
            )

            expectThat(execute.invoke(action = unsupported))
                .isA<ExecuteEntityAction.Result.Rejected>()

            expectThat(store.appended)
                .isEmpty()

            expectThat(registerer.registrations)
                .isEmpty()

            expectThat(dispatcher.dispatched)
                .isEmpty()

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "Duplicate pending action is not executed twice") {
        runTest {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val dispatcher = FakeEntityActionDispatcher()
            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = dispatcher,
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(execute.invoke(action = action))
                .isEqualTo(
                    ExecuteEntityAction.Result.Rejected(
                        reason = EntityActionDecision.Reason.DuplicateAction,
                    ),
                )

            expectThat(store.appended)
                .single()

            expectThat(registerer.registrations)
                .single()

            expectThat(dispatcher.dispatched)
                .single()

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "Accepted replacement persists and registers superseded actions") {
        runTest {
            val original = EntityActionAccepted(
                action = Brightness.SetBrightness(
                    entity = identifier,
                    brightness = 80.percent,
                ),
                occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    discovered,
                    original,
                ),
            )

            val dispatcher = FakeEntityActionDispatcher()
            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = dispatcher,
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            val replacement = Brightness.SetBrightness(
                entity = identifier,
                brightness = 70.percent,
            )

            expectThat(execute.invoke(action = replacement))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            val accepted = store.appended
                .filterIsInstance<EntityActionAccepted>()
                .single()

            val superseded = EntityActionSuperseded(
                accepted = original,
                occurredAt = accepted.occurredAt,
            )

            expectThat(accepted.action)
                .isEqualTo(replacement)

            expectThat(store.appended)
                .containsExactly(superseded, accepted)

            expectThat(registerer.registrations)
                .single()
                .get(FakeEntityActionRegisterer.Registration::decision)
                .isEqualTo(
                    EntityActionDecision.Accepted(
                        accepted = accepted,
                        superseded = listOf(superseded),
                    ),
                )

            expectThat(dispatcher.dispatched)
                .containsExactly(accepted)

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "Action is marked as failed when dispatching is unclaimed") {
        runTest {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = {
                    EntityActionDispatcher.Result.Unclaimed
                },
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.NotFound)

            val accepted = store.appended
                .filterIsInstance<EntityActionAccepted>()
                .single()

            expectThat(registerer.registrations)
                .single()
                .get(FakeEntityActionRegisterer.Registration::decision)
                .get(EntityActionDecision.Accepted::accepted)
                .isEqualTo(accepted)

            expectThat(processor.processed)
                .single()
                .isA<EntityActionFailed>()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)
        }
    }

    test(name = "An unclaimed action should remain accepted when its failure event is ignored") {
        runTest {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processed = mutableListOf<Event>()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = {
                    EntityActionDispatcher.Result.Unclaimed
                },
                processor = { event ->
                    processed.add(event)
                    ProcessEntityEvent.Result.Ignored
                },
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            val accepted = store.appended
                .filterIsInstance<EntityActionAccepted>()
                .single()

            expectThat(registerer.registrations)
                .single()
                .get(FakeEntityActionRegisterer.Registration::decision)
                .get(EntityActionDecision.Accepted::accepted)
                .isEqualTo(accepted)

            expectThat(processed)
                .single()
                .isA<EntityActionFailed>()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)
        }
    }

    test(name = "Action timeout is forwarded to the event processor") {
        runTest {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = FakeEntityActionDispatcher(),
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            execute.invoke(action = action)

            val registration = registerer.registrations
                .single()

            val failed = EntityActionFailed(
                accepted = registration.decision.accepted,
                occurredAt = registration.decision.accepted.occurredAt + 15.seconds,
            )

            expectThat(processor.processed)
                .isEmpty()

            registration.onTimeout.invoke(failed)

            expectThat(processor.processed)
                .containsExactly(failed)
        }
    }

    test(name = "Failing to dispatch an accepted action does not prevent its registration") {
        runTest {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = {
                    throw IllegalStateException("Dispatch failed.")
                },
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = CoroutineScope(
                        backgroundScope.coroutineContext +
                            SupervisorJob(backgroundScope.coroutineContext[Job]),
                    ),
                ),
                clock = Clock.System,
            )

            expectThrows<IllegalStateException> { execute.invoke(action = action) }
                .hasMessage("Dispatch failed.")

            val accepted = store.appended
                .filterIsInstance<EntityActionAccepted>()
                .single()

            val registration = registerer.registrations
                .single()

            expectThat(registration.decision.accepted)
                .isEqualTo(accepted)

            val failed = EntityActionFailed(
                accepted = accepted,
                occurredAt = accepted.occurredAt + 15.seconds,
            )

            registration.onTimeout.invoke(failed)

            expectThat(processor.processed)
                .containsExactly(failed)
        }
    }

    test(name = "An action should return not found when the loaded entity does not match") {
        runTest {
            val otherProvisioned = EntityProvisioned(
                identifier = EntityIdentifier("light.kitchen"),
                type = Light,
                naming = Light.naming(),
            )

            val delegate = FakeEventStore()

            val store = object : EventStore by delegate {
                override suspend fun load(
                    entity: EntityIdentifier,
                ) = listOf<Event>(otherProvisioned)
            }

            val dispatcher = FakeEntityActionDispatcher()
            val processor = FakeEntityEventProcessor()
            val registerer = FakeEntityActionRegisterer()

            val execute = ExecuteEntityActionImpl(
                dispatcher = dispatcher,
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                registerer = registerer,
                coordinator = EntityActionDispatchCoordinator(
                    scope = backgroundScope,
                ),
                clock = Clock.System,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.NotFound)

            expectThat(delegate.appended)
                .isEmpty()

            expectThat(dispatcher.dispatched)
                .isEmpty()

            expectThat(registerer.registrations)
                .isEmpty()

            expectThat(processor.processed)
                .isEmpty()
        }
    }
}

private class FakeEntityActionDispatcher : EntityActionDispatcher {
    val dispatched = mutableListOf<EntityActionAccepted>()

    override suspend fun dispatch(accepted: EntityActionAccepted): EntityActionDispatcher.Result {
        dispatched += accepted
        return EntityActionDispatcher.Result.Claimed(count = 1)
    }
}

private class FakeEntityActionRegisterer : RegisterEntityAction {
    val registrations = mutableListOf<Registration>()

    override fun register(
        decision: EntityActionDecision.Accepted,
        onTimeout: suspend (EntityActionFailed) -> Unit,
    ) {
        registrations += Registration(
            decision = decision,
            onTimeout = onTimeout,
        )
    }

    data class Registration(
        val decision: EntityActionDecision.Accepted,
        val onTimeout: suspend (EntityActionFailed) -> Unit,
    )
}
