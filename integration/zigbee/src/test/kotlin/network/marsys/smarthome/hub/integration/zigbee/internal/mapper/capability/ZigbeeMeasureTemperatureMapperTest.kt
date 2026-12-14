package network.marsys.smarthome.hub.integration.zigbee.internal.mapper.capability

import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import dev.nmarsman.expect.assertions.isNull
import kotlinx.serialization.json.JsonPrimitive
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.hub.integration.zigbee.api.GenericZigbeeDeviceCapability
import network.marsys.smarthome.hub.integration.zigbee.api.ZigbeeCapabilityAccess

val ZigbeeMeasureTemperatureMapperTest by testSuite(
    name = "Zigbee measure temperature mapper tests",
) {
    val capability = GenericZigbeeDeviceCapability.Numeric(
        access = ZigbeeCapabilityAccess(5),
        name = "local_temperature",
        property = "local_temperature",
        unit = "°C",
    )

    listOf(-10.0, 0.0, 19.4, 22.5, 40.0).forEach { value ->
        test(name = "Mapping a temperature of $value degrees Celsius should preserve its value") {
            val state = mapOf(
                "local_temperature" to JsonPrimitive(value),
            )

            expectThat(
                ZigbeeMeasureTemperatureMapper.map(capability, state),
            ).isEqualTo(
                MeasureTemperature(current = value.celsius),
            )
        }
    }

    test(name = "Mapping a missing temperature should return null") {
        expectThat(
            ZigbeeMeasureTemperatureMapper.map(capability, emptyMap()),
        ).isNull()
    }

    test(name = "Mapping a temperature without a unit should return null") {
        val capability = capability.copy(unit = null)

        val state = mapOf(
            "local_temperature" to JsonPrimitive(19.4),
        )

        expectThat(
            ZigbeeMeasureTemperatureMapper.map(capability, state),
        ).isNull()
    }

    test(name = "Mapping a temperature with an unsupported unit should return null") {
        val capability = capability.copy(unit = "°F")

        val state = mapOf(
            "local_temperature" to JsonPrimitive(73),
        )

        expectThat(
            ZigbeeMeasureTemperatureMapper.map(capability, state),
        ).isNull()
    }
}
