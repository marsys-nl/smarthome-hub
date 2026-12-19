package network.marsys.smarthome.hub.feature.integration.infrastructure

import app.cash.turbine.test
import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isA
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.capability.Capability
import network.marsys.smarthome.domain.capability.Capability.Context.Empty.contains
import network.marsys.smarthome.domain.capability.MeasureDataSize
import network.marsys.smarthome.domain.capability.MeasureLoad
import network.marsys.smarthome.domain.capability.MeasureTemperature
import network.marsys.smarthome.domain.entity.System
import network.marsys.smarthome.domain.unit.bytes
import network.marsys.smarthome.domain.unit.celsius
import network.marsys.smarthome.domain.unit.percent
import network.marsys.smarthome.hub.feature.entity.domain.event.CapabilityUpdated
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityDiscovered
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityProvisioned
import network.marsys.smarthome.hub.feature.entity.domain.event.Event
import network.marsys.smarthome.hub.feature.integration.application.ports.outbound.EntityEventPublisher
import network.marsys.smarthome.hub.feature.integration.domain.Integration
import oshi.SystemInfo
import oshi.hardware.Baseboard
import oshi.hardware.CentralProcessor
import oshi.hardware.ComputerSystem
import oshi.hardware.CpuStats
import oshi.hardware.Display
import oshi.hardware.Firmware
import oshi.hardware.GlobalMemory
import oshi.hardware.GraphicsCard
import oshi.hardware.HWDiskStore
import oshi.hardware.HardwareAbstractionLayer
import oshi.hardware.NetworkIF
import oshi.hardware.PhysicalMemory
import oshi.hardware.PowerSource
import oshi.hardware.Sensors
import oshi.hardware.SoundCard
import oshi.hardware.UsbDevice
import oshi.hardware.VirtualMemory
import oshi.software.os.FileSystem
import oshi.software.os.InternetProtocolStats
import oshi.software.os.NetworkParams
import oshi.software.os.OSFileStore
import oshi.software.os.OSProcess
import oshi.software.os.OSThread
import oshi.software.os.OperatingSystem
import java.util.function.Predicate
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
val SystemInfoIntegrationAdapterTest by testSuite(
    name = "SystemInfoIntegrationAdapter tests",
) {
    test("SystemInfoIntegrationAdapter should be able to start") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                scope = backgroundScope,
            )

            publisher.events.test {
                adapter.start()

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()
                    .get(EntityProvisioned::type)
                    .isEqualTo(System)

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
            }
        }
    }

    test("SystemInfoIntegrationAdapter should be able to stop when started") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                scope = backgroundScope,
            )

            publisher.events.test {
                adapter.start()

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()
                    .get(EntityProvisioned::type)
                    .isEqualTo(System)

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()

                adapter.stop()

                expectNoEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter should be able to stop when not started") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                scope = backgroundScope,
            )

            publisher.events.test {
                adapter.stop()

                expectNoEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter should be able to stop when running") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                initialStatus = Integration.Status.Running,
                publisher = publisher,
                scope = backgroundScope,
            )

            publisher.events.test {
                adapter.stop()

                expectNoEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter sets cpu temperature correctly") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                applicationStartedAt = Clock.System.now().epochSeconds,
                systemInfo = FakeSystemInfo(
                    hardware = FakeHardwareAbstractionLayer(
                        sensors = FakeSensors(
                            temperature = 56.0,
                        ),
                    ),
                ),
                scope = backgroundScope,
            )

            publisher.events.test {
                adapter.start()

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()
                    .get(EntityProvisioned::type)
                    .isEqualTo(System)

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<System.State.Known>()
                    .get(System.State.Known::processor)
                    .get(System.Processor::temperature)
                    .isA<Capability.Available<MeasureTemperature>>()
                    .get(Capability.Available<MeasureTemperature>::value)
                    .get(MeasureTemperature::current)
                    .isEqualTo(56.celsius)

                expectNoEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter sets cpu temperature as unsupported if no temperature is provided") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                applicationStartedAt = Clock.System.now().epochSeconds,
                systemInfo = FakeSystemInfo(
                    hardware = FakeHardwareAbstractionLayer(
                        sensors = FakeSensors(
                            temperature = 0.0,
                        ),
                    ),
                ),
                scope = backgroundScope,
            )

            publisher.events.test {
                adapter.start()

                expectThat(awaitItem())
                    .isA<EntityProvisioned>()
                    .get(EntityProvisioned::type)
                    .isEqualTo(System)

                expectThat(awaitItem())
                    .isA<EntityDiscovered>()
                    .get(EntityDiscovered::state)
                    .isA<System.State.Known>()
                    .get(System.State.Known::processor)
                    .get(System.Processor::temperature)
                    .isEqualTo(Capability.Unsupported)

                expectNoEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter sends processor updates") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                applicationStartedAt = Clock.System.now().epochSeconds,
                systemInfo = FakeSystemInfo(
                    hardware = FakeHardwareAbstractionLayer(
                        processor = FakeCentralProcessor(
                            load = .5,
                        ),
                        sensors = FakeSensors(
                            temperature = 56.0,
                        ),
                    ),
                ),
                scope = backgroundScope,
            )

            publisher.events.test(timeout = 10.seconds) {
                adapter.start()

                expectThat(awaitItem()).isA<EntityProvisioned>()
                expectThat(awaitItem()).isA<EntityDiscovered>()

                expectThat(awaitItem())
                    .isA<CapabilityUpdated>()
                    .get(CapabilityUpdated::capability)
                    .isA<MeasureLoad>()
                    .get(MeasureLoad::current)
                    .isEqualTo(50.percent)

                expectThat(awaitItem())
                    .isA<CapabilityUpdated>()
                    .get(CapabilityUpdated::capability)
                    .isA<MeasureTemperature>()
                    .get(MeasureTemperature::current)
                    .isEqualTo(56.celsius)

                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter doesnt send processor temperature if it doesn't have one") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                applicationStartedAt = Clock.System.now().epochSeconds,
                systemInfo = FakeSystemInfo(
                    hardware = FakeHardwareAbstractionLayer(
                        processor = FakeCentralProcessor(
                            load = .5,
                        ),
                        sensors = FakeSensors(
                            temperature = 0.0,
                        ),
                    ),
                ),
                scope = backgroundScope,
            )

            publisher.events.test(timeout = 10.seconds) {
                adapter.start()

                expectThat(awaitItem()).isA<EntityProvisioned>()
                expectThat(awaitItem()).isA<EntityDiscovered>()

                expectThat(awaitItem())
                    .isA<CapabilityUpdated>()
                    .get(CapabilityUpdated::capability)
                    .isA<MeasureLoad>()
                    .get(MeasureLoad::current)
                    .isEqualTo(50.percent)

                expectThat(awaitItem())
                    .isA<CapabilityUpdated>()
                    .get(CapabilityUpdated::capability)
                    .isA<MeasureDataSize>()

                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("SystemInfoIntegrationAdapter sends memory updates") {
        runTest {
            val publisher = FakeEntityEventPublisher()
            val adapter = SystemInfoIntegrationAdapter(
                publisher = publisher,
                applicationStartedAt = Clock.System.now().epochSeconds,
                systemInfo = FakeSystemInfo(
                    hardware = FakeHardwareAbstractionLayer(
                        globalMemory = FakeGlobalMemory(
                            available = 512,
                            virtualMemory = FakeVirtualMemory(
                                used = 512,
                            ),
                        ),
                    ),
                ),
                scope = backgroundScope,
            )

            publisher.events.test(timeout = 10.seconds) {
                adapter.start()

                expectThat(awaitItem()).isA<EntityProvisioned>()
                expectThat(awaitItem()).isA<EntityDiscovered>()

                skipItems(2)

                expectThat(awaitItem())
                    .isA<CapabilityUpdated>()
                    .get(CapabilityUpdated::capability)
                    .isA<MeasureDataSize>()
                    .with(MeasureDataSize::current) { isEqualTo(512.bytes) }
                    .with(MeasureDataSize::context) { contains(System.MemoryType.Available) }

                expectThat(awaitItem())
                    .isA<CapabilityUpdated>()
                    .get(CapabilityUpdated::capability)
                    .isA<MeasureDataSize>()
                    .with(MeasureDataSize::current) { isEqualTo(1536.bytes) }
                    .with(MeasureDataSize::context) { contains(System.MemoryType.SwapAvailable) }

                cancelAndIgnoreRemainingEvents()
            }
        }
    }
}

