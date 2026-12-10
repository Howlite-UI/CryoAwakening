package com.howlite.cryoawakening.client.render.entity

import com.geckolib.constant.dataticket.DataTicket
import com.geckolib.renderer.GeoEntityRenderer
import com.geckolib.renderer.base.BoneSnapshots
import com.geckolib.renderer.base.RenderPassInfo
import com.howlite.cryoawakening.entity.SpinnerEntity
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState

/**
 * SpinnerEntityRenderer
 *
 * Renderer GeckoLib 3D de l'Aérouage :
 * - Intègre l'angle de rotation de manière fluide sans saut de phase quand spinSpeed varie (boost).
 * - Incline le disque sur les pentes 45° et contre les crémaillères murales.
 */
class SpinnerEntityRenderer(
    context: EntityRendererProvider.Context
) : GeoEntityRenderer<SpinnerEntity, LivingEntityRenderState>(context, SpinnerEntityModel()) {

    companion object {
        val SPIN_ANGLE: DataTicket<Float> =
            DataTicket.create("spinner_spin_angle", Float::class.javaObjectType)

        val RIDE_MODE: DataTicket<Int> =
            DataTicket.create("spinner_ride_mode", Int::class.javaObjectType)

        val RAIL_PITCH: DataTicket<Float> =
            DataTicket.create("spinner_rail_pitch", Float::class.javaObjectType)
    }

    private var accumulatedSpin: Float = 0.0f
    private var lastRenderTime: Float = 0.0f

    override fun addRenderData(
        animatable: SpinnerEntity,
        extraData: Void?,
        state: LivingEntityRenderState,
        partialTick: Float
    ) {
        super.addRenderData(animatable, extraData, state, partialTick)
        val now = animatable.tickCount + partialTick
        val dt = (now - lastRenderTime).coerceIn(0.0f, 1.0f)
        lastRenderTime = now
        val spinRate = 0.45f * animatable.spinSpeed.coerceAtLeast(0.15f)
        accumulatedSpin = (accumulatedSpin + dt * spinRate) % (Math.PI.toFloat() * 2.0f)

        state.addGeckolibData(SPIN_ANGLE, accumulatedSpin)
        state.addGeckolibData(RIDE_MODE, animatable.rideMode)
        state.addGeckolibData(RAIL_PITCH, animatable.railPitch)
    }

    override fun adjustModelBonesForRender(
        renderPassInfo: RenderPassInfo<LivingEntityRenderState>,
        boneSnapshots: BoneSnapshots
    ) {
        super.adjustModelBonesForRender(renderPassInfo, boneSnapshots)
        val state = renderPassInfo.renderState()
        val spinAngle = state.getGeckolibData(SPIN_ANGLE) ?: 0.0f
        val railPitch = state.getGeckolibData(RAIL_PITCH) ?: 0.0f
        val rideMode = state.getGeckolibData(RIDE_MODE) ?: SpinnerEntity.MODE_GROUND

        boneSnapshots.get("rotor").ifPresent { bone ->
            bone.setRotY(spinAngle)
        }

        boneSnapshots.get("root").ifPresent { bone ->
            val pitchRad = railPitch * (Math.PI.toFloat() / 180.0f)
            bone.setRotX(pitchRad)
            if (rideMode == SpinnerEntity.MODE_WALL_RAIL) {
                bone.setRotZ(0.22f)
            } else {
                bone.setRotZ(0.0f)
            }
        }
    }
}
