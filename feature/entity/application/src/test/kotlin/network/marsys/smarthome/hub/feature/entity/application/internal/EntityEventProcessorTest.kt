package network.marsys.smarthome.hub.feature.entity.application.internal

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.api.expectThrows
import dev.nmarsman.expect.assertions.contains
import dev.nmarsman.expect.assertions.containsExactly
import dev.nmarsman.expect.assertions.count
import dev.nmarsman.expect.assertions.filter
import dev.nmarsman.expect.assertions.hasMessage
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEmpty
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.last
import dev.nmarsman.expect.assertions.single
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Brightness
import network.marsys.smarthome.domain.capability.Capability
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
import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.ProcessEntityEvent
import network.marsys.smarthome.hub.feature.entity.domain.EntityAggregate
import network.marsys.smarthome.hub.feature.entity.domain.action.PendingAction
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionCompleted
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFailed
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionFinished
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
                finisher = { _ -> },
            )

            val result = processor.invoke(provisioned)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .contains(provisioned)
        }

        test(name = "Processing an entity provisioned event returns ignored if already is provisioned - same provisioning.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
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

        test(name = "Processing an entity provisioned event returns rejected if already is provisioned - different type.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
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

        test(name = "Processing an entity provisioned event returns rejected if already is provisioned - different naming.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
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

        test(name = "Processing an entity discovered event is rejected if the entity has not processed a provisioned event yet.") {
            val store = FakeEventStore()

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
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
                finisher = { _ -> },
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered, becameUnavailable)
        }

        test("Processing an entity became unavailable event is ignored if the entity is not discovered yet.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned)
        }

        test("Processing an entity became unavailable event is ignored if the entity already has an unknown state.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered, becameUnavailable),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered, becameUnavailable)
        }

        test("Processing a capability updated event is accepted if the entity has a known state and the state is actually different.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Accepted>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered, capabilityUpdated)
        }

        test("Processing a capability updated event is ignored if the entity has a known state and the state is the same.") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val result = processor.invoke(
                event = capabilityUpdated.copy(
                    capability = OnOff(current = true),
                ),
            )

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered)
        }

        test("Processing a capability updated event is rejected if the entity has a known state and the state was unsupported") {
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
                finisher = { _ -> },
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.CapabilityNotPresent>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered)
        }

        test("Processing a capability updated event is rejected if the entity has a known state but an unknown capability passed") {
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
                finisher = { _ -> },
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.CapabilityNotPresent>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered)
        }

        test("Processing a capability updated event is rejected if the entity has an unknown state.") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val result = processor.invoke(capabilityUpdated)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Rejected>()
                .get(ProcessEntityEvent.Result.Rejected::reason)
                .isA<ProcessEntityEvent.Result.Rejected.Reason.NotDiscovered>()

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned)
        }

        test("Processing an entity with events out of order saved ignores new events.") {
            val store = FakeEventStore(
                initial = listOf(discovered, provisioned),
            )

            val processor = EntityEventProcessor(
                store = store,
                publisher = { _, _ -> },
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val result = processor.invoke(becameUnavailable)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()

            expectThat(store.load(entity = identifier))
                .containsExactly(discovered, provisioned)
        }
    }

    testSuite(
        name = "Processing entity rediscovery events",
    ) {
        test(name = "Rediscovering an entity with an identical state should be ignored") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val rediscovered = discovered.copy(
                occurredAt = discovered.occurredAt + 1.seconds,
            )

            expectThat(processor.invoke(event = rediscovered))
                .isEqualTo(ProcessEntityEvent.Result.Ignored)

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered)

            expectThat(publisher.updates)
                .isEmpty()
        }

        test(name = "Rediscovering an entity with changed capability origin should be accepted") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val rediscovered = discovered.copy(
                state = Light.State.Known(
                    onOff = required(
                        value = OnOff(current = true),
                        origin = Capability.Origin.Computed,
                    ),
                    brightness = optional(null),
                ),
                occurredAt = discovered.occurredAt + 1.seconds,
            )

            expectThat(processor.invoke(event = rediscovered))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered, rediscovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(rediscovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .get(Entity::state)
                .isEqualTo(rediscovered.state)
        }

        test(name = "Rediscovering an entity with changed capability control should be accepted") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val rediscovered = discovered.copy(
                state = Light.State.Known(
                    onOff = required(
                        OnOff(
                            current = true,
                            control = Capability.Control.ReadOnly,
                        ),
                    ),
                    brightness = optional(null),
                ),
                occurredAt = discovered.occurredAt + 1.seconds,
            )

            expectThat(processor.invoke(event = rediscovered))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered, rediscovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(rediscovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .get(Entity::state)
                .isEqualTo(rediscovered.state)
        }

        test(name = "Rediscovering an entity with an additional capability should be accepted") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val rediscovered = discovered.copy(
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(
                        Brightness(current = 50.percent),
                    ),
                ),
                occurredAt = discovered.occurredAt + 1.seconds,
            )

            expectThat(processor.invoke(event = rediscovered))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered, rediscovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .get(Entity::state)
                .isEqualTo(rediscovered.state)
        }

        test(name = "Rediscovering an entity without a previously available capability should be accepted") {
            val initialDiscovery = discovered.copy(
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(
                        Brightness(current = 50.percent),
                    ),
                ),
            )

            val rediscovered = discovered.copy(
                occurredAt = initialDiscovery.occurredAt + 1.seconds,
            )

            val store = FakeEventStore(
                initial = listOf(provisioned, initialDiscovery),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            expectThat(processor.invoke(event = rediscovered))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier))
                .containsExactly(
                    provisioned,
                    initialDiscovery,
                    rediscovered,
                )

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .get(Entity::state)
                .isEqualTo(rediscovered.state)
        }

        test(name = "Updating a capability removed during rediscovery should be rejected") {
            val initialDiscovery = discovered.copy(
                state = Light.State.Known(
                    onOff = required(OnOff(current = true)),
                    brightness = optional(
                        Brightness(current = 50.percent),
                    ),
                ),
            )

            val rediscovered = discovered.copy(
                occurredAt = initialDiscovery.occurredAt + 1.seconds,
            )

            val history = listOf(
                provisioned,
                initialDiscovery,
                rediscovered,
            )

            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val event = CapabilityUpdated(
                identifier = identifier,
                capability = Brightness(current = 75.percent),
                occurredAt = rediscovered.occurredAt + 1.seconds,
            )

            expectThat(processor.invoke(event = event))
                .isEqualTo(
                    ProcessEntityEvent.Result.Rejected(
                        reason = ProcessEntityEvent.Result.Rejected.Reason.CapabilityNotPresent,
                    ),
                )

            expectThat(store.load(entity = identifier))
                .containsExactly(history)

            expectThat(publisher.updates)
                .isEmpty()
        }

        test(name = "Updating a read-only capability after rediscovery should preserve its metadata") {
            val rediscovered = discovered.copy(
                state = Light.State.Known(
                    onOff = required(
                        value = OnOff(
                            current = true,
                            control = Capability.Control.ReadOnly,
                        ),
                        origin = Capability.Origin.Computed,
                    ),
                    brightness = optional(null),
                ),
                occurredAt = discovered.occurredAt + 1.seconds,
            )

            val store = FakeEventStore(
                initial = listOf(
                    provisioned,
                    discovered,
                    rediscovered,
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            val event = CapabilityUpdated(
                identifier = identifier,
                capability = OnOff(current = false),
                occurredAt = rediscovered.occurredAt + 1.seconds,
            )

            val expected = Light.State.Known(
                onOff = required(
                    value = OnOff(
                        current = false,
                        control = Capability.Control.ReadOnly,
                    ),
                    origin = Capability.Origin.Computed,
                ),
                brightness = optional(null),
            )

            expectThat(processor.invoke(event = event))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier))
                .containsExactly(
                    provisioned,
                    discovered,
                    rediscovered,
                    event,
                )

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(event)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .get(Entity::state)
                .isEqualTo(expected)
        }
    }

    testSuite(
        name = "Publishing entity events",
    ) {
        test(name = "Processing an accepted provisioning event publishes the provisioned entity") {
            val store = FakeEventStore()
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            expectThat(processor.invoke(event = provisioned))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(provisioned)

            val entity = expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .isA<Light>()
                .subject

            expectThat(entity.identifier)
                .isEqualTo(identifier)

            expectThat(entity.naming)
                .isEqualTo(naming)

            expectThat(entity.state)
                .isA<Entity.State.Unknown>()
        }

        test(name = "Processing an accepted discovery event publishes the discovered entity") {
            val store = FakeEventStore(
                initial = listOf(provisioned),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            expectThat(processor.invoke(event = discovered))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(store.load(entity = identifier))
                .containsExactly(provisioned, discovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(discovered)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .isA<Light>()
                .get(Light::state)
                .isEqualTo(discovered.state)
        }

        test(name = "Processing an accepted capability update publishes the updated entity and original event") {
            val store = FakeEventStore(
                initial = listOf(provisioned, discovered),
            )

            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
            )

            expectThat(processor.invoke(event = capabilityUpdated))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::first)
                .isEqualTo(capabilityUpdated)

            expectThat(publisher.updates)
                .single()
                .get(Pair<Event, Entity>::second)
                .isA<Light>()
                .get(Light::state)
                .isEqualTo(
                    Light.State.Known(
                        onOff = required(OnOff(current = false)),
                        brightness = optional(null),
                    ),
                )
        }

        test(name = "Processing an event that gets rejected doesn't publish the event.") {
            val store = FakeEventStore()
            val publisher = RecordingEntityUpdatePublisher()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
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
                finisher = { _ -> },
            )

            val event = EntityActionCompleted(
                accepted = first,
                occurredAt = instant.minus(2.minutes),
            )

            val result = processor.invoke(event = event)

            expectThat(result)
                .isA<ProcessEntityEvent.Result.Ignored>()
        }

        test(name = "Processing a late action failed event should be ignored.") {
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
                finisher = { _ -> },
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
        name = "Processing action lifecycle events",
    ) {
        val provisionedAt = Instant.parse("2026-01-01T12:00:00Z")
        val discoveredAt = provisionedAt + 1.seconds
        val acceptedAt = provisionedAt + 2.seconds
        val finishedAt = provisionedAt + 10.seconds

        val provisioned = provisioned.copy(
            occurredAt = provisionedAt,
        )

        val discovered = discovered.copy(
            occurredAt = discoveredAt,
        )

        val accepted = EntityActionAccepted(
            action = OnOff.Toggle.Off(
                entity = identifier,
            ),
            occurredAt = acceptedAt,
        )

        val history = listOf(
            provisioned,
            discovered,
            accepted,
        )

        val pending = PendingAction(
            action = accepted.action,
            acceptedAt = accepted.occurredAt,
        )

        val completed = EntityActionCompleted(
            accepted = accepted,
            occurredAt = finishedAt,
        )

        val failed = EntityActionFailed(
            accepted = accepted,
            occurredAt = finishedAt,
        )

        val superseded = EntityActionSuperseded(
            accepted = accepted,
            occurredAt = finishedAt,
        )

        test(name = "Processing an action accepted event should be ignored") {
            val initial = listOf(provisioned)
            val store = FakeEventStore(initial = initial)
            val publisher = RecordingEntityUpdatePublisher()
            val finished = mutableListOf<EntityActionFinished>()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { finished.add(it) },
            )

            expectThat(processor.invoke(event = accepted))
                .isEqualTo(ProcessEntityEvent.Result.Ignored)

            expectThat(store.load(entity = identifier))
                .containsExactly(initial)

            expectThat(publisher.updates)
                .isEmpty()

            expectThat(finished)
                .isEmpty()
        }

        listOf(completed, failed, superseded).forEach { event ->
            test(name = "Processing ${event::class.simpleName} should finish the pending action") {
                val store = FakeEventStore(initial = history)
                val publisher = RecordingEntityUpdatePublisher()
                val finished = mutableListOf<EntityActionFinished>()

                val processor = EntityEventProcessor(
                    store = store,
                    publisher = { publishedEvent, entity ->
                        expectThat(finished)
                            .containsExactly(event)

                        publisher.publish(
                            event = publishedEvent,
                            entity = entity,
                        )
                    },
                    synchronization = EntitySynchronization(),
                    finisher = {
                        expectThat(store.appended)
                            .last()
                            .isEqualTo(event)

                        finished.add(it)
                    },
                )

                expectThat(processor.invoke(event = event))
                    .isEqualTo(ProcessEntityEvent.Result.Accepted)

                expectThat(store.load(entity = identifier))
                    .containsExactly(history + event)

                expectThat(finished)
                    .containsExactly(event)

                expectThat(publisher.updates)
                    .single()
                    .get(Pair<Event, Entity>::first)
                    .isEqualTo(event)

                expectThat(publisher.updates)
                    .single()
                    .get(Pair<Event, Entity>::second)
                    .get(Entity::state)
                    .isEqualTo(discovered.state)

                expectThat(EntityAggregate(history = store.load(entity = identifier)))
                    .get(EntityAggregate::pending)
                    .isEmpty()
            }
        }

        val other = EntityActionAccepted(
            action = OnOff.Toggle.On(entity = identifier),
            occurredAt = acceptedAt,
        )

        val ignoredHistories = mapOf(
            "there is no pending action" to
                listOf(provisioned, discovered),

            "the pending action is different" to
                listOf(provisioned, discovered, other),
        )

        ignoredHistories.forEach { (reason, initial) ->
            test(name = "Processing an action finished event should be ignored when $reason") {
                val store = FakeEventStore(initial = initial)
                val publisher = RecordingEntityUpdatePublisher()
                val finished = mutableListOf<EntityActionFinished>()

                val processor = EntityEventProcessor(
                    store = store,
                    publisher = publisher,
                    synchronization = EntitySynchronization(),
                    finisher = { finished.add(it) },
                )

                expectThat(processor.invoke(event = completed))
                    .isEqualTo(ProcessEntityEvent.Result.Ignored)

                expectThat(store.load(entity = identifier))
                    .containsExactly(initial)

                expectThat(publisher.updates)
                    .isEmpty()

                expectThat(finished)
                    .isEmpty()
            }
        }

        listOf(completed, failed).forEach { event ->
            test(name = "A late ${event::class.simpleName} should not finish a newer execution of the same action") {
                val superseded = EntityActionSuperseded(
                    accepted = accepted,
                    occurredAt = acceptedAt + 1.seconds,
                )

                val replacement = EntityActionAccepted(
                    action = accepted.action,
                    occurredAt = acceptedAt + 2.seconds,
                )

                val initial = history + listOf(
                    superseded,
                    replacement,
                )

                val store = FakeEventStore(initial = initial)
                val publisher = RecordingEntityUpdatePublisher()
                val finished = mutableListOf<EntityActionFinished>()

                val processor = EntityEventProcessor(
                    store = store,
                    publisher = publisher,
                    synchronization = EntitySynchronization(),
                    finisher = { finished.add(it) },
                )

                expectThat(processor.invoke(event = event))
                    .isEqualTo(ProcessEntityEvent.Result.Ignored)

                expectThat(store.load(entity = identifier).toList())
                    .isEqualTo(initial)

                expectThat(publisher.updates)
                    .isEmpty()

                expectThat(finished)
                    .isEmpty()

                expectThat(EntityAggregate(history = store.load(entity = identifier)))
                    .get(EntityAggregate::pending)
                    .containsExactly(
                        PendingAction(
                            action = replacement.action,
                            acceptedAt = replacement.occurredAt,
                        ),
                    )
            }
        }

        test(name = "A finished action should not be finished again") {
            val store = FakeEventStore(initial = history)
            val publisher = RecordingEntityUpdatePublisher()
            val finished = mutableListOf<EntityActionFinished>()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { finished.add(it) },
            )

            expectThat(processor.invoke(event = completed))
                .isEqualTo(ProcessEntityEvent.Result.Accepted)

            expectThat(processor.invoke(event = failed))
                .isEqualTo(ProcessEntityEvent.Result.Ignored)

            expectThat(processor.invoke(event = superseded))
                .isEqualTo(ProcessEntityEvent.Result.Ignored)

            expectThat(store.load(entity = identifier).toList())
                .isEqualTo(history + completed)

            expectThat(finished)
                .containsExactly(completed)

            expectThat(publisher.updates.map { it.first })
                .containsExactly(completed)

            expectThat(EntityAggregate(history = store.load(entity = identifier)))
                .get(EntityAggregate::pending)
                .isEmpty()
        }

        test(name = "Processing a finished action for an unprovisioned entity should be rejected") {
            val store = FakeEventStore()
            val publisher = RecordingEntityUpdatePublisher()
            val finished = mutableListOf<EntityActionFinished>()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { finished.add(it) },
            )

            expectThat(processor.invoke(event = completed))
                .isEqualTo(
                    ProcessEntityEvent.Result.Rejected(
                        reason = ProcessEntityEvent.Result.Rejected.Reason.NotProvisioned,
                    ),
                )

            expectThat(store.load(entity = identifier))
                .isEmpty()

            expectThat(publisher.updates)
                .isEmpty()

            expectThat(finished)
                .isEmpty()
        }

        test(name = "An action should not be finished when persisting its event fails") {
            val store = FakeEventStore(
                initial = history,
                appendingFailure = IllegalStateException(
                    "Failed to append event.",
                ),
            )

            val publisher = RecordingEntityUpdatePublisher()
            val finished = mutableListOf<EntityActionFinished>()

            val processor = EntityEventProcessor(
                store = store,
                publisher = publisher,
                synchronization = EntitySynchronization(),
                finisher = { finished.add(it) },
            )

            expectThrows<IllegalStateException> { processor.invoke(event = completed) }
                .hasMessage("Failed to append event.")

            expectThat(publisher.updates)
                .isEmpty()

            expectThat(finished)
                .isEmpty()

            expectThat(store.load(entity = identifier))
                .containsExactly(history)

            expectThat(EntityAggregate(history = store.load(entity = identifier)))
                .get(EntityAggregate::pending)
                .containsExactly(pending)
        }

        val observedAt = acceptedAt + 1.seconds

        val matchingState = Light.State.Known(
            onOff = required(OnOff(current = false)),
            brightness = optional(null),
        )

        val observations: List<Pair<List<Event>, Event>> = listOf(
            history to CapabilityUpdated(
                identifier = identifier,
                capability = OnOff(current = false),
                occurredAt = observedAt,
            ),

            history to EntityDiscovered(
                identifier = identifier,
                state = matchingState,
                occurredAt = observedAt,
            ),
        )

        observations.forEach { (initial, event) ->
            test(name = "Processing a matching ${event::class.simpleName} should preserve the pending action") {
                val store = FakeEventStore(initial = initial)
                val publisher = RecordingEntityUpdatePublisher()
                val finished = mutableListOf<EntityActionFinished>()

                val processor = EntityEventProcessor(
                    store = store,
                    publisher = publisher,
                    synchronization = EntitySynchronization(),
                    finisher = { finished.add(it) },
                )

                expectThat(processor.invoke(event = event))
                    .isEqualTo(ProcessEntityEvent.Result.Accepted)

                expectThat(store.load(entity = identifier))
                    .containsExactly(initial + event)

                expectThat(publisher.updates)
                    .single()
                    .get(Pair<Event, Entity>::first)
                    .isEqualTo(event)

                expectThat(publisher.updates)
                    .single()
                    .get(Pair<Event, Entity>::second)
                    .get(Entity::state)
                    .isEqualTo(matchingState)

                expectThat(finished)
                    .isEmpty()

                val aggregate = EntityAggregate(history = store.load(entity = identifier))

                expectThat(aggregate.pending)
                    .containsExactly(pending)

                expectThat(aggregate.entity.state)
                    .isEqualTo(matchingState)
            }
        }
    }
}
