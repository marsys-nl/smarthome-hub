package network.marsys.smarthome.hub.integration.zigbee.helper

import network.marsys.smarthome.hub.feature.entity.application.ports.inbound.DispatchEntityAction
import network.marsys.smarthome.hub.feature.entity.domain.event.EntityActionAccepted
import kotlin.time.Clock
import kotlin.time.Instant

internal class FakeDispatchEntityAction(
    private val result: DispatchEntityAction.Result =
        DispatchEntityAction.Result.Dispatched,
    private val clock: Clock = Clock.System,
) : DispatchEntityAction {
    val requested: List<EntityActionAccepted>
        field = mutableListOf<EntityActionAccepted>()

    override suspend fun dispatch(
        accepted: EntityActionAccepted,
        block: suspend () -> Unit,
    ): DispatchEntityAction.Result {
        requested += accepted

        if (result == DispatchEntityAction.Result.Dispatched) {
            block.invoke()
        }

        return result
    }
}
