package network.marsys.smarthome.hub.feature.entity.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ExecuteEntityAction

@OptIn(ExperimentalCoroutinesApi::class)
val EntityActionDispatchCoordinatorTest by testSuite(
    name = "Entity action dispatch coordinator tests",
) {
    val identifier = EntityIdentifier("light.living-room")
    val otherIdentifier = EntityIdentifier("light.kitchen")

    test(name = "Scheduling a dispatch should execute it independently of awaiting its result") {
        runTest {
            val coordinator = EntityActionDispatchCoordinator(
                scope = backgroundScope,
            )

            val executed = mutableListOf<EntityIdentifier>()

            val scheduled = coordinator.schedule(entity = identifier) {
                executed.add(identifier)

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            expectThat(executed)
                .containsExactly(identifier)

            expectThat(scheduled.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(executed)
                .containsExactly(identifier)
        }
    }
    test(name = "Dispatches for the same entity should execute in scheduling order") {
        runTest {
            val coordinator = EntityActionDispatchCoordinator(
                scope = backgroundScope,
            )

            val release = CompletableDeferred<Unit>()
            val operations = mutableListOf<String>()

            val first = coordinator.schedule(entity = identifier) {
                operations.add("First started")

                release.await()

                operations.add("First finished")

                ExecuteEntityAction.Result.Accepted
            }

            val second = coordinator.schedule(entity = identifier) {
                operations.add("Second executed")

                ExecuteEntityAction.Result.Accepted
            }

            val third = coordinator.schedule(entity = identifier) {
                operations.add("Third executed")

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            expectThat(operations)
                .containsExactly("First started")

            release.complete(Unit)

            runCurrent()

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "First finished",
                    "Second executed",
                    "Third executed",
                )

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(third.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)
        }
    }

    test(name = "Dispatches for different entities should execute independently") {
        runTest {
            val coordinator = EntityActionDispatchCoordinator(
                scope = backgroundScope,
            )

            val release = CompletableDeferred<Unit>()
            val operations = mutableListOf<String>()

            val first = coordinator.schedule(entity = identifier) {
                operations.add("First started")

                release.await()

                operations.add("First finished")

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            val second = coordinator.schedule(entity = otherIdentifier) {
                operations.add("Second executed")

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "Second executed",
                )

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            release.complete(Unit)

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "Second executed",
                    "First finished",
                )
        }
    }

    test(name = "Completing a dispatch should preserve the registration of its successor") {
        runTest {
            val coordinator = EntityActionDispatchCoordinator(
                scope = backgroundScope,
            )

            val releaseFirst = CompletableDeferred<Unit>()
            val releaseSecond = CompletableDeferred<Unit>()

            val operations = mutableListOf<String>()

            val first = coordinator.schedule(entity = identifier) {
                operations.add("First started")

                releaseFirst.await()

                operations.add("First finished")

                ExecuteEntityAction.Result.Accepted
            }

            val second = coordinator.schedule(entity = identifier) {
                operations.add("Second started")

                releaseSecond.await()

                operations.add("Second finished")

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            expectThat(operations)
                .containsExactly("First started")

            releaseFirst.complete(Unit)

            runCurrent()

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "First finished",
                    "Second started",
                )

            val third = coordinator.schedule(entity = identifier) {
                operations.add("Third executed")

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "First finished",
                    "Second started",
                )

            releaseSecond.complete(Unit)

            runCurrent()

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "First finished",
                    "Second started",
                    "Second finished",
                    "Third executed",
                )

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(third.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)
        }
    }

    test(name = "A failed dispatch should not prevent subsequent dispatches") {
        runTest {
            val scope = CoroutineScope(
                backgroundScope.coroutineContext +
                    SupervisorJob(backgroundScope.coroutineContext[Job]),
            )

            val coordinator = EntityActionDispatchCoordinator(
                scope = scope,
            )

            val release = CompletableDeferred<Unit>()
            val operations = mutableListOf<String>()

            val first = coordinator.schedule(entity = identifier) {
                operations.add("First started")

                release.await()

                operations.add("First failed")

                error("Dispatch failed.")
            }

            val second = coordinator.schedule(entity = identifier) {
                operations.add("Second executed")

                ExecuteEntityAction.Result.Accepted
            }

            runCurrent()

            expectThat(operations)
                .containsExactly("First started")

            release.complete(Unit)

            runCurrent()

            expectThrows<IllegalStateException> { first.await() }
                .hasMessage("Dispatch failed.")

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "First failed",
                    "Second executed",
                )
        }
    }

    test(name = "Cancelling awaiters should not cancel scheduled dispatches") {
        runTest {
            val coordinator = EntityActionDispatchCoordinator(
                scope = backgroundScope,
            )

            val release = CompletableDeferred<Unit>()
            val operations = mutableListOf<String>()

            val first = coordinator.schedule(entity = identifier) {
                operations.add("First started")

                release.await()

                operations.add("First finished")

                ExecuteEntityAction.Result.Accepted
            }

            val second = coordinator.schedule(entity = identifier) {
                operations.add("Second executed")

                ExecuteEntityAction.Result.Accepted
            }

            val firstAwaiter = launch {
                first.await()
            }

            val secondAwaiter = launch {
                second.await()
            }

            runCurrent()

            expectThat(operations)
                .containsExactly("First started")

            firstAwaiter.cancelAndJoin()
            secondAwaiter.cancelAndJoin()

            expectThat(operations)
                .containsExactly("First started")

            release.complete(Unit)

            runCurrent()

            expectThat(operations)
                .containsExactly(
                    "First started",
                    "First finished",
                    "Second executed",
                )

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)
        }
    }

    test(name = "New dispatches should execute after previous dispatches have completed") {
        runTest {
            val coordinator = EntityActionDispatchCoordinator(
                scope = backgroundScope,
            )

            val operations = mutableListOf<String>()

            val first = coordinator.schedule(entity = identifier) {
                operations.add("First executed")

                ExecuteEntityAction.Result.Accepted
            }

            expectThat(first.await())
                .isEqualTo(ExecuteEntityAction.Result.Accepted)

            runCurrent()

            val second = coordinator.schedule(entity = identifier) {
                operations.add("Second executed")

                ExecuteEntityAction.Result.NotFound
            }

            expectThat(second.await())
                .isEqualTo(ExecuteEntityAction.Result.NotFound)

            expectThat(operations)
                .containsExactly(
                    "First executed",
                    "Second executed",
                )
        }
    }
}
