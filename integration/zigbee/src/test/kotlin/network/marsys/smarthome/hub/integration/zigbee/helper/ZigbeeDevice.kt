package network.marsys.smarthome.hub.integration.zigbee.helper

import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.TranslationKey
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.Capability.Control
import network.marsys.smarthome.domain.capability.Capability.Origin
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.ThermostatMode
import network.marsys.smarthome.domain.capability.ThermostatMode.Mode
import network.marsys.smarthome.domain.capability.ThermostatStatus
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.EntityIdentifier
import network.marsys.smarthome.domain.entity.EntityNaming
import network.marsys.smarthome.domain.entity.Light
import network.marsys.smarthome.domain.entity.Thermostat
import network.marsys.smarthome.domain.entity.Thermostat.State.Known
import network.marsys.smarthome.domain.entity.Thermostat.TemperatureType
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceDefinition
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeInterviewState
import network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action.device

internal val power = GenericZigbeeDeviceCapability.Numeric(
    access = ZigbeeCapabilityAccess(5),
    name = "power",
    property = "power",
)

internal val linkQuality = GenericZigbeeDeviceCapability.Numeric(
    access = ZigbeeCapabilityAccess(1),
    name = "linkquality",
    property = "linkquality",
)

internal val onOff = GenericZigbeeDeviceCapability.Binary(
    access = ZigbeeCapabilityAccess(7),
    name = "state",
    property = "state",
    valueOn = JsonPrimitive("ON"),
    valueOff = JsonPrimitive("OFF"),
    valueToggle = JsonPrimitive("TOGGLE"),
)

internal val brightness = GenericZigbeeDeviceCapability.Numeric(
    access = ZigbeeCapabilityAccess(7),
    name = "brightness",
    property = "brightness",
    valueMin = 0.0,
    valueMax = 254.0,
)

internal val light = CompositeZigbeeDeviceCapability(
    type = "light",
    features = listOf(onOff, brightness),
)

internal val systemMode = GenericZigbeeDeviceCapability.Enum(
    access = ZigbeeCapabilityAccess(7),
    name = "system_mode",
    property = "system_mode",
    values = listOf("off", "auto", "heat"),
)

internal val heatingSetpoint = GenericZigbeeDeviceCapability.Numeric(
    access = ZigbeeCapabilityAccess(7),
    name = "occupied_heating_setpoint",
    property = "occupied_heating_setpoint",
    unit = "°C",
    valueMin = 4.0,
    valueMax = 35.0,
    valueStep = 0.5,
)

internal val childLock = GenericZigbeeDeviceCapability.Binary(
    access = ZigbeeCapabilityAccess(7),
    name = "child_lock",
    property = "child_lock",
    valueOn = JsonPrimitive("LOCK"),
    valueOff = JsonPrimitive("UNLOCK"),
)

internal val windowDetection = GenericZigbeeDeviceCapability.Binary(
    access = ZigbeeCapabilityAccess(7),
    name = "open_window",
    property = "open_window",
    valueOn = JsonPrimitive("ON"),
    valueOff = JsonPrimitive("OFF"),
)

internal fun device(
    ieeeAddress: String = "0x943469fffeb3c843",
    friendlyName: String = "test-device",
    state: ZigbeeInterviewState = ZigbeeInterviewState.SUCCESSFUL,
    exposes: List<ZigbeeDeviceCapability> = emptyList(),
): ZigbeeDevice = ZigbeeDevice(
    ieeeAddress = ieeeAddress,
    friendlyName = friendlyName,
    disabled = false,
    supported = true,
    description = null,
    definition = ZigbeeDeviceDefinition(
        model = "TEST",
        vendor = "Test vendor",
        description = "Test device",
        exposes = exposes,
    ),
    interviewState = state,
)

internal fun lightDevice(
    features: List<ZigbeeDeviceCapability> =
        listOf(onOff, brightness),
    exposes: List<ZigbeeDeviceCapability> =
        listOf(
            CompositeZigbeeDeviceCapability(
                type = "light",
                features = features,
            ),
        ),
): ZigbeeDevice = device(
    exposes = exposes,
)

internal fun thermostatDevice(
    features: List<ZigbeeDeviceCapability> =
        listOf(systemMode, heatingSetpoint),
    additionalExposes: List<ZigbeeDeviceCapability> =
        listOf(childLock, windowDetection),
    exposes: List<ZigbeeDeviceCapability> =
        listOf(
            CompositeZigbeeDeviceCapability(
                type = "climate",
                features = features,
            ),
        ) + additionalExposes,
): ZigbeeDevice = device(
    exposes = exposes,
)

internal fun lightEntity(
    ieeeAddress: String = "0x943469fffeb3c843",
    state: Light.State = Light.State.Unknown,
): Light = Light(
    identifier = EntityIdentifier("zigbee.$ieeeAddress"),
    naming = Light.naming(),
    state = state,
)

internal fun thermostatEntity(
    ieeeAddress: String = "0xc09b9efffeadb91e",
    state: Thermostat.State = Thermostat.State.Unknown,
): Thermostat = Thermostat(
    identifier = EntityIdentifier("zigbee.$ieeeAddress"),
    naming = EntityNaming(
        key = TranslationKey("thermostat.office"),
    ),
    state = state,
)

internal val thermostatState = Known(
    onOff = required(
        value = OnOff(current = true),
        origin = Origin.Computed,
    ),
    mode = required(
        value = ThermostatMode(
            current = Mode.Heat,
            control = Control.ReadOnly,
            configuration = ThermostatMode.Configuration(
                supported = setOf(Mode.Heat),
            ),
        ),
        origin = Origin.Computed,
    ),
    status = required(
        ThermostatStatus(
            current = ThermostatStatus.Status.Idle,
            control = Control.ReadOnly,
        ),
    ),
    temperatures = Thermostat.Temperatures(
        current = required(
            MeasureTemperature(
                current = 19.4.celsius,
                context = TemperatureType.Current,
            ),
        ),
        target = required(
            TargetTemperature(
                current = 18.celsius,
                configuration = TargetTemperature.Configuration(
                    range = 4.celsius..35.celsius,
                ),
            ),
        ),
    ),
    scheduledMode = optional(
        value = ScheduledMode(current = true),
        origin = Origin.Computed,
    ),
    childLock = optional(ChildLock(current = false)),
    windowDetection = optional(WindowDetection(current = true)),
)
