package network.marsys.smarthome.hub.feature.entity.application

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.contains
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.count
import dev.nmarsman.expect.assertions.filter
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.single
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.MeasureLoad
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.EntityNaming
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.application.helper.FakeEventStore
import network.marsys.smarthome.hub.feature.entity.application.helper.RecordingEntityUpdatePublisher
import network.marsys.smarthome.hub.feature.entity.application.internal.EntityEventProcessor
import network.marsys.smarthome.hub.feature.entity.application.internal.EntitySynchronization
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityUpdatePublisher
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EventStore
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.action.PendingAction
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionSuperseded
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityBecameUnavailable
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

val EntityEventProcessorTest by testSuite(
    name = "Entity event processor tests",
) {
    val identifier = EntityIdentifier("entity.test")
    val naming = EntityNaming(
        key = TranslationKey("entity-naming"),
    )

    val provisioned = EntityProvisioned(
        identifier = identifier,
        type = Light,
        naming = naming,
    )

    val discovered = EntityDiscovered(
        identifier = identifier,
        state = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = optional(null),
        ),
    )

    val becameUnavailable = EntityBecameUnavailable(
        identifier = identifier,
    )

    val capabilityUpdated = CapabilityUpdated(
        identifier = identifier,
        capability = OnOff(current = false),
    )

    testSuite(
        name = "Processing entity events",
    ) {
        test(name = "Processing an entity provisioned event is accepted if the entity has no provisioned event processed yet.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(provisioned)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned)
        }

        test(name = "Processing an entity discovered event results in publishing the updated entity.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val publisher = FakeEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(discovered)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(publisher.updated.first())
                .isA<Light>()
                .get(Light::state)
                .isA<Light.State.Known>()
        }

        test(name = "Processing an entity provisioned event returns ignored if already is provisioned - same provisioning.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            processor.invoke(provisioned)
            val result = processor.invoke(provisioned)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .filter { it == provisioned }
                .count()
                .isEqualTo(1)
        }

        test(name = "Processing an entity provisioned event returns ignored if already is provisioned - different type.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            processor.invoke(provisioned)
            val result = processor.invoke(
                event = provisioned.copy(
                    type = Thermostat,
                ),
            )

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.AlreadyProvisioned>()

            expectThat(store.load(entity = identifier))
                .filter { it == provisioned }
                .count()
                .isEqualTo(1)
        }

        test(name = "Processing an entity provisioned event returns ignored if already is provisioned - different naming.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            processor.invoke(provisioned)
            val result = processor.invoke(
                event = provisioned.copy(
                    naming = Light.naming(
                        key = TranslationKey("entity-naming-different"),
                    ),
                ),
            )

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.AlreadyProvisioned>()

            expectThat(store.load(entity = identifier))
                .filter { it == provisioned }
                .count()
                .isEqualTo(1)
        }

        test(name = "Processing an entity discovered event is accepted if the entity has already processed a provisioned event.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(discovered)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered)
        }

        test(name = "Processing an entity discovered event is rejected if the entity has not processed a provisioned event yet.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(discovered)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.NotProvisioned>()

            expectThat(store.load(entity = identifier))
                .isEmpty()
        }

        test("Processing an entity became unavailable event is accepted if the entity has a known state.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered, becameUnavailable)
        }

        test("Processing an entity became unavailable event is ignored if the entity is not discovered yet.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned)
        }

        test("Processing an entity became unavailable event is ignored if the entity already has an unknown state.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered, becameUnavailable),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered, becameUnavailable)
        }

        test("Processing a capability changed event is accepted if the entity has a known state and the state is actually different.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered, capabilityUpdated)
        }

        test("Processing a capability changed event is ignored if the entity has a known state and the state is the same.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(
                event = capabilityUpdated.copy(
                    capability = OnOff(current = true),
                ),
            )

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered)
        }

        test("Processing a capability changed event is rejected if the entity has a known state and the state was unsupported") {
            val capabilityUpdated = CapabilityUpdated(
                identifier = identifier,
                capability = Brightness(current = 50.percent),
            )

            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.CapabilityNotPresent>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered)
        }

        test("Processing a capability changed event is rejected if the entity has a known state but an unknown capability passed") {
            val capabilityUpdated = CapabilityUpdated(
                identifier = identifier,
                capability = MeasureLoad(current = 50.percent),
            )

            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.CapabilityNotPresent>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned, discovered)
        }

        test("Processing a capability changed event is rejected if the entity has an unknown state.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.NotDiscovered>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned)
        }

        test("Processing an entity with events out of order saved ignores new events.") {
            val store = FakeEventStore(
                initial = listOf(discovered, provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .contains(discovered, provisioned)
        }
    }

    testSuite(
        name = "Publishing entity events",
    ) {
        test(name = "Processing an event that gets accepted results in publishing the event.") {
            val store = FakeEventStore()
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            expectThat(publisher.updates)
                .isEmpty()

            val result = processor.invoke(provisioned)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .isA<Light>()
        }

        test(name = "Processing an accepted capability update publishes the updated entity and original event") {
            val store = FakeEventStore(initial = listOf(provisioned, discovered))
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(capabilityUpdated)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .isA<Light>()
                .get(Light::state)
                .isA<Light.State.Known>()
        }

        test(name = "Processing an event that gets rejected doesn't publish the event.") {
            val store = FakeEventStore()

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(discovered)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()

            expectThat(publisher.updates)
                .isEmpty()
        }

        test(name = "Processing an event that gets ignored doesn't publish the event.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(publisher.updates)
                .isEmpty()
        }
    }

    testSuite(
        name = "Processing action related events",
    ) {
        test(name = "Processing an action accepted event gets ignored.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = Clock.System.now(),
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(publisher.updates)
                .isEmpty()
        }

        test(name = "Processing an action completed event gets accepted when there is a matching pending action.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    accepted,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionCompleted(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()
        }

        test(name = "Processing an action failed event gets accepted when there is a matching pending action.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    accepted,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionFailed(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()
        }

        test(name = "Processing an action completed event gets ignored when there is no matching pending action.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val store = FakeEventStore(initial = listOf(provisioned))
            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionCompleted(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing an action failed event gets ignored when there is no matching pending action.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    EntityActionAccepted(
                        action = OnOff.Toggle.Off(
                            entity = identifier,
                        ),
                        occurredAt = instant.minus(1.minutes),
                    ),
                ),
            )
            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionFailed(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing an action superseded event gets accepted when there is a matching pending action.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    accepted,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionSuperseded(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()
        }

        test(name = "Processing an action superseded event gets ignored when there is no matching pending action.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val store = FakeEventStore(initial = listOf(provisioned))
            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionSuperseded(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing an action superseded event gets ignored when the action is already completed.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val completed = EntityActionCompleted(
                accepted = accepted,
                occurredAt = instant.minus(30.seconds),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    accepted,
                    completed,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionSuperseded(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing an action superseded event gets ignored when the action is already superseded.") {
            val instant = Clock.System.now()
            val accepted = EntityActionAccepted(
                action = OnOff.Toggle.On(
                    entity = identifier,
                ),
                occurredAt = instant.minus(1.minutes),
            )

            val superseded = EntityActionSuperseded(
                accepted = accepted,
                occurredAt = instant.minus(30.seconds),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    accepted,
                    superseded,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionSuperseded(
                accepted = accepted,
                occurredAt = instant,
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing an action completed event gets ignored when the completed is late.") {
            val instant = Clock.System.now()
            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.percent,
            )

            val first = EntityActionAccepted(
                action = action,
                occurredAt = instant.minus(5.minutes),
            )

            val superseded = EntityActionSuperseded(
                accepted = first,
                occurredAt = instant.minus(4.minutes),
            )

            val second = EntityActionAccepted(
                action = action,
                occurredAt = instant.minus(3.minutes),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    first,
                    superseded,
                    second,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionCompleted(
                accepted = first,
                occurredAt = instant.minus(2.minutes),
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing an action completed event gets ignored when the completed is late.") {
            val instant = Clock.System.now()
            val action = Brightness.SetBrightness(
                entity = identifier,
                brightness = 50.percent,
            )

            val first = EntityActionAccepted(
                action = action,
                occurredAt = instant.minus(5.minutes),
            )

            val superseded = EntityActionSuperseded(
                accepted = first,
                occurredAt = instant.minus(4.minutes),
            )

            val second = EntityActionAccepted(
                action = action,
                occurredAt = instant.minus(3.minutes),
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    first,
                    superseded,
                    second,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityActionFailed(
                accepted = first,
                occurredAt = instant.minus(2.minutes),
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }
    }

    testSuite(
        name = "Automatically completing entity actions",
    ) {
        val identifier = EntityIdentifier("light.kitchen")

        val provisionedAt = Instant.parse("2026-01-01T12:00:00Z")
        val discoveredAt = Instant.parse("2026-01-01T12:00:01Z")
        val acceptedAt = Instant.parse("2026-01-01T12:00:02Z")
        val updatedAt = Instant.parse("2026-01-01T12:00:03Z")
        val failedAt = Instant.parse("2026-01-01T12:00:04Z")

        val provisioned = EntityProvisioned(
            identifier = identifier,
            type = Light,
            naming = EntityNaming(
                key = TranslationKey("light.kitchen"),
            ),
            occurredAt = provisionedAt,
        )

        val offState = Light.State.Known(
            onOff = required(OnOff(current = false)),
            brightness = optional(
                Brightness(current = 50.0.percent),
            ),
        )

        val onState = Light.State.Known(
            onOff = required(OnOff(current = true)),
            brightness = optional(
                Brightness(current = 50.0.percent),
            ),
        )

        val discovered = EntityDiscovered(
            identifier = identifier,
            state = offState,
            occurredAt = discoveredAt,
        )

        val accepted = EntityActionAccepted(
            action = OnOff.Toggle.On(entity = identifier),
            occurredAt = acceptedAt,
        )

        val capabilityUpdated = CapabilityUpdated(
            identifier = identifier,
            capability = OnOff(current = true),
            occurredAt = updatedAt,
        )

        val completed = EntityActionCompleted(
            accepted = accepted,
            occurredAt = updatedAt,
        )

        val failed = EntityActionFailed(
            accepted = accepted,
            occurredAt = failedAt,
        )

        test(name = "Processing a satisfied capability update should complete the pending action") {
            val initial = listOf(provisioned, discovered, accepted)
            val store = FakeEventStore(initial = initial)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(
                    initial + listOf(
                        capabilityUpdated,
                        completed,
                    ),
                )

            expectThat(publisher.updates.map { it.first })
                .isEqualTo(
                    listOf(
                        capabilityUpdated,
                        completed,
                    ),
                )

            expectThat(publisher.updates.map { it.second.state })
                .isEqualTo(
                    listOf(
                        onState,
                        onState,
                    ),
                )

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .isEmpty()
        }

        test(name = "Processing a satisfied discovery should complete the pending action") {
            val initial = listOf(provisioned, accepted)

            val store = FakeEventStore(initial = initial)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = EntityDiscovered(
                identifier = identifier,
                state = onState,
                occurredAt = updatedAt,
            )

            val result = processor.invoke(event)

            expectThat(result)
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(
                    initial + listOf(
                        event,
                        completed,
                    ),
                )

            expectThat(publisher.updates.map { it.first })
                .isEqualTo(
                    listOf(
                        event,
                        completed,
                    ),
                )

            expectThat(publisher.updates.map { it.second.state })
                .isEqualTo(
                    listOf(
                        onState,
                        onState,
                    ),
                )

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .isEmpty()
        }

        test(name = "Processing an unsatisfied capability update should preserve the pending action") {
            val history = listOf(provisioned, discovered, accepted)

            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val event = CapabilityUpdated(
                identifier = identifier,
                capability = Brightness(current = 75.0.percent),
                occurredAt = updatedAt,
            )

            val result = processor.invoke(event)

            expectThat(result)
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(history + event)

            expectThat(publisher.updates.map { it.first })
                .isEqualTo(listOf(event))

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .containsExactly(
                    PendingAction(
                        action = accepted.action,
                        acceptedAt = accepted.occurredAt,
                    ),
                )
        }

        test(name = "Processing a rejected capability update should not complete a pending action") {
            val history = listOf(provisioned, accepted)

            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isEqualTo(
                    ProcessEntityEvent.Result.Rejected(
                        reason = ProcessEntityEvent.Result.Rejected.Reason.NotDiscovered,
                    ),
                )

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(history)

            expectThat(publisher.updates)
                .isEmpty()

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .containsExactly(
                    PendingAction(
                        action = accepted.action,
                        acceptedAt = accepted.occurredAt,
                    ),
                )
        }

        test(name = "Processing an ignored capability update should not complete a pending action") {
            val history = listOf(
                provisioned,
                discovered,
                accepted,
                EntityDiscovered(
                    identifier = identifier,
                    state = onState,
                    occurredAt = acceptedAt,
                ),
            )

            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isEqualTo(ProcessEntityEvent.Result.Ignored)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(history)

            expectThat(publisher.updates)
                .isEmpty()

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .containsExactly(
                    PendingAction(
                        action = accepted.action,
                        acceptedAt = accepted.occurredAt,
                    ),
                )
        }

        test(name = "Processing a failure after automatic action completion should be ignored") {
            val history = listOf(
                provisioned,
                discovered,
                accepted,
            )

            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            expectThat(processor.invoke(capabilityUpdated))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            val result = processor.invoke(failed)

            expectThat(result)
                .isEqualTo(ProcessEntityEvent.Result.Ignored)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(
                    history + listOf(
                        capabilityUpdated,
                        completed,
                    ),
                )

            expectThat(publisher.updates.map { it.first })
                .isEqualTo(
                    listOf(
                        capabilityUpdated,
                        completed,
                    ),
                )

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .isEmpty()
        }

        test(name = "Processing a satisfied capability update after action failure should not complete the action") {
            val history = listOf(
                provisioned,
                discovered,
                accepted,
            )

            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
            )

            expectThat(processor.invoke(failed))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            val event = capabilityUpdated.copy(
                occurredAt = Instant.parse("2026-01-01T12:00:05Z"),
            )

            val result = processor.invoke(event)

            expectThat(result)
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(
                    history + listOf(
                        failed,
                        event,
                    ),
                )

            expectThat(publisher.updates.map { it.first })
                .isEqualTo(
                    listOf(
                        failed,
                        event,
                    ),
                )

            val aggregate = EntityAggregate(
                history = store.load(entity = identifier),
            )

            expectThat(aggregate.pending)
                .isEmpty()

            expectThat(aggregate.entity.state)
                .isEqualTo(onState)
        }
    }
}

class FakeEntityUpdatePublisher : EntityUpdatePublisher {
    private val entities: MutableList<Entity> = mutableListOf()
    val updated: List<Entity> get() = entities.toList()

    override suspend fun publish(event: Event, entity: Entity) {
        entities.add(entity)
    }
}
