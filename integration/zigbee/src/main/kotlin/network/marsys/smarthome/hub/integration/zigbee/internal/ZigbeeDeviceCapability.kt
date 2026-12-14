package network.marsys.smarthome.hub.integration.zigbee.internal

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeCapabilityMapper

internal inline fun <reified Z : ZigbeeDeviceCapability, C : Capability<*, *>> List<ZigbeeDeviceCapability>.feature(
    mapper: ZigbeeCapabilityMapper<Z, C>,
    state: ZigbeeDeviceState,
    predicate: (Z) -> Boolean,
): C? = filterIsInstance<Z>()
    .singleOrNull(predicate)
    ?.let {
        mapper.map(it, state)
    }

internal inline fun <reified C : ZigbeeDeviceCapability> CompositeZigbeeDeviceCapability.find(
    predicate: (C) -> Boolean,
): C? = features
    .filterIsInstance<C>()
    .singleOrNull(predicate)

internal inline fun <reified Z : ZigbeeDeviceCapability, C : Capability<*, *>> CompositeZigbeeDeviceCapability.feature(
    mapper: ZigbeeCapabilityMapper<Z, C>,
    state: ZigbeeDeviceState,
    predicate: (Z) -> Boolean,
): C? = features.feature(
    mapper = mapper,
    state = state,
    predicate = predicate,
)
