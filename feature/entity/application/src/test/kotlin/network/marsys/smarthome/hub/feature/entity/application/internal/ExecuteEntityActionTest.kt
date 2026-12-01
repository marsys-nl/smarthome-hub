package network.marsys.smarthome.hub.feature.entity.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.contains
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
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
import network.marsys.smarthome.domain.entity.Entity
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
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionPreparer
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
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
            val preparer = FakeEntityActionPreparer()

            val processor = FakeEntityEventProcessor()
            val execute = ExecuteEntityActionImpl(
                preparer = preparer,
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
                    clock = clock,
                ),
            )

            val action = OnOff.Toggle.On(
                entity = EntityIdentifier("light.living-room"),
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.NotFound)

            expectThat(store.appended)
                .isEmpty()

            expectThat(preparer.prepared)
                .isEmpty()

            expectThat(preparer.executed)
                .isEmpty()
        }
    }

    test(name = "Accepted action produces an accepted event") {
        runTest {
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
                preparer = FakeEntityActionPreparer(),
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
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
    }

    test(name = "Rejected action does not produce events") {
        runTest {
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
                preparer = FakeEntityActionPreparer(),
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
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
    }

    test(name = "Duplicate pending action is not accepted twice") {
        runTest {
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
                preparer = FakeEntityActionPreparer(),
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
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
    }

    test(name = "Accepted action is prepared and executed") {
        runTest {
            val identifier = EntityIdentifier("light.living-room")

            val preparer = FakeEntityActionPreparer()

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
                preparer = preparer,
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
                    clock = clock,
                ),
            )

            val action = OnOff.Toggle.On(
                entity = identifier,
            )

            execute.invoke(action = action)

            expectThat(preparer.prepared)
                .containsExactly(action)

            expectThat(preparer.executed)
                .single()
                .get(EntityActionAccepted::action)
                .isEqualTo(action)
        }
    }

    test(name = "Rejected action is neither prepared nor executed") {
        runTest {
            val identifier = EntityIdentifier("light.living-room")

            val preparer = FakeEntityActionPreparer()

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
                preparer = preparer,
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
                    clock = clock,
                ),
            )

            val action = TargetTemperature.SetTargetTemperature(
                entity = identifier,
                temperature = 20.celsius,
            )

            execute.invoke(action = action)

            expectThat(preparer.prepared)
                .isEmpty()

            expectThat(preparer.executed)
                .isEmpty()
        }
    }

    test(name = "Action is prepared before saving the event and executed afterwards") {
        runTest {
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

            val executed = mutableListOf<EntityActionAccepted>()
            val preparer = EntityActionPreparer { action ->
                expectThat(store.appended)
                    .isEmpty()

                EntityActionPreparer.Result.Prepared(
                    execution = { accepted ->
                        expectThat(store.load(entity = action.entity))
                            .contains(accepted)

                        executed += accepted
                    },
                )
            }

            val processor = FakeEntityEventProcessor()
            val execute = ExecuteEntityActionImpl(
                preparer = preparer,
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
                    clock = clock,
                ),
            )

            val action = OnOff.Toggle.On(
                entity = identifier,
            )

            expectThat(execute.invoke(action = action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(executed)
                .single()
                .get(EntityActionAccepted::action)
                .isEqualTo(action)
        }
    }

    test(name = "Action is not executed when saving event fails") {
        runTest {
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

            val preparer = FakeEntityActionPreparer()

            val processor = FakeEntityEventProcessor()
            val execute = ExecuteEntityActionImpl(
                preparer = preparer,
                store = store,
                synchronization = EntitySynchronization(),
                scheduler = EntityActionTimeoutScheduler(
                    processor = processor,
                    scope = backgroundScope,
                    clock = clock,
                ),
            )

            val action = OnOff.Toggle.On(
                entity = identifier,
            )

            expectThrows<IllegalStateException> {
                execute.invoke(action = action)
            }

            expectThat(preparer.prepared)
                .containsExactly(action)

            expectThat(preparer.executed)
                .isEmpty()
        }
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
                    prepare = { _ ->
                        EntityActionPreparer.Result.Prepared(execution = { })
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

        test(name = "An action timeout should elapse while the action is still being executed") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val started = CompletableDeferred<EntityActionAccepted>()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    prepare = {
                        EntityActionPreparer.Result.Prepared(
                            execution = { accepted ->
                                started.complete(accepted)
                                awaitCancellation()
                            },
                        )
                    },
                )

                val execution = launch {
                    executor.invoke(action)
                }

                try {
                    runCurrent()

                    val accepted = started.await()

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

                val started = CompletableDeferred<EntityActionAccepted>()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    prepare = {
                        EntityActionPreparer.Result.Prepared(
                            execution = { accepted ->
                                started.complete(accepted)
                                awaitCancellation()
                            },
                        )
                    },
                )

                val execution = launch {
                    executor.invoke(action)
                }

                runCurrent()

                val accepted = started.await()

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

        test(name = "Failing to execute an accepted action should not prevent its timeout") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    prepare = {
                        EntityActionPreparer.Result.Prepared(
                            execution = {
                                throw IllegalStateException("Execution failed.")
                            },
                        )
                    },
                )

                expectThrows<IllegalStateException> { executor.invoke(action) }
                    .hasMessage("Execution failed.")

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

        for ((preparation, expected) in listOf(
            EntityActionPreparer.Result.Unclaimed to ExecuteEntityAction.Result.NotFound,
            EntityActionPreparer.Result.Unsupported to ExecuteEntityAction.Result.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            ),
            EntityActionPreparer.Result.Ambiguous to ExecuteEntityAction.Result.Rejected(
                reason = EntityActionDecision.Reason.Unsupported,
            ),
        )) {
            test(name = "Preparation returning $preparation should not accept an action or schedule a timeout") {
                runTest {
                    val store = FakeEventStore(initial = listOf(provisioned))
                    val processor = RecordingActionEventProcessor()

                    val executor = actionExecutor(
                        store = store,
                        processor = processor,
                        timeout = timeout,
                        prepare = { preparation },
                    )

                    expectThat(executor.invoke(action))
                        .isEqualTo(expected)

                    expectThat(store.load(entity = identifier).toList())
                        .isEqualTo(listOf(provisioned))

                    expectThat(processor.processed)
                        .isEmpty()

                    runCurrent()
                    advanceTimeBy(timeout)
                    runCurrent()

                    expectThat(processor.processed)
                        .isEmpty()

                    expectThat(store.load(entity = identifier).toList())
                        .isEqualTo(listOf(provisioned))
                }
            }
        }

        test(name = "Failing to prepare an action should not accept it or schedule a timeout") {
            runTest {
                val store = FakeEventStore(initial = listOf(provisioned))
                val processor = RecordingActionEventProcessor()

                val executor = actionExecutor(
                    store = store,
                    processor = processor,
                    timeout = timeout,
                    prepare = {
                        throw IllegalStateException("Preparation failed.")
                    },
                )

                expectThrows<IllegalStateException> { executor.invoke(action) }
                    .hasMessage("Preparation failed.")

                runCurrent()
                advanceTimeBy(timeout)
                runCurrent()

                expectThat(store.load(entity = identifier).toList())
                    .isEqualTo(listOf(provisioned))

                expectThat(processor.processed)
                    .isEmpty()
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

                val preparer = EntityActionPreparer {
                    EntityActionPreparer.Result.Prepared(execution = { })
                }

                val executor = ExecuteEntityActionImpl(
                    preparer = preparer,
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

private class FakeEntityActionPreparer : EntityActionPreparer {
    val prepared = mutableListOf<Entity.Action>()
    val executed = mutableListOf<EntityActionAccepted>()

    override fun prepare(action: Entity.Action): EntityActionPreparer.Result {
        prepared += action

        return EntityActionPreparer.Result.Prepared(
            execution = { accepted ->
                executed += accepted
            },
        )
    }
}
