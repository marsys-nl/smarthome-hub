package network.marsys.smarthome.hub.feature.integration.application.internal

import io.github.oshai.kotlinlogging.KotlinLogging
import network.marsys.smarthome.domain.entity.Entity
import network.marsys.smarthome.hub.feature.entity.application.ports.outbound.EntityActionPreparer
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationActionPreparer
import network.marsys.smarthome.hub.feature.integration.application.ports.inbound.IntegrationQueries

private val logger = KotlinLogging.logger {}

internal class IntegrationEntityActionPreparer(
    private val query: IntegrationQueries,
) : EntityActionPreparer {
    private val preparers: List<IntegrationActionPreparer>
        get() = query
            .all()
            .filterIsInstance<IntegrationActionPreparer>()

    override fun prepare(action: Entity.Action): EntityActionPreparer.Result {
        val claimed = preparers
            .map { it.prepare(action = action) }
            .filterNot {
                it is IntegrationActionPreparer.Result.NotResponsible
            }

        if (claimed.isEmpty()) {
            return EntityActionPreparer.Result.Unclaimed
        }

        if (claimed.size > 1) {
            logger.warn {
                "Multiple (${claimed.size}) integrations claimed the same action for entity '${action.entity}'." +
                    "\n\t\t Action: $action"
            }

            return EntityActionPreparer.Result.Ambiguous
        }

        val prepared = claimed.single()
            as? IntegrationActionPreparer.Result.Prepared
            ?: return EntityActionPreparer.Result.Unsupported

        return EntityActionPreparer.Result.Prepared(
            execution = { accepted ->
                prepared.execution.execute(accepted = accepted)
            },
        )
    }
}
