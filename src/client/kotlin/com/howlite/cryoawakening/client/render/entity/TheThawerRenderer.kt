package com.howlite.cryoawakening.client.render.entity

import com.geckolib.constant.dataticket.DataTicket
import com.geckolib.renderer.GeoEntityRenderer
import com.geckolib.renderer.base.BoneSnapshots
import com.geckolib.renderer.base.RenderPassInfo
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer
import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.entity.TheThawerEntity
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.resources.Identifier
import net.minecraft.util.Mth

/**
 * TheThawerRenderer
 *
 * Renderer GeckoLib pour The Thawer avec couche émissive dédiée (`the_thawer_glowmask.png`)
 * illuminant ses épines cristallines dorsales, ses crêtes de tête et les pointes incandescentes de ses défenses.
 */
class TheThawerRenderer(
    context: EntityRendererProvider.Context
) : GeoEntityRenderer<TheThawerEntity, LivingEntityRenderState>(context, TheThawerModel()) {

    init {
        shadowRadius = 1.15f
        withRenderLayer(object : AutoGlowingGeoLayer<TheThawerEntity, Void, LivingEntityRenderState>(this) {
            override fun getTextureResource(renderState: LivingEntityRenderState): Identifier =
                GLOWMASK_TEXTURE
        })
    }

    companion object {
        private val GLOWMASK_TEXTURE: Identifier = CryoAwakening.id("textures/entity/the_thawer_glowmask.png")

        val NET_HEAD_YAW: DataTicket<Float> =
            DataTicket.create("the_thawer_net_head_yaw", Float::class.javaObjectType)

        val HEAD_PITCH: DataTicket<Float> =
            DataTicket.create("the_thawer_head_pitch", Float::class.javaObjectType)

        val THAW_PROGRESS: DataTicket<Float> =
            DataTicket.create("the_thawer_thaw_progress", Float::class.javaObjectType)
    }

    override fun addRenderData(
        animatable: TheThawerEntity,
        extraData: Void?,
        state: LivingEntityRenderState,
        partialTick: Float
    ) {
        super.addRenderData(animatable, extraData, state, partialTick)

        val bodyYaw = Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot)
        val headYaw = Mth.rotLerp(partialTick, animatable.yHeadRotO, animatable.yHeadRot)
        val netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw)
        val headPitch = Mth.rotLerp(partialTick, animatable.xRotO, animatable.xRot)

        val thawTicks = animatable.thawAnimTicks
        val thawProgress = if (thawTicks > 0) {
            (1.0f - ((thawTicks - partialTick) / TheThawerEntity.THAW_DURATION_TICKS.toFloat())).coerceIn(0.0f, 1.0f)
        } else {
            0.0f
        }

        state.addGeckolibData(NET_HEAD_YAW, netHeadYaw)
        state.addGeckolibData(HEAD_PITCH, headPitch)
        state.addGeckolibData(THAW_PROGRESS, thawProgress)
    }

    override fun adjustModelBonesForRender(
        renderPassInfo: RenderPassInfo<LivingEntityRenderState>,
        boneSnapshots: BoneSnapshots
    ) {
        super.adjustModelBonesForRender(renderPassInfo, boneSnapshots)
        (model as TheThawerModel).setCustomAnimations(renderPassInfo, boneSnapshots)
    }
}
