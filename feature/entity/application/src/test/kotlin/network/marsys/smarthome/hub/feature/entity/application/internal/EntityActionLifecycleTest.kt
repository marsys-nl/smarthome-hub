package network.marsys.smarthome.hub.feature.entity.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.hasSize
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEventStore
import network.marsys.smarthome.hub.feature.entity.application.helper.RecordingEntityUpdatePublisher
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.action.PendingAction
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
val EntityActionLifecycleTest by testSuite(
    name = "Entity action lifecycle tests",
) {
    test(name = "An action timeout should elapse while the action is still being dispatched") {
        runTest {
            val dispatched = CompletableDeferred<EntityActionAccepted>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = { accepted ->
                    dispatched.complete(accepted)
                    awaitCancellation()
                },
            )

            val execution = launch {
                fixture.executor.invoke(action = fixture.action)
            }

            try {
                runCurrent()

                val accepted = dispatched.await()

                expectThat(fixture.pending())
                    .containsExactly(
                        PendingAction(
                            action = accepted.action,
                            acceptedAt = accepted.occurredAt,
                        ),
                    )

                expectThat(fixture.processed)
                    .isEmpty()

                advanceTimeBy(fixture.timeout)
                runCurrent()

                expectThat(execution.isActive)
                    .isEqualTo(true)

                expectThat(fixture.processed)
                    .single()
                    .isA<EntityActionFailed>()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)

                expectThat(fixture.history().filterIsInstance<EntityActionFailed>())
                    .single()
                    .get(EntityActionFailed::accepted)
                    .isEqualTo(accepted)

                expectThat(fixture.pending())
                    .isEmpty()
            } finally {
                execution.cancelAndJoin()
            }
        }
    }

    test(name = "Cancelling action execution should not cancel its dispatch or scheduled timeout") {
        runTest {
            val dispatched = CompletableDeferred<EntityActionAccepted>()
            val release = CompletableDeferred<Unit>()
            val finished = CompletableDeferred<Unit>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = { accepted ->
                    dispatched.complete(accepted)

                    release.await()

                    finished.complete(Unit)
                },
            )

            val execution = launch {
                fixture.executor.invoke(action = fixture.action)
            }

            runCurrent()

            val accepted = dispatched.await()

            execution.cancelAndJoin()

            expectThat(fixture.processed)
                .isEmpty()

            expectThat(fixture.pending())
                .single()

            expectThat(finished.isCompleted)
                .isEqualTo(false)

            release.complete(Unit)

            runCurrent()

            expectThat(finished.isCompleted)
                .isEqualTo(true)

            expectThat(fixture.processed)
                .isEmpty()

            expectThat(fixture.pending())
                .single()

            advanceTimeBy(fixture.timeout)
            runCurrent()

            expectThat(fixture.processed)
                .single()
                .isA<EntityActionFailed>()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)

            expectThat(fixture.history().filterIsInstance<EntityActionFailed>())
                .single()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)

            expectThat(fixture.pending())
                .isEmpty()
        }
    }

    test(name = "Failing to dispatch an accepted action should not prevent its timeout") {
        runTest {
            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = {
                    throw IllegalStateException("Dispatch failed.")
                },
            )

            expectThrows<IllegalStateException> { fixture.executor.invoke(action = fixture.action) }
                .hasMessage("Dispatch failed.")

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()
                .single()

            expectThat(fixture.pending())
                .single()

            expectThat(fixture.processed)
                .isEmpty()

            runCurrent()
            advanceTimeBy(fixture.timeout)
            runCurrent()

            expectThat(fixture.processed)
                .single()
                .isA<EntityActionFailed>()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)

            expectThat(fixture.history().filterIsInstance<EntityActionFailed>())
                .single()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)

            expectThat(fixture.pending())
                .isEmpty()
        }
    }

    test(name = "An action should be accepted again after its timeout has elapsed") {
        runTest {
            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
            )

            expectThat(fixture.executor.invoke(action = fixture.action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()
                .single()

            expectThat(fixture.pending())
                .single()

            runCurrent()
            advanceTimeBy(fixture.timeout)
            runCurrent()

            expectThat(fixture.history().filterIsInstance<EntityActionFailed>())
                .single()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)

            expectThat(fixture.pending())
                .isEmpty()

            expectThat(fixture.executor.invoke(action = fixture.action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            val acceptedEvents = fixture.history()
                .filterIsInstance<EntityActionAccepted>()

            expectThat(acceptedEvents)
                .hasSize(2)

            val replacement = acceptedEvents.last()

            expectThat(fixture.pending())
                .containsExactly(
                    PendingAction(
                        action = replacement.action,
                        acceptedAt = replacement.occurredAt,
                    ),
                )

            expectThat(fixture.processed)
                .single()
                .isA<EntityActionFailed>()
                .get(EntityActionFailed::accepted)
                .isEqualTo(accepted)
        }
    }

    test(name = "An unclaimed action should not produce a subsequent timeout event") {
        runTest {
            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                responsible = false,
            )

            expectThat(fixture.executor.invoke(action = fixture.action))
                .isEqualTo(ExecuteEntityAction.Result.NotFound)

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()
                .single()

            val failed = fixture.history()
                .filterIsInstance<EntityActionFailed>()
                .single()

            expectThat(failed.accepted)
                .isEqualTo(accepted)

            expectThat(fixture.pending())
                .isEmpty()

            expectThat(fixture.processed)
                .containsExactly(failed)

            runCurrent()
            advanceTimeBy(fixture.timeout)
            runCurrent()

            expectThat(fixture.processed)
                .containsExactly(failed)

            expectThat(fixture.history().filterIsInstance<EntityActionFailed>())
                .containsExactly(failed)

            expectThat(fixture.pending())
                .isEmpty()
        }
    }

    listOf(false, true).forEach { duringDispatch ->
        test(name = "Completing an action should cancel its scheduled timeout (duringDispatch=$duringDispatch)") {
            runTest {
                val started = CompletableDeferred<EntityActionAccepted>()
                val release = CompletableDeferred<Unit>()

                val fixture = EntityActionLifecycleFixture(
                    scope = backgroundScope,
                    dispatch = { accepted ->
                        started.complete(accepted)

                        release.await()
                    },
                )

                val execution = async {
                    fixture.executor.invoke(action = fixture.action)
                }

                try {
                    runCurrent()

                    val accepted = started.await()

                    if (!duringDispatch) {
                        release.complete(Unit)

                        expectThat(execution.await())
                            .isEqualTo(ExecuteEntityAction.Result.Accepted)
                    } else {
                        expectThat(execution.isActive)
                            .isEqualTo(true)
                    }

                    val observedAt = fixture.clock.now()
                    val observed = OnOff(current = true)

                    val updated = CapabilityUpdated(
                        identifier = fixture.identifier,
                        capability = observed,
                        occurredAt = observedAt,
                    )

                    expectThat(fixture.recordingProcessor.invoke(event = updated))
                        .isEqualTo(ProcessEntityEvent.Result.Accepted)

                    expectThat(fixture.pending())
                        .single()

                    val completed = EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = observedAt,
                    )

                    val completions = fixture.completionHandler.verify(
                        identifier = fixture.identifier,
                        capabilities = listOf(observed),
                        receivedAt = observedAt,
                    )

                    expectThat(completions)
                        .containsExactly(completed)

                    expectThat(
                        fixture.recordingProcessor.invoke(
                            event = completions.single(),
                        ),
                    ).isEqualTo(ProcessEntityEvent.Result.Accepted)

                    expectThat(fixture.pending())
                        .isEmpty()

                    if (duringDispatch) {
                        expectThat(execution.isActive)
                            .isEqualTo(true)

                        release.complete(Unit)

                        expectThat(execution.await())
                            .isEqualTo(ExecuteEntityAction.Result.Accepted)
                    }

                    expectThat(
                        fixture.completionHandler.verify(
                            identifier = fixture.identifier,
                            capabilities = listOf(observed),
                            receivedAt = fixture.clock.now(),
                        ),
                    ).isEmpty()

                    advanceTimeBy(fixture.timeout)
                    runCurrent()

                    expectThat(fixture.processed)
                        .containsExactly(updated, completed)

                    expectThat(fixture.history())
                        .containsExactly(
                            fixture.provisioned,
                            fixture.discovered,
                            accepted,
                            updated,
                            completed,
                        )

                    expectThat(fixture.publisher.updates.map { it.first })
                        .containsExactly(updated, completed)
                } finally {
                    execution.cancelAndJoin()
                }
            }
        }
    }

    test(name = "A superseded waiting action should not be dispatched") {
        runTest {
            val release = CompletableDeferred<Unit>()
            val dispatched = mutableListOf<Entity.Action>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = { accepted ->
                    dispatched.add(accepted.action)

                    if (dispatched.size == 1) {
                        release.await()
                    }
                },
            )

            val original = Brightness.SetBrightness(
                entity = fixture.identifier,
                brightness = 80.percent,
            )

            val replacement = Brightness.SetBrightness(
                entity = fixture.identifier,
                brightness = 70.percent,
            )

            val first = async {
                fixture.executor.invoke(action = fixture.action)
            }

            runCurrent()

            val second = async {
                fixture.executor.invoke(action = original)
            }

            runCurrent()

            val third = async {
                fixture.executor.invoke(action = replacement)
            }

            runCurrent()

            expectThat(dispatched)
                .containsExactly(fixture.action)

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()

            expectThat(accepted.map { it.action })
                .containsExactly(
                    fixture.action,
                    original,
                    replacement,
                )

            expectThat(
                fixture.history()
                    .filterIsInstance<EntityActionSuperseded>(),
            ).single()
                .get(EntityActionSuperseded::accepted)
                .isEqualTo(accepted[1])

            expectThat(fixture.pending().map { it.action }.toSet())
                .isEqualTo(
                    setOf(fixture.action, replacement),
                )

            release.complete(Unit)

            runCurrent()

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(third.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(dispatched)
                .containsExactly(
                    fixture.action,
                    replacement,
                )

            expectThat(fixture.pending().map { it.action }.toSet())
                .isEqualTo(
                    setOf(fixture.action, replacement),
                )

            expectThat(fixture.processed)
                .isEmpty()
        }
    }

    test(name = "Superseding a running action should preserve its dispatch and the scheduling order") {
        runTest {
            val release = CompletableDeferred<Unit>()

            val started = mutableListOf<Entity.Action>()
            val finished = mutableListOf<Entity.Action>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = { accepted ->
                    started.add(accepted.action)

                    if (started.size == 1) {
                        release.await()
                    }

                    finished.add(accepted.action)
                },
            )

            val original = Brightness.SetBrightness(
                entity = fixture.identifier,
                brightness = 80.percent,
            )

            val replacement = Brightness.SetBrightness(
                entity = fixture.identifier,
                brightness = 70.percent,
            )

            val first = async {
                fixture.executor.invoke(action = original)
            }

            runCurrent()

            val second = async {
                fixture.executor.invoke(action = fixture.action)
            }

            runCurrent()

            val third = async {
                fixture.executor.invoke(action = replacement)
            }

            runCurrent()

            expectThat(started)
                .containsExactly(original)

            expectThat(finished)
                .isEmpty()

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()

            expectThat(accepted.map { it.action })
                .containsExactly(
                    original,
                    fixture.action,
                    replacement,
                )

            expectThat(
                fixture.history()
                    .filterIsInstance<EntityActionSuperseded>(),
            ).single()
                .get(EntityActionSuperseded::accepted)
                .isEqualTo(accepted.first())

            expectThat(fixture.pending().map { it.action }.toSet())
                .isEqualTo(
                    setOf(fixture.action, replacement),
                )

            expectThat(first.isActive)
                .isEqualTo(true)

            release.complete(Unit)

            runCurrent()

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(third.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(started)
                .containsExactly(
                    original,
                    fixture.action,
                    replacement,
                )

            expectThat(finished)
                .containsExactly(
                    original,
                    fixture.action,
                    replacement,
                )

            expectThat(fixture.pending().map { it.action }.toSet())
                .isEqualTo(
                    setOf(fixture.action, replacement),
                )

            expectThat(fixture.processed)
                .isEmpty()
        }
    }

    test(name = "An action that times out while waiting should not be dispatched") {
        runTest {
            val release = CompletableDeferred<Unit>()
            val dispatched = mutableListOf<Entity.Action>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = { accepted ->
                    dispatched.add(accepted.action)

                    if (dispatched.size == 1) {
                        release.await()
                    }
                },
            )

            val brightness = Brightness.SetBrightness(
                entity = fixture.identifier,
                brightness = 80.percent,
            )

            val first = async {
                fixture.executor.invoke(action = fixture.action)
            }

            runCurrent()

            advanceTimeBy(1.seconds)

            val second = async {
                fixture.executor.invoke(action = brightness)
            }

            runCurrent()

            expectThat(dispatched)
                .containsExactly(fixture.action)

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()

            expectThat(accepted.map { it.action })
                .containsExactly(
                    fixture.action,
                    brightness,
                )

            expectThat(fixture.pending())
                .hasSize(2)

            advanceTimeBy(fixture.timeout)
            runCurrent()

            expectThat(
                fixture.history()
                    .filterIsInstance<EntityActionFailed>()
                    .map { it.accepted },
            ).containsExactly(accepted)

            expectThat(fixture.pending())
                .isEmpty()

            expectThat(first.isActive)
                .isEqualTo(true)

            expectThat(second.isActive)
                .isEqualTo(true)

            release.complete(Unit)

            runCurrent()

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(dispatched)
                .containsExactly(fixture.action)

            expectThat(fixture.pending())
                .isEmpty()

            expectThat(fixture.processed)
                .hasSize(2)

            expectThat(
                fixture.history()
                    .filterIsInstance<EntityActionFailed>(),
            ).hasSize(2)
        }
    }

    test(name = "A running dispatch should not prevent actions for another entity from being executed") {
        runTest {
            val release = CompletableDeferred<Unit>()

            val otherIdentifier = EntityIdentifier("light.living-room")
            val dispatched = mutableListOf<EntityIdentifier>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatch = { accepted ->
                    dispatched.add(accepted.identifier)

                    if (accepted.identifier != otherIdentifier) {
                        release.await()
                    }
                },
            )

            fixture.store.append(
                EntityProvisioned(
                    identifier = otherIdentifier,
                    type = Light,
                    naming = Light.naming(),
                ),
                EntityDiscovered(
                    identifier = otherIdentifier,
                    state = Light.State.Known(
                        onOff = required(OnOff(current = false)),
                        brightness = optional(null),
                    ),
                ),
            )

            val first = async {
                fixture.executor.invoke(action = fixture.action)
            }

            runCurrent()

            val other = async {
                fixture.executor.invoke(
                    action = OnOff.Toggle.On(
                        entity = otherIdentifier,
                    ),
                )
            }

            runCurrent()

            expectThat(other.isCompleted)
                .isEqualTo(true)

            expectThat(other.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(first.isActive)
                .isEqualTo(true)

            expectThat(dispatched)
                .containsExactly(
                    fixture.identifier,
                    otherIdentifier,
                )

            release.complete(Unit)

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(fixture.processed)
                .isEmpty()
        }
    }
}

