package com.howlite.cryoawakening.client.render.entity

import com.geckolib.constant.dataticket.DataTicket
import com.geckolib.renderer.GeoEntityRenderer
import com.geckolib.renderer.base.BoneSnapshots
import com.geckolib.renderer.base.RenderPassInfo
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer
import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.entity.TheSprouterEntity
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.resources.Identifier
import net.minecraft.util.Mth

/**
 * TheSprouterRenderer
 *
 * Renderer GeckoLib pour The Sprouter avec couche émissive dédiée (`the_sprouter_glowmask.png`)
 * illuminant ses bourgeons et fleurs bioluminescentes pastel (cyan, or, lilas, menthe) dans les grottes.
 */
class TheSprouterRenderer(
    context: EntityRendererProvider.Context
) : GeoEntityRenderer<TheSprouterEntity, LivingEntityRenderState>(context, TheSprouterModel()) {

    init {
        shadowRadius = 1.1f
        withRenderLayer(object : AutoGlowingGeoLayer<TheSprouterEntity, Void, LivingEntityRenderState>(this) {
            override fun getTextureResource(renderState: LivingEntityRenderState): Identifier =
                GLOWMASK_TEXTURE
        })
    }

    companion object {
        private val GLOWMASK_TEXTURE: Identifier = CryoAwakening.id("textures/entity/the_sprouter_glowmask.png")

        val NET_HEAD_YAW: DataTicket<Float> =
            DataTicket.create("the_sprouter_net_head_yaw", Float::class.javaObjectType)

        val HEAD_PITCH: DataTicket<Float> =
            DataTicket.create("the_sprouter_head_pitch", Float::class.javaObjectType)

        val SPROUT_PROGRESS: DataTicket<Float> =
            DataTicket.create("the_sprouter_sprout_progress", Float::class.javaObjectType)
    }

    override fun addRenderData(
        animatable: TheSprouterEntity,
        extraData: Void?,
        state: LivingEntityRenderState,
        partialTick: Float
    ) {
        super.addRenderData(animatable, extraData, state, partialTick)

        val bodyYaw = Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot)
        val headYaw = Mth.rotLerp(partialTick, animatable.yHeadRotO, animatable.yHeadRot)
        val netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw)
        val headPitch = Mth.rotLerp(partialTick, animatable.xRotO, animatable.xRot)

        val ticks = animatable.sproutAnimTicks
        val sproutProgress = if (ticks > 0) {
            (1.0f - ((ticks - partialTick) / TheSprouterEntity.SPROUT_DURATION_TICKS.toFloat())).coerceIn(0.0f, 1.0f)
        } else {
            0.0f
        }

        state.addGeckolibData(NET_HEAD_YAW, netHeadYaw)
        state.addGeckolibData(HEAD_PITCH, headPitch)
        state.addGeckolibData(SPROUT_PROGRESS, sproutProgress)
    }

    override fun adjustModelBonesForRender(
        renderPassInfo: RenderPassInfo<LivingEntityRenderState>,
        boneSnapshots: BoneSnapshots
    ) {
        super.adjustModelBonesForRender(renderPassInfo, boneSnapshots)
        (model as TheSprouterModel).setCustomAnimations(renderPassInfo, boneSnapshots)
    }
}