private class FakeSystemInfo(
    private val hardware: HardwareAbstractionLayer = FakeHardwareAbstractionLayer(),
    private val operatingSystem: OperatingSystem = FakeOperatingSystem(),
) : SystemInfo() {
    override fun getHardware(): HardwareAbstractionLayer = hardware
    override fun getOperatingSystem(): OperatingSystem = operatingSystem
}

private class FakeHardwareAbstractionLayer(
    private val computerSystem: ComputerSystem = FakeComputerSystem(),
    private val processor: CentralProcessor = FakeCentralProcessor(),
    private val globalMemory: GlobalMemory = FakeGlobalMemory(),
    private val sensors: Sensors = FakeSensors(),
) : HardwareAbstractionLayer {
    override fun getComputerSystem(): ComputerSystem = computerSystem
    override fun getProcessor(): CentralProcessor = processor
    override fun getMemory(): GlobalMemory = globalMemory
    override fun getSensors(): Sensors = sensors

    override fun getPowerSources(): List<PowerSource> = emptyList()
    override fun getDiskStores(): List<HWDiskStore> = emptyList()
    override fun getNetworkIFs(): List<NetworkIF> = emptyList()
    override fun getNetworkIFs(includeLocalInterfaces: Boolean): List<NetworkIF> = emptyList()
    override fun getDisplays(): List<Display> = emptyList()
    override fun getUsbDevices(tree: Boolean): List<UsbDevice> = emptyList()
    override fun getSoundCards(): List<SoundCard> = emptyList()
    override fun getGraphicsCards(): List<GraphicsCard> = emptyList()
}

