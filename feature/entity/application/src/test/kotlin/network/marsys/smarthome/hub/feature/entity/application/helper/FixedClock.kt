package network.marsys.smarthome.hub.feature.entity.application.helper

import kotlin.time.Clock
import kotlin.time.Instant

class FixedClock(
    var instant: Instant,
) : Clock {
    override fun now(): Instant = instant
}
