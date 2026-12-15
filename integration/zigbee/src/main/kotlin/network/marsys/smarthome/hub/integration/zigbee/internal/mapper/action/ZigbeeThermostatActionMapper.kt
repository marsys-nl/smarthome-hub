package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.action

import kotlinx.serialization.json.JsonObject
import network.marsys.smarthome.domain.capability.ChildLock
import network.marsys.smarthome.domain.capability.OnOff
import network.marsys.smarthome.domain.capability.ScheduledMode
import network.marsys.smarthome.domain.capability.TargetTemperature
import network.marsys.smarthome.domain.capability.WindowDetection
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.domain.unit.Celsius
import network.marsys.smarthome.domain.unit.Dimension
import network.marsys.smarthome.domain.unit.Quantity
import network.marsys.smarthome.hub.integration.zigbee.api.CompositeZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDevice
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.internal.capability.payloadFor
import network.marsys.smarthome.hub.integration.zigbee.internal.find
import kotlin.math.abs
import kotlin.math.round

internal object ZigbeeThermostatActionMapper : ZigbeeEntityActionMapper {
    override fun map(device: ZigbeeDevice, action: Entity.Action): JsonObject? {
        val definition = device.definition
            ?: return null

        val exposes = definition.exposes

        val climate = exposes
            .filterIsInstance<CompositeZigbeeDeviceCapability>()
            .singleOrNull { it.type == "climate" }
            ?: return null

        return when (action) {
            is OnOff.Toggle.On ->
                climate.systemMode(value = "heat")

            is OnOff.Toggle.Off ->
                climate.systemMode(value = "off")

            is ScheduledMode.Toggle.On ->
                climate.systemMode(value = "auto")

            is ScheduledMode.Toggle.Off ->
                climate.systemMode(value = "heat")

            is TargetTemperature.SetTargetTemperature ->
                climate.targetTemperature(value = action.temperature)

            is ChildLock.Toggle.On, is ChildLock.Toggle.Off ->
                exposes.binary(
                    name = "child_lock",
                    value = action is ChildLock.Toggle.On,
                )

            is WindowDetection.Toggle.On, is WindowDetection.Toggle.Off ->
                exposes.binary(
                    name = "open_window",
                    value = action is WindowDetection.Toggle.On,
                )

            else -> null
        }
    }

    private fun CompositeZigbeeDeviceCapability.systemMode(value: String): JsonObject? {
        val capability = find<GenericZigbeeDeviceCapability.Enum> { it.name == "system_mode" }
            ?: return null

        return capability.payloadFor(value = value)
    }

    private fun CompositeZigbeeDeviceCapability.targetTemperature(value: Quantity<Dimension.Temperature>): JsonObject? {
        val capability = find<GenericZigbeeDeviceCapability.Numeric> { it.name == "occupied_heating_setpoint" }
            ?: return null

        return capability.temperaturePayloadFor(value = value)
    }

    private fun List<ZigbeeDeviceCapability>.binary(name: String, value: Boolean): JsonObject? {
        val capability = filterIsInstance<GenericZigbeeDeviceCapability.Binary>()
            .singleOrNull { it.name == name } ?: return null

        return capability.payloadFor(value = value)
    }

    private fun GenericZigbeeDeviceCapability.Numeric.temperaturePayloadFor(value: Quantity<Dimension.Temperature>): JsonObject? =
        when {
            unit != "°C" || valueMin == null || valueMax == null ->
                null

            !valueMin.isFinite() || !valueMax.isFinite() || valueMin >= valueMax ->
                null

            else -> payloadFor(
                value = alignedValue(
                    value = (value into Celsius).value,
                    minimum = valueMin,
                ) ?: return null,
            )
        }

    private fun GenericZigbeeDeviceCapability.Numeric.alignedValue(
        value: Double,
        minimum: Double,
    ): Double? = when {
        valueStep == null ->
            value

        !valueStep.isFinite() || valueStep <= 0.0 ->
            null

        else -> {
            val steps = (value - minimum) / valueStep
            val rounded = round(steps)

            if (abs(steps - rounded) <= STEP_TOLERANCE) {
                minimum + rounded * valueStep
            } else {
                null
            }
        }
    }

    private const val STEP_TOLERANCE = 1e-8
}