private class FakeComputerSystem(
    private val firmware: Firmware = FakeFirmware(),
    private val baseboard: Baseboard = FakeBaseboard(),
) : ComputerSystem {
    override fun getManufacturer(): String = "Manufacturer"
    override fun getModel(): String = "Model"

    override fun getSerialNumber(): String = "serial-number"
    override fun getHardwareUUID(): String = "hardware-uuid"
    override fun getFirmware(): Firmware = firmware
    override fun getBaseboard(): Baseboard = baseboard
}

private class FakeFirmware() : Firmware {
    override fun getManufacturer(): String = "Manufacturer"
    override fun getName(): String = "Firmware name"
    override fun getDescription(): String = "Firmware description"
    override fun getVersion(): String = "1.0.0"
    override fun getReleaseDate(): String = "2024-01-01"
}

private class FakeBaseboard : Baseboard {
    override fun getManufacturer(): String = "Manufacturer"
    override fun getModel(): String = "Model"
    override fun getVersion(): String = "1.0.0"
    override fun getSerialNumber(): String = "serial-number"
}

private class FakeCentralProcessor(
    private val load: Double = 1.0,
    private val stats: CpuStats = FakeCpuStats(),
) : CentralProcessor {
    override fun getProcessorIdentifier(): CentralProcessor.ProcessorIdentifier =
        CentralProcessor.ProcessorIdentifier("Vendor", "Name", "Family", "Model", "Stepping", "Identifier", true)

    override fun createStatsSession(): CpuStats = stats

    override fun getMaxFreq(): Long = 2600
    override fun getCurrentFreq(): LongArray = longArrayOf()

    override fun getLogicalProcessors(): List<CentralProcessor.LogicalProcessor> = emptyList()
    override fun getPhysicalProcessors(): List<CentralProcessor.PhysicalProcessor> = emptyList()
    override fun getProcessorCaches(): List<CentralProcessor.ProcessorCache> = emptyList()
    override fun getFeatureFlags(): List<String> = emptyList()

    override fun getSystemCpuLoadBetweenTicks(oldTicks: LongArray): Double = load
    override fun getSystemCpuLoadBetweenTicks(oldTicks: LongArray, newTicks: LongArray): Double = load

    override fun getSystemCpuLoadTicks(): LongArray = longArrayOf()
    override fun getSystemLoadAverage(nelem: Int): DoubleArray = doubleArrayOf()

    override fun getProcessorCpuLoadBetweenTicks(oldTicks: Array<out LongArray>): DoubleArray = doubleArrayOf()
    override fun getProcessorCpuLoadBetweenTicks(
        oldTicks: Array<out LongArray>,
        newTicks: Array<out LongArray>,
    ): DoubleArray = doubleArrayOf()

    override fun getProcessorCpuLoadTicks(): Array<out LongArray> = arrayOf()

    override fun getLogicalProcessorCount(): Int = 32
    override fun getPhysicalProcessorCount(): Int = 8
    override fun getPhysicalPackageCount(): Int = 0
    override fun getContextSwitches(): Long = 0
    override fun getInterrupts(): Long = 0
}

