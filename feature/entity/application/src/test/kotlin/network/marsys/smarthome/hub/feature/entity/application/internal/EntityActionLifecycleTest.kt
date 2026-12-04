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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEventStore
import network.marsys.smarthome.hub.feature.entity.application.helper.RecordingEntityUpdatePublisher
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionDispatcher
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.action.PendingAction
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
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
                dispatcher = { accepted ->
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

    test(name = "Cancelling action execution should not cancel its scheduled timeout") {
        runTest {
            val dispatched = CompletableDeferred<EntityActionAccepted>()

            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
                dispatcher = { accepted ->
                    dispatched.complete(accepted)
                    awaitCancellation()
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
                dispatcher = {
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
                dispatcher = {
                    EntityActionDispatcher.Result.Unclaimed
                },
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

    test(name = "Completing an action should cancel its scheduled timeout") {
        runTest {
            val fixture = EntityActionLifecycleFixture(
                scope = backgroundScope,
            )

            expectThat(fixture.executor.invoke(action = fixture.action))
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            val accepted = fixture.history()
                .filterIsInstance<EntityActionAccepted>()
                .single()

            val dispatchedAt = fixture.clock.now()

            fixture.completionHandler.dispatched(
                accepted = accepted,
                dispatchedAt = dispatchedAt,
            )

            runCurrent()
            advanceTimeBy(1.seconds)
            runCurrent()

            val observedAt = dispatchedAt + 1.seconds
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

            expectThat(
                fixture.completionHandler.verify(
                    identifier = fixture.identifier,
                    capabilities = listOf(observed),
                    receivedAt = observedAt,
                ),
            ).containsExactly(completed)

            expectThat(fixture.recordingProcessor.invoke(event = completed))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(fixture.pending())
                .isEmpty()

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
        }
    }
}

private class EntityActionLifecycleFixture(
    scope: CoroutineScope,
    dispatcher: EntityActionDispatcher = EntityActionDispatcher {
        EntityActionDispatcher.Result.Claimed(count = 1)
    },
    val timeout: Duration = 5.seconds,
) {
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
            brightness = optional(null),
        ),
    )

    val store = FakeEventStore(
        initial = listOf(provisioned, discovered),
    )

    val publisher = RecordingEntityUpdatePublisher()

    val clock = Clock.System

    val completionHandler = EntityActionCompletionHandler(
        scope = scope,
        clock = clock,
        timeout = timeout,
    )

    private val synchronization = EntitySynchronization()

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

    val executor = ExecuteEntityActionImpl(
        dispatcher = dispatcher,
        processor = recordingProcessor,
        store = store,
        synchronization = synchronization,
        registerer = completionHandler,
        clock = clock,
    )

    suspend fun history() =
        store.load(entity = identifier)

    suspend fun pending() =
        EntityAggregate(history = history()).pending
}
