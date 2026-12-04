package network.marsys.smarthome.hub.feature.entity.application

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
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
import network.marsys.smarthome.hub.feature.entity.application.internal.EntitySynchronization
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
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
    val dispatchedAt = occurredAt + 30.seconds

    val clock = object : Clock {
        override fun now(): Instant = dispatchedAt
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
                            synchronization = EntitySynchronization(),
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
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = dispatchedAt + 1.seconds,
                    ),
                ).isEmpty()
            }
        }

        test(name = "An unregistered action cannot be dispatched") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("An unregistered action should not be executed.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = dispatchedAt,
                    ),
                ).isEmpty()
            }
        }

        test(name = "Dispatching an action should execute its block once and preserve its dispatch timestamp") {
            runTest {
                var currentTime = dispatchedAt

                val clock = object : Clock {
                    override fun now(): Instant = currentTime
                }

                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                var executions = 0

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        executions++

                        currentTime += 2.seconds
                    },
                ).isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(executions)
                    .isEqualTo(1)

                currentTime += 2.seconds

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("An action should not be dispatched twice.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)

                val observedAt = dispatchedAt + 1.seconds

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

        test(name = "An action that is being dispatched cannot be dispatched again") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        expectThat(
                            handler.dispatch(accepted = accepted) {
                                error("The action is already being dispatched.")
                            },
                        ).isEqualTo(DispatchEntityAction.Result.Skipped)
                    },
                ).isEqualTo(DispatchEntityAction.Result.Dispatched)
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
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(handler.dispatch(accepted = accepted) { })
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

                val observedAt = dispatchedAt + 1.seconds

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
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(handler.dispatch(accepted = accepted) {})
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = dispatchedAt,
                    ),
                ).containsExactly(
                    EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = dispatchedAt,
                    ),
                )
            }
        }

        test(name = "An observation for another entity should be ignored") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(handler.dispatch(accepted = accepted) { })
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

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
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(handler.dispatch(accepted = accepted) { })
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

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
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(handler.dispatch(accepted = accepted) { })
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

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
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(handler.dispatch(accepted = accepted) { })
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = emptyList(),
                        receivedAt = occurredAt + 1.seconds,
                    ),
                ).isEmpty()
            }
        }

        test(name = "An action should be verifiable while it is being dispatched") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                handler.register(decision = decision) {}

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        expectThat(
                            handler.verify(
                                identifier = identifier,
                                capabilities = listOf(capabilities),
                                receivedAt = dispatchedAt - 1.seconds,
                            ),
                        ).isEmpty()

                        expectThat(
                            handler.verify(
                                identifier = identifier,
                                capabilities = listOf(capabilities),
                                receivedAt = dispatchedAt,
                            ),
                        ).containsExactly(
                            EntityActionCompleted(
                                accepted = accepted,
                                occurredAt = dispatchedAt,
                            ),
                        )
                    },
                ).isEqualTo(DispatchEntityAction.Result.Dispatched)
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
                    synchronization = EntitySynchronization(),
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

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("An expired action should not be dispatched.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)
            }
        }

        test(name = "Dispatching an action should preserve its original timeout") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                runCurrent()
                advanceTimeBy(5_000.milliseconds)

                expectThat(handler.dispatch(accepted = accepted) { })
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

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
                    synchronization = EntitySynchronization(),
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

        test(name = "An action timeout should not interrupt an ongoing dispatch") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                runCurrent()

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        advanceTimeBy(15.seconds)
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
                                receivedAt = dispatchedAt,
                            ),
                        ).isEmpty()

                        delay(1.seconds)
                    },
                ).isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = dispatchedAt,
                    ),
                ).isEmpty()

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("An expired action should not be dispatched again.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)

                expectThat(failed)
                    .single()
            }
        }

        test(name = "An exception during dispatching should propagate without cancelling the timeout") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                expectThrows<IllegalStateException> {
                    handler.dispatch(accepted = accepted) {
                        error("Dispatch failed.")
                    }
                }.hasMessage("Dispatch failed.")

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("A claimed action should not be dispatched again.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)

                runCurrent()

                advanceTimeBy(15.seconds)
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
                occurredAt = dispatchedAt + 5.seconds,
            ),
            EntityActionFailed(
                accepted = accepted,
                occurredAt = dispatchedAt + 5.seconds,
            ),
            EntityActionSuperseded(
                accepted = accepted,
                occurredAt = dispatchedAt + 5.seconds,
            ),
        )

        finishedEvents.forEach { event ->
            test(name = "${event::class.simpleName} should remove the action and cancel its timeout") {
                runTest {
                    val handler = EntityActionCompletionHandler(
                        scope = backgroundScope,
                        clock = clock,
                        synchronization = EntitySynchronization(),
                    )

                    val failed = mutableListOf<EntityActionFailed>()

                    handler.register(decision = decision) {
                        failed.add(it)
                    }

                    expectThat(handler.dispatch(accepted = accepted) { })
                        .isEqualTo(DispatchEntityAction.Result.Dispatched)

                    runCurrent()
                    advanceTimeBy(5_000.milliseconds)

                    handler.finish(event = event)

                    expectThat(
                        handler.verify(
                            identifier = identifier,
                            capabilities = listOf(capabilities),
                            receivedAt = dispatchedAt + 6.seconds,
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
                    synchronization = EntitySynchronization(),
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

        listOf(false, true).forEach { dispatched ->
            test(name = "Registering a replacement should remove a superseded action (dispatched=$dispatched)") {
                runTest {
                    var currentTime = dispatchedAt

                    val clock = object : Clock {
                        override fun now(): Instant = currentTime
                    }

                    val handler = EntityActionCompletionHandler(
                        scope = backgroundScope,
                        clock = clock,
                        synchronization = EntitySynchronization(),
                    )

                    val failed = mutableListOf<EntityActionFailed>()

                    handler.register(decision = decision) {
                        failed.add(it)
                    }

                    if (dispatched) {
                        expectThat(handler.dispatch(accepted = accepted) {})
                            .isEqualTo(DispatchEntityAction.Result.Dispatched)
                    }

                    runCurrent()
                    advanceTimeBy(5.seconds)

                    currentTime += 5.seconds

                    val replacement = EntityActionAccepted(
                        action = Brightness.SetBrightness(
                            entity = identifier,
                            brightness = 80.percent,
                        ),
                        occurredAt = currentTime,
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

                    expectThat(
                        handler.dispatch(accepted = accepted) {
                            error("A superseded action should not be dispatched.")
                        },
                    ).isEqualTo(DispatchEntityAction.Result.Skipped)

                    expectThat(handler.dispatch(accepted = replacement) {})
                        .isEqualTo(DispatchEntityAction.Result.Dispatched)

                    runCurrent()

                    val observedAt = currentTime + 1.seconds

                    expectThat(
                        handler.verify(
                            identifier = identifier,
                            capabilities = listOf(capabilities),
                            receivedAt = observedAt,
                        ),
                    ).isEmpty()

                    expectThat(
                        handler.verify(
                            identifier = identifier,
                            capabilities = listOf(
                                Brightness(current = 80.percent),
                            ),
                            receivedAt = observedAt,
                        ),
                    ).containsExactly(
                        EntityActionCompleted(
                            accepted = replacement,
                            occurredAt = observedAt,
                        ),
                    )

                    advanceTimeBy(10.seconds)
                    runCurrent()

                    expectThat(failed).isEmpty()

                    advanceTimeBy(5.seconds)
                    runCurrent()

                    expectThat(failed.map { it.accepted })
                        .containsExactly(replacement)
                }
            }
        }

        test(name = "Finishing an action during dispatching should not restore its registration") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                val failed = mutableListOf<EntityActionFailed>()

                handler.register(decision = decision) {
                    failed.add(it)
                }

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        handler.finish(
                            event = EntityActionCompleted(
                                accepted = accepted,
                                occurredAt = dispatchedAt,
                            ),
                        )

                        delay(1.seconds)
                    },
                ).isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = dispatchedAt + 2.seconds,
                    ),
                ).isEmpty()

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("A completed action should not be dispatched again.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)

                advanceTimeBy(15.seconds)
                runCurrent()

                expectThat(failed).isEmpty()
            }
        }

        test(name = "Superseding an action during dispatching should not interrupt its execution") {
            runTest {
                val handler = EntityActionCompletionHandler(
                    scope = backgroundScope,
                    clock = clock,
                    synchronization = EntitySynchronization(),
                )

                val replacement = EntityActionAccepted(
                    action = Brightness.SetBrightness(
                        entity = identifier,
                        brightness = 80.percent,
                    ),
                    occurredAt = dispatchedAt,
                )

                handler.register(decision = decision) {}

                expectThat(
                    handler.dispatch(accepted = accepted) {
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
                        ) {}

                        delay(1.seconds)

                        expectThat(
                            handler.verify(
                                identifier = identifier,
                                capabilities = listOf(capabilities),
                                receivedAt = dispatchedAt + 1.seconds,
                            ),
                        ).isEmpty()
                    },
                ).isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(capabilities),
                        receivedAt = dispatchedAt + 2.seconds,
                    ),
                ).isEmpty()

                expectThat(
                    handler.dispatch(accepted = accepted) {
                        error("A superseded action should not be dispatched again.")
                    },
                ).isEqualTo(DispatchEntityAction.Result.Skipped)

                expectThat(handler.dispatch(accepted = replacement) {})
                    .isEqualTo(DispatchEntityAction.Result.Dispatched)

                expectThat(
                    handler.verify(
                        identifier = identifier,
                        capabilities = listOf(
                            Brightness(current = 80.percent),
                        ),
                        receivedAt = dispatchedAt + 2.seconds,
                    ),
                ).containsExactly(
                    EntityActionCompleted(
                        accepted = replacement,
                        occurredAt = dispatchedAt + 2.seconds,
                    ),
                )
            }
        }
    }

    test(name = "An outdated timeout should not remove a replacement registration") {
        runTest {
            val handler = EntityActionCompletionHandler(
                scope = backgroundScope,
                clock = clock,
                synchronization = EntitySynchronization(),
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

            expectThat(handler.dispatch(accepted = accepted) { })
                .isEqualTo(DispatchEntityAction.Result.Dispatched)

            expectThat(
                handler.verify(
                    identifier = identifier,
                    capabilities = listOf(capabilities),
                    receivedAt = dispatchedAt + 1.seconds,
                ),
            ).isEqualTo(
                listOf(
                    EntityActionCompleted(
                        accepted = accepted,
                        occurredAt = dispatchedAt + 1.seconds,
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

            var finishOnRead = false
            var finishedDuringTimeout = false

            val completed = EntityActionCompleted(
                accepted = accepted,
                occurredAt = dispatchedAt + 15.seconds,
            )

            val clock = object : Clock {
                override fun now(): Instant {
                    if (finishOnRead) {
                        handler.finish(event = completed)

                        finishedDuringTimeout = true

                        return completed.occurredAt
                    }

                    return dispatchedAt
                }
            }

            handler = EntityActionCompletionHandler(
                scope = backgroundScope,
                clock = clock,
                synchronization = EntitySynchronization(),
            )

            handler.register(decision = decision) {
                failed.add(it)
            }

            expectThat(handler.dispatch(accepted = accepted) {})
                .isEqualTo(DispatchEntityAction.Result.Dispatched)

            runCurrent()

            finishOnRead = true

            advanceTimeBy(15.seconds)
            runCurrent()

            expectThat(finishedDuringTimeout)
                .isEqualTo(true)

            expectThat(failed)
                .isEmpty()

            expectThat(
                handler.verify(
                    identifier = identifier,
                    capabilities = listOf(capabilities),
                    receivedAt = completed.occurredAt,
                ),
            ).isEmpty()

            expectThat(
                handler.dispatch(accepted = accepted) {
                    error("A finished action should not be dispatched again.")
                },
            ).isEqualTo(DispatchEntityAction.Result.Skipped)
        }
    }
}