private class FakeCpuStats : CpuStats {
    override fun close() = Unit

    override fun isClosed(): Boolean = true

    override fun getSystemCpuLoadTicks(): LongArray = longArrayOf()
    override fun getProcessorCpuLoadTicks(): Array<out LongArray> = arrayOf()

    override fun getCurrentFreq(): LongArray = longArrayOf()

    override fun getContextSwitches(): Long = 0L
    override fun getInterrupts(): Long = 0L
}

private class FakeGlobalMemory(
    private val total: Long = 1024,
    private val available: Long = 256,
    private val virtualMemory: VirtualMemory = FakeVirtualMemory(),
) : GlobalMemory {
    override fun getTotal(): Long = total
    override fun getAvailable(): Long = available
    override fun getPageSize(): Long = 16

    override fun getVirtualMemory(): VirtualMemory = virtualMemory
    override fun getPhysicalMemory(): List<PhysicalMemory> = emptyList()
}

private class FakeVirtualMemory(
    private val total: Long = 2048,
    private val used: Long = 1024,
) : VirtualMemory {
    override fun getSwapTotal(): Long = total
    override fun getSwapUsed(): Long = used

    override fun getVirtualMax(): Long = 1000
    override fun getVirtualInUse(): Long = 500

    override fun getSwapPagesIn(): Long = 10
    override fun getSwapPagesOut(): Long = 5
}

private class FakeSensors(
    private val temperature: Double = 56.0,
    private val fanSpeeds: IntArray = intArrayOf(10000),
    private val cpuVoltage: Double = 9.0,
) : Sensors {
    override fun getCpuTemperature(): Double = temperature
    override fun getFanSpeeds(): IntArray = fanSpeeds
    override fun getCpuVoltage(): Double = cpuVoltage
}

