package com.howlite.cryoawakening.client.event

import com.howlite.cryoawakening.entity.SpinnerEntity
import com.howlite.cryoawakening.network.SpinnerActionPayload
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.Minecraft

/**
 * SpinnerClientHandler
 *
 * - Enregistre le callback de synchronisation client -> serveur pour SpinnerEntity.
 * - Capture Espace (saut / bond entre rails muraux) et Clic gauche (boost) en 0 latence
 *   directement sur le client pilote.
 */
object SpinnerClientHandler {

    private var wasJumpDown: Boolean = false
    private var wasAttackDown: Boolean = false

    fun register() {
        SpinnerEntity.CLIENT_SYNC_CALLBACK = { spinner, dismount ->
            ClientPlayNetworking.send(
                SpinnerActionPayload(
                    spinnerId = spinner.id,
                    rideMode = spinner.rideMode,
                    wallFacing = spinner.wallFacing.get3DDataValue(),
                    spinSpeed = spinner.spinSpeed,
                    boostTicks = spinner.boostTicks,
                    railPitch = spinner.railPitch,
                    dismount = dismount
                )
            )
        }

        ClientTickEvents.END_CLIENT_TICK.register { mc: Minecraft ->
            val player = mc.player
            val vehicle = player?.vehicle
            if (player == null || vehicle !is SpinnerEntity || mc.gui.screen() != null) {
                wasJumpDown = false
                wasAttackDown = false
                return@register
            }

            val jumpDown = mc.options.keyJump.isDown
            if (jumpDown && !wasJumpDown) {
                vehicle.triggerJump()
            }
            wasJumpDown = jumpDown

            val attackDown = mc.options.keyAttack.isDown
            if (attackDown && !wasAttackDown) {
                vehicle.triggerBoost()
            }
            wasAttackDown = attackDown
        }
    }
}
