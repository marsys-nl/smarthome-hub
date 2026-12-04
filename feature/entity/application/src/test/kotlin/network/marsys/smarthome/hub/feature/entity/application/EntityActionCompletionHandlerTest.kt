package network.marsys.smarthome.hub.feature.entity.application

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityActionCompletionHandler
import network.marsys.smarthome.hub.feature.entity.domain.EntityActionDecision
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
val EntityActionCompletionHandlerTest by testSuite(
    name = "Entity action completion handler tests",
) {
    val identifier = EntityIdentifier("light.living-room")
    val occurredAt = Instant.parse("2026-01-01T12:00:00Z")

    val clock = object : Clock {
        override fun now(): Instant = occurredAt + 30.seconds
    }

    val accepted = EntityActionAccepted(
        action = Brightness.SetBrightness(
            entity = identifier,
            brightness = 76.percent,
        ),
        occurredAt = occurredAt,
    )

    val decision = EntityActionDecision.Accepted(
        accepted = accepted,
    )

    val capabilities = Brightness(current = 76.percent)

    testSuite(
        name = "Configuration",
    ) {
        listOf(
            Duration.ZERO,
            (-1).seconds,
            Duration.INFINITE,
        ).forEach { timeout ->
            test(name = "Timeout of $timeout should be rejected") {
                runTest {
                    expectThrows<IllegalArgumentException> {
                        EntityActionCompletionHandler(
                            scope = backgroundScope,
                            clock = clock,
                            timeout = timeout,
                        )
                    }.hasMessage(
                        "The action timeout must be positive and finite.",
                    )
                }
            }
        }
    }

    testSuite(
        name = "Registration and dispatching",
    ) {
        test(name = "An action should not be completed before dispatching") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt,
                    ),
                ).isEmpty()
            }
        }

        test(name = "An unregistered action cannot be dispatched") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt,
                    ),
                ).isEmpty()
            }
        }

        test(name = "Dispatching an action again should not change its dispatch timestamp") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}

                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt + 5.seconds,
                )

                val observedAt = occurredAt + 2.seconds

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = observedAt,
                    ),
                ).containsExactly(
                    EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = observedAt,
                    ),
                )
            }
        }
    }

    testSuite(
        name = "Verification",
    ) {
        test(name = "A matching observation should result in action completion") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}
                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                val observedAt = occurredAt + 1.seconds

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(
                            OnOff(current = true),
                            capabilities,
                        ),
                        receivedAt = observedAt,
                    ),
                ).isEqualTo(
                    listOf(
                        EntityActionCompleted(
                            accepted = accepted,
                            occurredAt = observedAt,
                        ),
                    ),
                )
            }
        }

        test(name = "An observation at the dispatch timestamp should be accepted") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}
                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt,
                    ),
                ).isEqualTo(
                    listOf(
                        EntityActionCompleted(
                            accepted = accepted,
                            occurredAt = occurredAt,
                        ),
                    ),
                )
            }
        }

        test(name = "An observation for another entity should be ignored") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}
                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                expectThat(
                    handler.verify(
                        identifier = EntityIdentifier("light.kitchen"),
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt + 1.seconds,
                    ),
                ).isEmpty()
            }
        }

        test(name = "An observation predating dispatch should be ignored") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}
                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt + 2.seconds,
                )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt + 1.seconds,
                    ),
                ).isEmpty()
            }
        }

        test(name = "Non-matching observations should not complete an action") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}
                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(
                            OnOff(current = true),
                            Brightness(current = 75.percent),
                        ),
                        receivedAt = occurredAt + 1.seconds,
                    ),
                ).isEmpty()
            }
        }

        test(name = "Empty observations should not complete an action") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.register(decision = decision) {}
                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = emptyList(),
                        receivedAt = occurredAt + 1.seconds,
                    ),
                ).isEmpty()
            }
        }
    }

    testSuite(
        name = "Timeouts",
    ) {
        test(name = "A registered action should fail after the configured timeout") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                runCurrent()

                advanceTimeBy(14_999.milliseconds)
                runCurrent()

                expectThat(failed).isEmpty()

                advanceTimeBy(1.milliseconds)
                runCurrent()

                expectThat(failed)
                    .containsExactly(
                        EntityActionFailed(
                            accepted = accepted,
                            occurredAt = clock.now(),
                        ),
                    )
            }
        }

        test(name = "Dispatching an action should preserve its original timeout") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                runCurrent()
                advanceTimeBy(5_000.milliseconds)

                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt + 5.seconds,
                )

                advanceTimeBy(9_999.milliseconds)
                runCurrent()

                expectThat(failed).isEmpty()

                advanceTimeBy(1.milliseconds)
                runCurrent()

                expectThat(failed)
                    .containsExactly(
                        EntityActionFailed(
                            accepted = accepted,
                            occurredAt = clock.now(),
                        ),
                    )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = clock.now(),
                    ),
                ).isEmpty()
            }
        }

        test(name = "Finishing a timed out action should not cancel its timeout callback") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) { event ->
                    handler.finish(event = event)

                    delay(1.seconds)

                    failed.add(event)
                }

                runCurrent()
                advanceTimeBy(15_000.milliseconds)
                runCurrent()

                expectThat(failed).isEmpty()

                advanceTimeBy(1_000.milliseconds)
                runCurrent()

                expectThat(failed)
                    .containsExactly(
                        EntityActionFailed(
                            accepted = accepted,
                            occurredAt = clock.now(),
                        ),
                    )
            }
        }
    }

    testSuite(
        name = "Finishing actions",
    ) {
        val finishedEvents = listOf(
            EntityActionCompleted(
                accepted = accepted,
                occurredAt = occurredAt + 5.seconds,
            ),
            EntityActionFailed(
                accepted = accepted,
                occurredAt = occurredAt + 5.seconds,
            ),
            EntityActionSuperseded(
                accepted = accepted,
                occurredAt = occurredAt + 5.seconds,
            ),
        )

        finishedEvents.forEach { event ->
            test(name = "${event::class.simpleName} should remove the action and cancel its timeout") {
                runTest {
                    val handler = EntityActionCompletionHandler(
                        scope = backgroundScope,
                        clock = clock,
                    )

                    val failed = mutableListOf<EntityActionFailed>()

                    handler.register(decision = decision) {
                        failed.add(it)
                    }

                    handler.dispatched(
                        accepted = accepted,
                        dispatchedAt = occurredAt,
                    )

                    runCurrent()
                    advanceTimeBy(5_000.milliseconds)

                    handler.finish(event = event)

                    expectThat(
                        handler.verify(
                            identifier = identifier,
                            capabilities = listOf(capabilities),
                            receivedAt = occurredAt + 6.seconds,
                        ),
                    ).isEmpty()

                    advanceTimeBy(15_000.milliseconds)
                    runCurrent()

                    expectThat(failed).isEmpty()
                }
            }
        }

        test(name = "Finishing an unregistered action should have no effect") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                handler.finish(
                    event = EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = occurredAt,
                    ),
                )

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt,
                    ),
                ).isEmpty()
            }
        }

        test(name = "Registering a replacement should remove the superseded action and cancel its timeout") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                handler.dispatched(
                    accepted = accepted,
                    dispatchedAt = occurredAt,
                )

                runCurrent()
                advanceTimeBy(5_000.milliseconds)

                val replacement = EntityActionAccepted(
                    action = Brightness.SetBrightness(
                        entity = identifier,
                        brightness = 80.percent,
                    ),
                    occurredAt = occurredAt + 5.seconds,
                )

                handler.register(
                    decision = EntityActionDecision.Accepted(
                        accepted = replacement,
                        superseded = listOf(
                            EntityActionSuperseded(
                                accepted = accepted,
                                occurredAt = replacement.occurredAt,
                            ),
                        ),
                    ),
                ) {
                    failed.add(it)
                }

                handler.dispatched(
                    accepted = replacement,
                    dispatchedAt = replacement.occurredAt,
                )

                runCurrent()

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = occurredAt + 6.seconds,
                    ),
                ).isEmpty()

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(
                            Brightness(current = 80.percent),
                        ),
                        receivedAt = occurredAt + 6.seconds,
                    ),
                ).isEqualTo(
                    listOf(
                        EntityActionCompleted(
                            accepted = replacement,
                            occurredAt = occurredAt + 6.seconds,
                        ),
                    ),
                )

                advanceTimeBy(10_000.milliseconds)
                runCurrent()

                expectThat(failed).isEmpty()

                advanceTimeBy(5_000.milliseconds)
                runCurrent()

                expectThat(failed.map { it.accepted })
                    .isEqualTo(listOf(replacement))
            }
        }
    }

    test(name = "An outdated timeout should not remove a replacement registration") {
        runTest {
            val handler = EntityActionCompletionHandler(
                scope = backgroundScope,
                clock = clock,
            )

            val originalFailures = mutableListOf<EntityActionFailed>()
            val replacementFailures = mutableListOf<EntityActionFailed>()

            handler.register(decision = decision) {
                originalFailures.add(it)
            }

            runCurrent()
            advanceTimeBy(5_000.milliseconds)

            handler.register(decision = decision) {
                replacementFailures.add(it)
            }

            runCurrent()

            advanceTimeBy(10_000.milliseconds)
            runCurrent()

            expectThat(originalFailures).isEmpty()
            expectThat(replacementFailures).isEmpty()

            handler.dispatched(
                accepted = accepted,
                dispatchedAt = occurredAt + 15.seconds,
            )

            expectThat(
                handler.verify(
                    identifier = identifier,
                    capabilities = listOf(capabilities),
                    receivedAt = occurredAt + 16.seconds,
                ),
            ).isEqualTo(
                listOf(
                    EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = occurredAt + 16.seconds,
                    ),
                ),
            )

            advanceTimeBy(5_000.milliseconds)
            runCurrent()

            expectThat(originalFailures).isEmpty()
            expectThat(replacementFailures.map { it.accepted })
                .isEqualTo(listOf(accepted))
        }
    }

    test(name = "A timeout should be ignored when the action has already been finished") {
        runTest {
            lateinit var handler: EntityActionCompletionHandler

            val failed = mutableListOf<EntityActionFailed>()

            val completed = EntityActionCompleted(
                accepted = accepted,
                occurredAt = occurredAt + 15.seconds,
            )

            val clock = object : Clock {
                override fun now(): Instant {
                    handler.finish(event = completed)

                    return completed.occurredAt
                }
            }

            handler = EntityActionCompletionHandler(
                scope = backgroundScope,
                clock = clock,
            )

            handler.register(decision = decision) {
                failed.add(it)
            }

            handler.dispatched(
                accepted = accepted,
                dispatchedAt = occurredAt,
            )

            runCurrent()

            advanceTimeBy(15_000.milliseconds)
            runCurrent()

            expectThat(failed).isEmpty()

            expectThat(
                handler.verify(
                    identifier = identifier,
                    capabilities = listOf(capabilities),
                    receivedAt = completed.occurredAt,
                ),
            ).isEmpty()
        }
    }
}