private class FakeOperatingSystem(
    private val fileSystem: FileSystem = FakeFileSystem(),
    private val internetProtocolStats: InternetProtocolStats = FakeInternetProtocolStats(),
    private val thread: OSThread = FakeOperatingSystemThread(),
    private val networkParams: NetworkParams = FakeNetworkParams(),
) : OperatingSystem {
    override fun getFamily(): String = "Family"
    override fun getManufacturer(): String = "Manufacturer"
    override fun getVersionInfo(): OperatingSystem.OSVersionInfo =
        OperatingSystem.OSVersionInfo("1.0.0", "code", "build")

    override fun getCurrentThread(): OSThread = thread
    override fun getFileSystem(): FileSystem = fileSystem
    override fun getInternetProtocolStats(): InternetProtocolStats = internetProtocolStats
    override fun getNetworkParams(): NetworkParams = networkParams

    override fun getProcesses(filter: Predicate<OSProcess>?, sort: Comparator<OSProcess>?, limit: Int): List<OSProcess> = emptyList()
    override fun getProcess(pid: Int): OSProcess? = null

    override fun getChildProcesses(
        parentPid: Int,
        filter: Predicate<OSProcess>?,
        sort: Comparator<OSProcess>?,
        limit: Int,
    ): List<OSProcess> = emptyList()

    override fun getDescendantProcesses(
        parentPid: Int,
        filter: Predicate<OSProcess>?,
        sort: Comparator<OSProcess>?,
        limit: Int,
    ): List<OSProcess> = emptyList()

    override fun getProcessId(): Int = 655354
    override fun getProcessCount(): Int = 14
    override fun getThreadId(): Int = 1337

    override fun getThreadCount(): Int = 8
    override fun getBitness(): Int = 64

    override fun getSystemUptime(): Long = 124124
    override fun getSystemBootTime(): Long = 124124
}

private class FakeFileSystem : FileSystem {
    override fun getFileStores(): List<OSFileStore> = emptyList()
    override fun getFileStores(localOnly: Boolean): List<OSFileStore> = emptyList()

    override fun getOpenFileDescriptors(): Long = 0
    override fun getMaxFileDescriptors(): Long = 0
    override fun getMaxFileDescriptorsPerProcess(): Long = 0
}

private class FakeInternetProtocolStats : InternetProtocolStats {
    override fun getTCPv4Stats() =
        InternetProtocolStats.TcpStats(1, 1, 0, 0, 0, 0, 0, 0, 0, 0)

    override fun getTCPv6Stats() =
        InternetProtocolStats.TcpStats(1, 1, 0, 0, 0, 0, 0, 0, 0, 0)

    override fun getUDPv4Stats() =
        InternetProtocolStats.UdpStats(1, 1, 0, 0)

    override fun getUDPv6Stats() =
        InternetProtocolStats.UdpStats(1, 1, 0, 0)

    override fun getConnections(): List<InternetProtocolStats.IPConnection> = emptyList()
}

private class FakeOperatingSystemThread : OSThread {
    override fun getThreadId(): Int = 1
    override fun getName(): String = "Thread name"
    override fun getState(): OSProcess.State = OSProcess.State.RUNNING

    override fun getThreadCpuLoadCumulative(): Double = .5
    override fun getThreadCpuLoadBetweenTicks(thread: OSThread?): Double = .5

    override fun getOwningProcessId(): Int = 1

    override fun getStartTime(): Long = 0
    override fun getPriority(): Int = 1

    override fun getUserTime(): Long = 0
    override fun getKernelTime(): Long = 0
    override fun getUpTime(): Long = 0
    override fun getContextSwitches(): Long = 0
}

private class FakeNetworkParams : NetworkParams {
    override fun getHostName(): String = "hostname"
    override fun getDomainName(): String = "domain"
    override fun getDnsServers(): Array<out String> = arrayOf()
    override fun getIpv4DefaultGateway(): String = "192.168.1.254"
    override fun getIpv6DefaultGateway(): String = "2001:db8::1"
}

internal class FakeEntityEventPublisher(
    private val processor: suspend (Event) -> EntityEventPublisher.Result = {
        EntityEventPublisher.Result.Accepted
    },
) : EntityEventPublisher {

    private val channel = Channel<Event>(Channel.UNLIMITED)
    val events: Flow<Event> = channel.receiveAsFlow()

    override suspend fun publish(
        event: Event,
    ): EntityEventPublisher.Result =
        processor(event).also {
            channel.send(element = event)
        }
}