private class EntityActionLifecycleFixture(
    scope: CoroutineScope,
    responsible: Boolean = true,
    dispatch: suspend (EntityActionAccepted) -> Unit = {},
    val timeout: Duration = 5.seconds,
) {
    private val applicationScope = CoroutineScope(
        scope.coroutineContext +
            SupervisorJob(scope.coroutineContext[Job]),
    )

    val identifier = EntityIdentifier("light.kitchen")

    val action = OnOff.Toggle.On(
        entity = identifier,
    )

    val provisioned = EntityProvisioned(
        identifier = identifier,
        type = Light,
        naming = Light.naming(),
    )

    val discovered = EntityDiscovered(
        identifier = identifier,
        state = Light.State.Known(
            onOff = required(OnOff(current = false)),
            brightness = optional(Brightness(current = 50.percent)),
        ),
    )

    val store = FakeEventStore(
        initial = listOf(provisioned, discovered),
    )

    val publisher = RecordingEntityUpdatePublisher()

    val clock = Clock.System

    private val synchronization = EntitySynchronization()

    val completionHandler = EntityActionCompletionHandler(
        scope = applicationScope,
        clock = clock,
        synchronization = synchronization,
        timeout = timeout,
    )

    val processed = mutableListOf<Event>()

    private val processor = EntityEventProcessor(
        store = store,
        publisher = publisher,
        synchronization = synchronization,
        finisher = completionHandler,
    )

    val recordingProcessor = ProcessEntityEvent { event ->
        processed.add(event)
        processor.invoke(event = event)
    }

    private val dispatcher = EntityActionDispatcher { accepted ->
        if (responsible) {
            completionHandler.dispatch(accepted = accepted) {
                dispatch.invoke(accepted)
            }

            EntityActionDispatcher.Result.Claimed(count = 1)
        } else {
            EntityActionDispatcher.Result.Unclaimed
        }
    }

    private val coordinator = EntityActionDispatchCoordinator(
        scope = applicationScope,
    )

    val executor = ExecuteEntityActionImpl(
        dispatcher = dispatcher,
        processor = recordingProcessor,
        store = store,
        synchronization = synchronization,
        registerer = completionHandler,
        coordinator = coordinator,
        clock = clock,
    )

    suspend fun history() =
        store.load(entity = identifier)

    suspend fun pending() =
        EntityAggregate(history = history()).pending
}
