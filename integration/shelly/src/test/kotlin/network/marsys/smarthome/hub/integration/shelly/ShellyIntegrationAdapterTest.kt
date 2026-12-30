package network.marsys.smarthome.hub.integration.shelly

import app.cash.turbine.test
import de.infix.testBalloon.framework.core.testSuite
import dev.nmarsman.expect.api.expectThat
import dev.nmarsman.expect.assertions.isEqualTo
import kotlinx.coroutines.test.runTest
import network.marsys.smarthome.domain.identifiers.IntegrationIdentifier
import network.marsys.smarthome.hub.feature.integration.domain.Integration

val ShellyIntegrationAdapterTest by testSuite(
    name = "Shelly integration adapter tests",
) {
    test(name = "The Shelly integration uses the default identifier when none is provided") {
        runTest {
            val adapter = ShellyIntegrationAdapter(scope = backgroundScope)

            expectThat(adapter.identifier)
                .isEqualTo(IntegrationIdentifier("integration.shelly"))
        }
    }

    test(name = "The Shelly integration uses the provided identifier") {
        runTest {
            val identifier = IntegrationIdentifier("integration.shelly-test")
            val adapter = ShellyIntegrationAdapter(
                identifier = identifier,
                scope = backgroundScope,
            )

            expectThat(adapter.identifier)
                .isEqualTo(identifier)
        }
    }

    test(name = "The Shelly integration is initially stopped") {
        runTest {
            val adapter = ShellyIntegrationAdapter(scope = backgroundScope)

            expectThat(adapter.status.value)
                .isEqualTo(Integration.Status.Stopped)
        }
    }

    test(name = "Starting and stopping the Shelly integration updates its status") {
        runTest {
            val adapter = ShellyIntegrationAdapter(scope = backgroundScope)

            adapter.start()

            expectThat(adapter.status.value)
                .isEqualTo(Integration.Status.Running)

            adapter.stop()

            expectThat(adapter.status.value)
                .isEqualTo(Integration.Status.Stopped)
        }
    }

    test(name = "Restarting a running Shelly integration stops and starts it again") {
        runTest {
            val adapter = ShellyIntegrationAdapter(scope = backgroundScope)
            adapter.start()

            adapter.status.test {
                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Running)

                adapter.restart()

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Stopping)

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Stopped)

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Starting)

                expectThat(awaitItem())
                    .isEqualTo(Integration.Status.Running)
            }

            adapter.stop()
        }
    }
}
