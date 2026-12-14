package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.state

import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.Capability.Origin
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceState
import network.marsys.smarthome.hub.integration.zigbee.internal.feature
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeChildLockMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeMeasureTemperatureMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeScheduledModeMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeTargetTemperatureMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeThermostatStatusMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.ZigbeeWindowDetectionMapper
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability.specific.ZigbeeThermostatOnOffMapper

internal object ZigbeeThermostatStateMapper : ZigbeeEntityStateMapper<Thermostat.State.Known> {
    override fun capabilities(device: ZigbeeDevice, state: ZigbeeDeviceState): List<Capability<*, *>> {
        val capabilities = read(device, state)
            ?: return emptyList()

        return listOfNotNull(
            capabilities.onOff,
            capabilities.onOff?.let { mode },
            capabilities.status,
            capabilities.temperatures.current,
            capabilities.temperatures.target,
            capabilities.scheduledMode,
            capabilities.childLock,
            capabilities.windowDetection,
        )
    }

    override fun map(device: ZigbeeDevice, state: ZigbeeDeviceState): Thermostat.State.Known? {
        val capabilities = read(device, state)
            ?: return null

        return Thermostat.State.Known(
            onOff = required(
                value = capabilities.onOff ?: return null,
                origin = Origin.Computed,
            ),
            mode = required(
                value = mode,
                origin = Origin.Computed,
            ),
            status = required(capabilities.status ?: return null),
            temperatures = Thermostat.Temperatures(
                target = required(capabilities.temperatures.target ?: return null),
                current = required(capabilities.temperatures.current ?: return null),
            ),
            scheduledMode = optional(
                value = capabilities.scheduledMode,
                origin = Origin.Computed,
            ),
            childLock = optional(capabilities.childLock),
            windowDetection = optional(capabilities.windowDetection),
        )
    }

    private fun read(
        device: ZigbeeDevice,
        state: ZigbeeDeviceState,
    ): Capabilities? {
        val definition = device.definition
            ?: return null

        val climate = definition.exposes
            .filterIsInstance<CompositeZigbeeDeviceCapability>()
            .singleOrNull { it.type == "climate" }
            ?: return null

        val onOff = climate.feature(
            mapper = ZigbeeThermostatOnOffMapper,
            state = state,
            predicate = { feature -> feature.name == "system_mode" },
        )

        val status = climate.feature(
            mapper = ZigbeeThermostatStatusMapper,
            state = state,
            predicate = { feature -> feature.name == "running_state" },
        )

        val currentTemperature = climate.feature(
            mapper = ZigbeeMeasureTemperatureMapper,
            state = state,
            predicate = { feature -> feature.name == "local_temperature" },
        )

        val targetTemperature = climate.feature(
            mapper = ZigbeeTargetTemperatureMapper,
            state = state,
            predicate = { feature -> feature.name == "occupied_heating_setpoint" },
        )

        val scheduledMode = climate.feature(
            mapper = ZigbeeScheduledModeMapper,
            state = state,
            predicate = { feature -> feature.name == "system_mode" },
        )

        val childLock = definition.exposes.feature(
            mapper = ZigbeeChildLockMapper,
            state = state,
            predicate = { feature -> feature.name == "child_lock" },
        )

        val windowDetection = definition.exposes.feature(
            mapper = ZigbeeWindowDetectionMapper,
            state = state,
            predicate = { feature -> feature.name == "open_window" },
        )

        return Capabilities(
            onOff = onOff,
            status = status,
            temperatures = Capabilities.Temperatures(
                current = currentTemperature?.with(TemperatureType.Current),
                target = targetTemperature,
            ),
            scheduledMode = scheduledMode,
            childLock = childLock,
            windowDetection = windowDetection,
        )
    }

    private val mode = ThermostatMode(
        current = ThermostatMode.Mode.Heat,
        control = Capability.Control.ReadOnly,
        configuration = ThermostatMode.Configuration(
            supported = setOf(ThermostatMode.Mode.Heat),
        ),
    )

    private data class Capabilities(
        val onOff: OnOff?,
        val status: ThermostatStatus?,
        val temperatures: Temperatures,
        val scheduledMode: ScheduledMode?,
        val childLock: ChildLock?,
        val windowDetection: WindowDetection?,
    ) {
        data class Temperatures(
            val current: MeasureTemperature?,
            val target: TargetTemperature?,
        )
    }
}
