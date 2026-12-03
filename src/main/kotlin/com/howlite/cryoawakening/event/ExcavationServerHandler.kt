package com.howlite.cryoawakening.event

import com.howlite.cryoawakening.block.entity.ExcavationTableBlockEntity
import com.howlite.cryoawakening.network.ExcavationActionPayload
import com.howlite.cryoawakening.network.ExcavationSyncPayload
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking

/**
 * ExcavationServerHandler
 *
 * Enregistre les paquets réseau C2S/S2C et traite les coups d'outils / extractions
 * envoyés par les joueurs sur la Table d'Excavation.
 */
object ExcavationServerHandler {

    fun register() {
        PayloadTypeRegistry.serverboundPlay().register(
            ExcavationActionPayload.ID,
            ExcavationActionPayload.CODEC
        )
        PayloadTypeRegistry.clientboundPlay().register(
            ExcavationSyncPayload.ID,
            ExcavationSyncPayload.CODEC
        )

        ServerPlayNetworking.registerGlobalReceiver(ExcavationActionPayload.ID) { payload, context ->
            val player = context.player()
            context.server().execute {
                if (player.distanceToSqr(payload.pos.x + 0.5, payload.pos.y + 0.5, payload.pos.z + 0.5) > 64.0) {
                    return@execute
                }
                val be = player.level().getBlockEntity(payload.pos) as? ExcavationTableBlockEntity ?: return@execute
                when (payload.action) {
                    ExcavationActionPayload.ACTION_DIG -> be.handleDig(player, payload.cellX, payload.cellY, payload.tool)
                    ExcavationActionPayload.ACTION_EXTRACT -> be.handleExtractEarly(player)
                    ExcavationActionPayload.ACTION_START_NEXT -> be.handleStartNext(player)
                }
            }
        }
    }
}
