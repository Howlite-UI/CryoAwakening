package com.howlite.cryoawakening.event

import com.howlite.cryoawakening.entity.SpinnerEntity
import com.howlite.cryoawakening.network.SpinnerActionPayload
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking

/**
 * SpinnerServerHandler
 *
 * Reçoit l'état synchronisé du client pilote de l'Aérouage (mode rail/sol, vitesse de rotation,
 * boost, inclinaison et démontage automatique) et met à jour l'entité côté serveur.
 */
object SpinnerServerHandler {

    fun register() {
        PayloadTypeRegistry.serverboundPlay().register(
            SpinnerActionPayload.ID,
            SpinnerActionPayload.CODEC
        )

        ServerPlayNetworking.registerGlobalReceiver(SpinnerActionPayload.ID) { payload, context ->
            val player = context.player()
            val level = player.level()
            val entity = level.getEntity(payload.spinnerId)
            if (entity is SpinnerEntity && entity.firstPassenger == player) {
                context.server().execute {
                    entity.applyClientSync(
                        mode = payload.rideMode,
                        facingId = payload.wallFacing,
                        speed = payload.spinSpeed,
                        boost = payload.boostTicks,
                        pitch = payload.railPitch,
                        dismount = payload.dismount
                    )
                }
            }
        }
    }
}
