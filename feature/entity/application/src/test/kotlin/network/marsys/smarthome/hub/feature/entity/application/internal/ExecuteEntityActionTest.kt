package network.marsys.smarthome.hub.feature.entity.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.contains
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.hasSize
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.last
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.EntityNaming
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEntityEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEventStore
import network.marsys.smarthome.hub.feature.entity.application.helper.FixedClock
import network.marsys.smarthome.hub.feature.entity.application.helper.RecordingActionEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.helper.actionExecutor
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val ExecuteEntityActionTest by testSuite(
    name = "Execute entity action tests",
) {
    val clock = FixedClock(
        instant = Instant.parse("2024-06-01T00:00:00Z"),
    )

    test(name = "Action is not executed when entity does not exist") {
        runTest {
            val store = FakeEventStore()

            val processor = FakeEntityEventProcessor()
            val execute = ExecuteEntityActionImpl(
                dispatcher = FakeEntityActionDispatcher(),
                processor = processor,
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = this@test,
                    clock = clock,
                ),
            )

            val action = OnOff.Toggle.On(
                entity = EntityIdentifier("light.living-room"),
            )

            execute.invoke(action = action)

            expectThat(store.appended)
                .isEmpty()
        }
    }

    test(name = "Accepted action produces an accepted event") {
        val identifier = EntityIdentifier("light.living-room")

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
            ),
        )

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = FakeEntityActionDispatcher(),
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        execute.invoke(action = action)

        expectThat(store.appended)
            .single()
            .isA<EntityActionAccepted>()
            .get(EntityActionAccepted::action)
            .isEqualTo(action)
    }

    test(name = "Rejected action does not produce events") {
        val identifier = EntityIdentifier("light.living-room")

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
                EntityDiscovered(
                    identifier = identifier,
                    state = Light.State.Known(
                        onOff = required(OnOff(current = true)),
                        brightness = optional(Brightness(current = 50.percent)),
                    ),
                ),
            ),
        )

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = FakeEntityActionDispatcher(),
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = TargetTemperature.SetTargetTemperature(
            entity = identifier,
            temperature = 20.celsius,
        )

        execute.invoke(action = action)

        expectThat(store.appended)
            .isEmpty()
    }

    test(name = "Duplicate pending action is not accepted twice") {
        val identifier = EntityIdentifier("light.living-room")

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
            ),
        )

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = FakeEntityActionDispatcher(),
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        execute.invoke(action = action)
        execute.invoke(action = action)

        expectThat(store.appended)
            .single()
    }

    test(name = "Accepted action is dispatched") {
        val identifier = EntityIdentifier("light.living-room")

        val dispatcher = FakeEntityActionDispatcher()

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
            ),
        )

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = dispatcher,
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        execute.invoke(action = action)

        expectThat(dispatcher.dispatched)
            .single()
            .get(EntityActionAccepted::action)
            .isEqualTo(action)
    }

    test(name = "Rejected action is not dispatched") {
        val identifier = EntityIdentifier("light.living-room")

        val dispatcher = FakeEntityActionDispatcher()

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
                EntityDiscovered(
                    identifier = identifier,
                    state = Light.State.Known(
                        onOff = required(OnOff(current = true)),
                        brightness = optional(Brightness(current = 50.percent)),
                    ),
                ),
            ),
        )

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = dispatcher,
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = TargetTemperature.SetTargetTemperature(
            entity = identifier,
            temperature = 20.celsius,
        )

        execute.invoke(action = action)

        expectThat(dispatcher.dispatched)
            .isEmpty()
    }

    test(name = "Action is dispatched after saving event") {
        val identifier = EntityIdentifier("light.living-room")

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
            ),
        )

        val dispatcher = EntityActionDispatcher { accepted ->
            val history = store.load(entity = accepted.action.entity)

            expectThat(history)
                .contains(accepted)

            EntityActionDispatcher.Result.Claimed(count = 1)
        }

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = dispatcher,
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        execute.invoke(action = action)
    }

    test(name = "Action is not dispatched when saving event fails") {
        val identifier = EntityIdentifier("light.living-room")

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
            ),
            appendingFailure = IllegalStateException("Some simulated failure occurred while appending events."),
        )

        val dispatcher = FakeEntityActionDispatcher()

        val processor = FakeEntityEventProcessor()
        val execute = ExecuteEntityActionImpl(
            dispatcher = dispatcher,
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        expectThrows<IllegalStateException> {
            execute.invoke(action = action)
        }

        expectThat(dispatcher.dispatched)
            .isEmpty()
    }

    test(name = "Action is marked as failed when dispatching is unclaimed") {
        val identifier = EntityIdentifier("light.living-room")

        val store = FakeEventStore(
            initial = listOf(
                EntityProvisioned(
                    identifier = identifier,
                    type = Light,
                    naming = Light.naming(),
                ),
            ),
        )

        val processor = FakeEntityEventProcessor()
        val dispatcher = EntityActionDispatcher { accepted ->
            EntityActionDispatcher.Result.Unclaimed
        }

        val execute = ExecuteEntityActionImpl(
            dispatcher = dispatcher,
            processor = processor,
            store = store,
            synchronization = EntitySynchronization(),
            scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = this@test,
                clock = clock,
            ),
        )

        val action = OnOff.Toggle.On(
            entity = identifier,
        )

        execute.invoke(action = action)

        expectThat(processor.processed)
            .single()
            .isA<EntityActionFailed>()
            .get(EntityActionFailed::accepted)
            .get(EntityActionAccepted::action)
            .isEqualTo(action)
    }

    testSuite(
        name = "Scheduling action timeouts",
    ) {
        val identifier = EntityIdentifier("light.kitchen")
        val timeout = 5.seconds

        val provisioned = EntityProvisioned(
            identifier = identifier,
            type = Light,
            naming = EntityNaming(
                key = TranslationKey("light.kitchen"),
            ),
            occurredAt = Instant.parse("2026-01-01T12:00:00Z"),
        )

        val action = OnOff.Toggle.On(entity = identifier)

        test(name = "Executing an accepted action should schedule a timeout") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    dispatch = { _ ->
                        EntityActionDispatcher.Result.Claimed(count = 1)
                    },
                )

                expectThat(executor.invoke(action))
                    .isEqualTo(ExecuteEntityAction.Result.Accepted)

                val accepted = store.load(entity = identifier)
                    .filterIsInstance<EntityActionAccepted>()
                    .single()

                runCurrent()

                expectThat(processor.processed)
                    .isEmpty()

                advanceTimeBy(timeout)
                runCurrent()

                expectThat(processor.processed)
                    .single()
                    .isA<EntityActionFailed>()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)
            }
        }

        test(name = "Executing a rejected action should not schedule a timeout") {
            runTest {
                val accepted = EntityActionAccepted(
                    action = action,
                    occurredAt = Instant.parse("2026-01-01T12:00:01Z"),
                )

                val history = listOf(
                    provisioned,
                    accepted,
                )

                val store = FakeEventStore(initial = history)
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                )

                expectThat(executor.invoke(action))
                    .isEqualTo(
                        ExecuteEntityAction.Result.Rejected(
                            reason = EntityActionDecision.Reason.DuplicateAction,
                        ),
                    )

                runCurrent()
                advanceTimeBy(timeout)
                runCurrent()

                expectThat(processor.processed)
                    .isEmpty()

                expectThat(store.load(entity = identifier).toList())
                    .isEqualTo(history)
            }
        }

        test(name = "Executing an action for an unknown entity should not schedule a timeout") {
            runTest {
                val store = FakeEventStore()
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                )

                expectThat(executor.invoke(action))
                    .isEqualTo(ExecuteEntityAction.Result.NotFound)

                runCurrent()
                advanceTimeBy(timeout)
                runCurrent()

                expectThat(processor.processed)
                    .isEmpty()

                expectThat(store.load(entity = identifier))
                    .isEmpty()
            }
        }

        test(name = "An action timeout should elapse while the action is still being dispatched") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val dispatched = CompletableDeferred<EntityActionAccepted>()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    dispatch = { accepted ->
                        dispatched.complete(accepted)
                        awaitCancellation()
                    },
                )

                val execution = launch {
                    executor.invoke(action)
                }

                try {
                    runCurrent()

                    val accepted = dispatched.await()

                    expectThat(store.load(entity = identifier))
                        .contains(accepted)

                    expectThat(processor.processed)
                        .isEmpty()

                    advanceTimeBy(timeout)
                    runCurrent()

                    expectThat(execution.isActive)
                        .isEqualTo(true)

                    expectThat(processor.processed)
                        .single()
                        .isA<EntityActionFailed>()
                        .get(EntityActionFailed::accepted)
                        .isEqualTo(accepted)
                } finally {
                    execution.cancelAndJoin()
                }
            }
        }

        test(name = "Cancelling action execution should not cancel its scheduled timeout") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val dispatched = CompletableDeferred<EntityActionAccepted>()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    dispatch = { accepted ->
                        dispatched.complete(accepted)
                        awaitCancellation()
                    },
                )

                val execution = launch {
                    executor.invoke(action)
                }

                runCurrent()

                val accepted = dispatched.await()

                execution.cancelAndJoin()

                expectThat(processor.processed)
                    .isEmpty()

                advanceTimeBy(timeout)
                runCurrent()

                expectThat(processor.processed)
                    .single()
                    .isA<EntityActionFailed>()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)
            }
        }

        test(name = "Failing to dispatch an accepted action should not prevent its timeout") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    dispatch = {
                        throw IllegalStateException("Dispatch failed.")
                    },
                )

                expectThrows<IllegalStateException> { executor.invoke(action) }
                    .hasMessage("Dispatch failed.")

                val accepted = store.load(entity = identifier)
                    .filterIsInstance<EntityActionAccepted>()
                    .single()

                runCurrent()
                advanceTimeBy(timeout)
                runCurrent()

                expectThat(processor.processed)
                    .single()
                    .isA<EntityActionFailed>()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)
            }
        }

        test(name = "Executing an unclaimed action should still schedule a timeout") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    dispatch = {
                        EntityActionDispatcher.Result.Unclaimed
                    },
                )

                expectThat(executor.invoke(action))
                    .isEqualTo(ExecuteEntityAction.Result.NotFound)

                val accepted = store.load(entity = identifier)
                    .filterIsInstance<EntityActionAccepted>()
                    .single()

                expectThat(processor.processed)
                    .single()
                    .isA<EntityActionFailed>()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)

                runCurrent()
                advanceTimeBy(timeout)
                runCurrent()

                expectThat(processor.processed)
                    .hasSize(2)
                    .last()
                    .isA<EntityActionFailed>()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)
            }
        }

        test(name = "An action should be accepted again after its timeout has elapsed") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val synchronization = EntitySynchronization()

                val processor = EntityEventProcessor(
                    store = store,
                    publisher = { _, _ -> },
                    synchronization = synchronization,
                )

                val dispatcher = EntityActionDispatcher {
                    EntityActionDispatcher.Result.Claimed(count = 1)
                }

                val executor = ExecuteEntityActionImpl(
                    dispatcher = dispatcher,
                    processor = processor,
                    store = store,
                    synchronization = synchronization,
                    scheduler = EntityActionTimeoutScheduler(
                        processor = processor,
                        scope = backgroundScope,
                        clock = Clock.System,
                        timeout = timeout,
                    ),
                )

                expectThat(executor.invoke(action))
                    .isEqualTo(ExecuteEntityAction.Result.Accepted)

                expectThat(subject = EntityAggregate(history = store.load(entity = identifier)).pending)
                    .single()

                runCurrent()
                advanceTimeBy(timeout)
                runCurrent()

                expectThat(EntityAggregate(history = store.load(entity = identifier)).pending)
                    .isEmpty()

                expectThat(subject = store.load(entity = identifier).filterIsInstance<EntityActionFailed>())
                    .single()

                expectThat(executor.invoke(action))
                    .isEqualTo(ExecuteEntityAction.Result.Accepted)

                expectThat(EntityAggregate(history = store.load(entity = identifier)).pending)
                    .single()
            }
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
