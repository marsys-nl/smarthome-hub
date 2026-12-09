package network.marsys.smarthome.hub.feature.integration.infrastructure

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import network.marsys.smarthome.domain.capability.Capability.Companion.optional
import network.marsys.smarthome.domain.capability.Capability.Companion.required
import network.marsys.smarthome.domain.capability.MeasureDataSize
import network.marsys.smarthome.domain.capability.MeasureLoad
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.entity.System
import network.marsys.smarthome.domain.entity.System.MemoryType
import network.marsys.smarthome.domain.entity.naming
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.domain.unit.bytes
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.integration.application.IntegrationAdapter
import network.marsys.smarthome.hub.feature.integration.application.IntegrationLifecycleController
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import network.marsys.smarthome.hub.feature.integration.domain.entity
import oshi.SystemInfo
import oshi.hardware.HardwareAbstractionLayer
import oshi.software.os.OperatingSystem
import java.lang.management.ManagementFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SystemInfoIntegrationAdapter(
    override val identifier: IntegrationIdentifier = IntegrationIdentifier("integration.system"),
    initialStatus: Integration.Status = Integration.Status.Stopped,
    private val publisher: EntityEventPublisher,
    private val applicationStartedAt: Long = ManagementFactory.getRuntimeMXBean().startTime,
    private val systemInfo: SystemInfo = SystemInfo(),
    scope: CoroutineScope,
) : IntegrationAdapter {
    private val entityIdentifier = identifier.entity("smarthome")

    private var job: Job? = null

    private val lifecycle = IntegrationLifecycleController(
        scope = scope,
        initialStatus = initialStatus,
        onStart = {
            job = scope.launch {
                initialize()
                loop()
            }
        },
        onStop = {
            job?.cancel()
            job = null
        },
    )

    override val status: StateFlow<Integration.Status> = lifecycle.status

    override suspend fun start() = lifecycle.start()
    override suspend fun stop() = lifecycle.stop()
    override suspend fun restart() = lifecycle.restart()

    private suspend fun initialize() {
        publisher.publish(
            EntityProvisioned(
                identifier = entityIdentifier,
                type = System,
                naming = System.naming(),
            ),
        )

        publisher.publish(
            EntityDiscovered(
                identifier = entityIdentifier,
                state = systemState(),
            ),
        )
    }

    private suspend fun loop() {
        while (true) {
            delay(interval)

            context(with = systemInfo.hardware) {
                sendProcessorLoadUpdatedEvent()
                sendProcessorTemperatureUpdatedEvent()
                sendMemoryUsageUpdateEvents()
            }
        }
    }

    private suspend fun systemState(): System.State.Known {
        val applicationUptimeInSeconds = (java.lang.System.currentTimeMillis() - applicationStartedAt).seconds
        val operatingSystemUptimeInSeconds = systemInfo.operatingSystem.systemUptime.seconds

        return context(with = systemInfo.hardware) {
            System.State.Known(
                host = context(with = systemInfo.operatingSystem) {
                    constructHostInfo()
                },
                processor = constructProcessorInfo(),
                memory = constructMemoryInfo(),
                startedAt = System.StartedAt(
                    host = Clock.System.now()
                        .minus(operatingSystemUptimeInSeconds),
                    application = Clock.System.now()
                        .minus(applicationUptimeInSeconds),
                ),
            )
        }
    }

    context(hardware: HardwareAbstractionLayer)
    private suspend fun sendProcessorLoadUpdatedEvent() {
        publisher.publish(
            CapabilityUpdated(
                identifier = entityIdentifier,
                capability = measureProcessorLoad(),
            ),
        )
    }

    context(hardware: HardwareAbstractionLayer)
    private suspend fun sendProcessorTemperatureUpdatedEvent() {
        val updatedTemperature = measureProcessorTemperature() ?: return

        publisher.publish(
            CapabilityUpdated(
                identifier = entityIdentifier,
                capability = updatedTemperature,
            ),
        )
    }

    context(hardware: HardwareAbstractionLayer)
    private suspend fun sendMemoryUsageUpdateEvents() {
        publisher.publish(
            CapabilityUpdated(
                identifier = entityIdentifier,
                capability = MeasureDataSize(hardware.memory.available.bytes) with MemoryType.Available,
            ),
        )

        publisher.publish(
            CapabilityUpdated(
                identifier = entityIdentifier,
                capability = MeasureDataSize(
                    current = (hardware.memory.virtualMemory.swapTotal - hardware.memory.virtualMemory.swapUsed).bytes,
                ) with MemoryType.SwapAvailable,
            ),
        )
    }

    context(hardware: HardwareAbstractionLayer)
    private suspend fun constructProcessorInfo(): System.Processor = System.Processor(
        load = required(measureProcessorLoad()),
        temperature = optional(measureProcessorTemperature()),
    )

    context(hardware: HardwareAbstractionLayer)
    private suspend fun measureProcessorLoad(
        interval: kotlin.time.Duration = 1000.milliseconds,
    ): MeasureLoad {
        val previousTicks = hardware.processor.systemCpuLoadTicks
        delay(interval)
        return MeasureLoad(
            current = hardware.processor
                .getSystemCpuLoadBetweenTicks(previousTicks)
                .let { (it * 100).percent },
        )
    }

    context(hardware: HardwareAbstractionLayer)
    private fun measureProcessorTemperature(): MeasureTemperature? =
        hardware.sensors.cpuTemperature
            .takeIf { it > 0.0 }
            ?.let { MeasureTemperature(current = it.celsius) }

    context(hardware: HardwareAbstractionLayer)
    private fun constructMemoryInfo(): System.Memory = System.Memory(
        total = required(MeasureDataSize(hardware.memory.total.bytes) with MemoryType.Total),
        available = required(MeasureDataSize(hardware.memory.available.bytes) with MemoryType.Available),
        swap = System.Memory.Swap(
            total = required(MeasureDataSize(hardware.memory.virtualMemory.swapTotal.bytes) with MemoryType.SwapTotal),
            available = required(
                value = MeasureDataSize(
                    current = (hardware.memory.virtualMemory.swapTotal - hardware.memory.virtualMemory.swapUsed).bytes,
                ) with MemoryType.SwapAvailable,
            ),
        ),
    )

    context(hardware: HardwareAbstractionLayer, operatingSystem: OperatingSystem)
    private fun constructHostInfo(): System.Host = System.Host(
        device = System.Host.Device(
            manufacturer = hardware.computerSystem.manufacturer,
            model = hardware.computerSystem.model,
            architecture = java.lang.System.getProperty("os.arch"),
            physicalCores = hardware.processor.physicalProcessorCount,
            logicalCores = hardware.processor.logicalProcessorCount,
        ),
        operatingSystem = System.Host.OperatingSystem(
            description = operatingSystem.toString(),
            family = operatingSystem.family,
            version = operatingSystem.versionInfo.version,
            bitness = operatingSystem.bitness,
        ),
    )

    companion object {
        private val interval = 5000.milliseconds
    }
}
