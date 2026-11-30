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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEntityEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.helper.FixedClock
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val EntityActionTimeoutSchedulerTest by testSuite(
    name = "Entity action timeout scheduler tests",
) {
    val timeout = 15.seconds

    val instant = Instant.parse("2026-01-01T12:00:00Z")

    val accepted = EntityActionAccepted(
        action = OnOff.Toggle.On(
            entity = EntityIdentifier("light.kitchen"),
        ),
        occurredAt = instant,
    )

    test(name = "Scheduling an action timeout should not immediately process an event") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant),
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "An action timeout should not process an event before the timeout has elapsed") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant),
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()
            advanceTimeBy(timeout - 1.milliseconds)
            runCurrent()

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "An action timeout should process a failed event when the timeout has elapsed") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant + timeout),
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()
            advanceTimeBy(timeout)
            runCurrent()

            expectThat(processor.processed)
                .containsExactly(
                    EntityActionFailed(
                        accepted = accepted,
                        occurredAt = instant + timeout,
                    ),
                )
        }
    }

    test(name = "An action timeout should preserve the original accepted event") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant + timeout),
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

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

    test(name = "An action timeout should use the current clock value when processing the failed event") {
        runTest {
            val processor = FakeEntityEventProcessor()
            val clock = FixedClock(instant)

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = clock,
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()

            val failedAt = instant + 20.seconds
            clock.instant = failedAt

            advanceTimeBy(timeout)
            runCurrent()

            expectThat(processor.processed.single())
                .isA<EntityActionFailed>()
                .get(EntityActionFailed::occurredAt)
                .isEqualTo(failedAt)
        }
    }

    test(name = "An action timeout should only process a failed event once") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant + timeout),
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()
            advanceTimeBy(timeout * 3)
            runCurrent()

            expectThat(processor.processed.size)
                .isEqualTo(1)
        }
    }

    test(name = "Scheduling multiple action timeouts should process each timeout independently") {
        runTest {
            val processor = FakeEntityEventProcessor()
            val clock = FixedClock(instant)

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = clock,
                timeout = timeout,
            )

            val second = accepted.copy(
                action = OnOff.Toggle.On(
                    entity = EntityIdentifier("light.living-room"),
                ),
                occurredAt = instant + 5.seconds,
            )

            scheduler.schedule(accepted = accepted)
            runCurrent()

            advanceTimeBy(5.seconds)

            scheduler.schedule(accepted = second)
            runCurrent()

            clock.instant = instant + 15.seconds

            advanceTimeBy(10.seconds)
            runCurrent()

            val firstFailed = EntityActionFailed(
                accepted = accepted,
                occurredAt = instant + 15.seconds,
            )

            expectThat(processor.processed)
                .containsExactly(firstFailed)

            clock.instant = instant + 20.seconds

            advanceTimeBy(5.seconds)
            runCurrent()

            expectThat(processor.processed)
                .containsExactly(
                    firstFailed,
                    EntityActionFailed(
                        accepted = second,
                        occurredAt = instant + 20.seconds,
                    ),
                )
        }
    }

    test(name = "Cancelling the calling coroutine should not cancel a scheduled action timeout") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant + timeout),
                timeout = timeout,
            )

            val caller = launch {
                scheduler.schedule(accepted = accepted)

                awaitCancellation()
            }

            runCurrent()

            caller.cancelAndJoin()

            advanceTimeBy(timeout)
            runCurrent()

            expectThat(processor.processed)
                .containsExactly(
                    EntityActionFailed(
                        accepted = accepted,
                        occurredAt = instant + timeout,
                    ),
                )
        }
    }

    test(name = "Cancelling the scheduler scope should cancel scheduled action timeouts") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant + timeout),
                timeout = timeout,
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()
            advanceTimeBy(5.seconds)

            backgroundScope.cancel()

            advanceTimeBy(timeout)
            runCurrent()

            expectThat(processor.processed)
                .isEmpty()
        }
    }

    test(name = "An action timeout should use the default timeout when none is specified") {
        runTest {
            val processor = FakeEntityEventProcessor()

            val scheduler = EntityActionTimeoutScheduler(
                processor = processor,
                scope = backgroundScope,
                clock = FixedClock(instant + 15.seconds),
            )

            scheduler.schedule(accepted = accepted)

            runCurrent()
            advanceTimeBy(15.seconds - 1.milliseconds)
            runCurrent()

            expectThat(processor.processed)
                .isEmpty()

            advanceTimeBy(1.milliseconds)
            runCurrent()

            expectThat(processor.processed)
                .containsExactly(
                    EntityActionFailed(
                        accepted = accepted,
                        occurredAt = instant + 15.seconds,
                    ),
                )
        }
    }

    listOf(
        Duration.ZERO,
        Duration.ZERO - 1.seconds,
        Duration.INFINITE,
        -Duration.INFINITE,
    ).forEach { invalidTimeout ->
        test(name = "Creating a scheduler with timeout $invalidTimeout should throw an exception") {
            runTest {
                expectThrows<IllegalArgumentException> {
                    EntityActionTimeoutScheduler(
                        processor = FakeEntityEventProcessor(),
                        scope = backgroundScope,
                        clock = FixedClock(instant),
                        timeout = invalidTimeout,
                    )
                }.hasMessage(
                    "The action timeout must be positive and finite.",
                )
            }
        }
    }
}
