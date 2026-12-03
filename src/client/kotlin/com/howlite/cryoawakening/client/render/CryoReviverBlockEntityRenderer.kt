package com.howlite.cryoawakening.client.render

import com.geckolib.constant.dataticket.DataTicket
import com.howlite.cryoawakening.block.CryoReviverBlock
import com.howlite.cryoawakening.block.entity.CryoReviverBlockEntity
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState
import net.minecraft.client.renderer.feature.ModelFeatureRenderer
import net.minecraft.client.renderer.item.ItemModelResolver
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.client.renderer.state.level.CameraRenderState
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.phys.Vec3
import kotlin.math.sin

class CryoReviverRenderState : BlockEntityRenderState() {
    val itemState: ItemStackRenderState = ItemStackRenderState()
    var isActive: Boolean = false
    var reviveRatio: Float = 0.0f
    var light: Int = 15728880

    private val geckolibDataMap: MutableMap<DataTicket<*>, Any> = HashMap()
    override fun getDataMap(): MutableMap<DataTicket<*>, Any> = geckolibDataMap
}

/**
 * CryoReviverBlockEntityRenderer
 *
 * Fait léviter et tourner en 3D le spécimen en cours de réanimation (ou la pousse/œuf terminé)
 * directement au cœur de la chambre vitrée du Bio-Réanimateur Éolien.
 */
class CryoReviverBlockEntityRenderer(context: BlockEntityRendererProvider.Context) :
    BlockEntityRenderer<CryoReviverBlockEntity, CryoReviverRenderState> {

    private val itemModelResolver: ItemModelResolver = context.itemModelResolver()

    override fun createRenderState(): CryoReviverRenderState = CryoReviverRenderState()

    override fun extractRenderState(
        blockEntity: CryoReviverBlockEntity,
        state: CryoReviverRenderState,
        partialTicks: Float,
        cameraPosition: Vec3,
        breakProgress: ModelFeatureRenderer.CrumblingOverlay?
    ) {
        super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress)
        state.itemState.clear()

        val displayStack = blockEntity.getDisplayStack()
        val level = blockEntity.level
        state.isActive = blockEntity.blockState.getValue(CryoReviverBlock.ACTIVE)
        state.reviveRatio = if (blockEntity.reviveTimeTotal > 0) {
            (blockEntity.reviveTime.toFloat() / blockEntity.reviveTimeTotal.toFloat()).coerceIn(0.0f, 1.0f)
        } else 0.0f

        if (!displayStack.isEmpty) {
            itemModelResolver.updateForTopItem(
                state.itemState,
                displayStack,
                ItemDisplayContext.GROUND,
                level,
                null,
                blockEntity.blockPos.asLong().toInt()
            )
        }

        if (level != null) {
            val skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, blockEntity.blockPos.above())
            val blockLight = maxOf(
                if (state.isActive) 14 else 6,
                level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, blockEntity.blockPos)
            )
            state.light = (skyLight shl 20) or (blockLight shl 4)
        }
    }

    override fun submit(
        state: CryoReviverRenderState,
        poseStack: PoseStack,
        submitNodeCollector: SubmitNodeCollector,
        camera: CameraRenderState
    ) {
        if (state.itemState.isEmpty) return

        val timeSec = (System.currentTimeMillis() % 360000L) / 1000.0f
        val spinSpeed = if (state.isActive) 115.0f else 32.0f
        val bobAmp = if (state.isActive) 0.045f else 0.022f
        val bobY = sin(timeSec * (if (state.isActive) 4.2f else 2.0f)) * bobAmp

        poseStack.pushPose()
        // Centre de la chambre vitrée (entre y=5/16 et y=14/16)
        poseStack.translate(0.5, 0.50 + bobY.toDouble(), 0.5)
        poseStack.mulPose(Axis.YP.rotationDegrees((timeSec * spinSpeed) % 360.0f))

        val scale = if (state.isActive) 0.68f + sin(timeSec * 6.0f) * 0.03f else 0.62f
        poseStack.scale(scale, scale, scale)

        state.itemState.submit(
            poseStack,
            submitNodeCollector,
            state.light,
            OverlayTexture.NO_OVERLAY,
            0
        )
        poseStack.popPose()
    }
}
