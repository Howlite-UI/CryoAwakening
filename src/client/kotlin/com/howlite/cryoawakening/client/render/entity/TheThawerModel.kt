package com.howlite.cryoawakening.client.render.entity

import com.geckolib.model.GeoModel
import com.geckolib.renderer.base.BoneSnapshots
import com.geckolib.renderer.base.GeoRenderState
import com.geckolib.renderer.base.RenderPassInfo
import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.entity.TheThawerEntity
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.resources.Identifier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * TheThawerModel
 *
 * Modèle GeckoLib pour The Thawer avec animations procédurales riches style Sniffer :
 * - Démarche lourde à 6 pattes en trépied alterné (avant-gauche + milieu-droit + arrière-gauche vs opposé).
 * - Roulement pesant du corps massif, respiration lente et balancement souple de la queue & de la toison rouille.
 * - Animation dédiée de dégel : baisse la tête au ras du sol et balaie de gauche à droite avec ses défenses incandescentes !
 */
class TheThawerModel : GeoModel<TheThawerEntity>() {

    override fun getModelResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("the_thawer")

    override fun getTextureResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("textures/entity/the_thawer.png")

    override fun getAnimationResource(animatable: TheThawerEntity): Identifier =
        CryoAwakening.id("the_thawer")

    fun setCustomAnimations(
        renderPassInfo: RenderPassInfo<LivingEntityRenderState>,
        boneSnapshots: BoneSnapshots
    ) {
        val state = renderPassInfo.renderState()
        val walkPos = state.walkAnimationPos
        val walkSpeed = state.walkAnimationSpeed.coerceIn(0.0f, 1.0f)
        val age = state.ageInTicks

        val netHeadYawDeg = renderPassInfo.getOrDefaultGeckolibData(TheThawerRenderer.NET_HEAD_YAW, 0.0f) ?: 0.0f
        val headPitchDeg = renderPassInfo.getOrDefaultGeckolibData(TheThawerRenderer.HEAD_PITCH, 0.0f) ?: 0.0f
        val thawProgress = renderPassInfo.getOrDefaultGeckolibData(TheThawerRenderer.THAW_PROGRESS, 0.0f) ?: 0.0f

        val lookYawRad = Math.toRadians(netHeadYawDeg.toDouble()).toFloat().coerceIn(-0.55f, 0.55f)
        val lookPitchRad = Math.toRadians(headPitchDeg.toDouble()).toFloat().coerceIn(-0.35f, 0.45f)

        // Courbe fluide d'abaissement des défenses pendant le dégel (0 -> 1 -> 0)
        // Note GeckoLib : autour de +X, une rotation négative baisse le museau (-Z) vers le sol.
        val thawEnvelope = sin(thawProgress * PI.toFloat()).coerceIn(0.0f, 1.0f)
        val plowSweepYaw = sin(thawProgress * PI.toFloat() * 4.0f) * 0.24f * thawEnvelope
        val plowPitch = -0.50f * thawEnvelope

        // 1. Corps massif : respiration lente + roulis lourd pendant la marche + légère plongée vers l'avant au dégel
        val gaitFreq = 0.65f
        val walkSin = sin(walkPos * gaitFreq)
        val walkCos = cos(walkPos * gaitFreq)
        val idleBreath = sin(age * 0.07f) * 0.28f
        val bodyRoll = walkSin * walkSpeed * 0.055f
        val bodyBob = abs(walkSin) * walkSpeed * 0.45f + idleBreath
        val bodyThawDip = -1.2f * thawEnvelope
        val bodyThawPitch = -0.08f * thawEnvelope

        boneSnapshots.get("body").ifPresent { body ->
            body.setTranslation(0.0f, bodyBob + bodyThawDip, 0.0f)
            body.setRotation(bodyThawPitch, 0.0f, bodyRoll)
        }

        // 2. Tête lourde, museau et défenses chauffantes
        val headIdleNod = sin(age * 0.07f - 0.6f) * 0.03f
        val headWalkBob = cos(walkPos * gaitFreq * 2.0f) * walkSpeed * 0.035f
        boneSnapshots.get("head").ifPresent { head ->
            head.setRotation(
                -lookPitchRad * (1.0f - thawEnvelope) + plowPitch + headIdleNod + headWalkBob,
                -lookYawRad * (1.0f - thawEnvelope * 0.6f) + plowSweepYaw,
                -bodyRoll * 0.5f
            )
            head.setTranslation(0.0f, -0.8f * thawEnvelope, -0.4f * thawEnvelope)
        }

        // 3. Mâchoire inférieure : s'entrouvre doucement pour souffler la vapeur
        val breathOpen = ((sin(age * 0.14f) - 0.7f).coerceAtLeast(0.0f)) * 0.25f
        val thawJaw = 0.14f * thawEnvelope
        boneSnapshots.get("jaw").ifPresent { jaw ->
            jaw.setRotation(-(breathOpen + thawJaw), 0.0f, 0.0f)
        }

        // 4. Queue épaisse : balancement paisible & contrepoids de marche
        val tailSwayY = sin(age * 0.08f) * 0.09f - walkSin * walkSpeed * 0.18f
        val tailSwayX = cos(age * 0.06f) * 0.04f
        boneSnapshots.get("tail").ifPresent { tail ->
            tail.setRotation(tailSwayX, tailSwayY, 0.0f)
        }

        // 5. Toison pendante rouille : léger flottement de lourde fourrure pendant la marche
        val furSwing = walkCos * walkSpeed * 0.06f + sin(age * 0.09f) * 0.015f
        boneSnapshots.get("coat_left").ifPresent { it.setRotation(0.0f, 0.0f, furSwing) }
        boneSnapshots.get("coat_right").ifPresent { it.setRotation(0.0f, 0.0f, -furSwing) }

        // 6. Démarche lourde en trépied alterné sur les 6 pattes (style Sniffer !)
        val swingAmp = 0.42f * walkSpeed
        val liftA = (walkCos * walkSpeed * 0.85f).coerceAtLeast(0.0f)
        val liftB = (-walkCos * walkSpeed * 0.85f).coerceAtLeast(0.0f)

        // Trépied A : front_left + mid_right + back_left
        val angleA = walkSin * swingAmp
        boneSnapshots.get("leg_front_left").ifPresent {
            it.setRotation(angleA, 0.0f, 0.0f)
            it.setTranslation(0.0f, liftA, 0.0f)
        }
        boneSnapshots.get("leg_mid_right").ifPresent {
            it.setRotation(angleA, 0.0f, 0.0f)
            it.setTranslation(0.0f, liftA, 0.0f)
        }
        boneSnapshots.get("leg_back_left").ifPresent {
            it.setRotation(angleA, 0.0f, 0.0f)
            it.setTranslation(0.0f, liftA, 0.0f)
        }

        // Trépied B : front_right + mid_left + back_right
        val angleB = -walkSin * swingAmp
        boneSnapshots.get("leg_front_right").ifPresent {
            it.setRotation(angleB, 0.0f, 0.0f)
            it.setTranslation(0.0f, liftB, 0.0f)
        }
        boneSnapshots.get("leg_mid_left").ifPresent {
            it.setRotation(angleB, 0.0f, 0.0f)
            it.setTranslation(0.0f, liftB, 0.0f)
        }
        boneSnapshots.get("leg_back_right").ifPresent {
            it.setRotation(angleB, 0.0f, 0.0f)
            it.setTranslation(0.0f, liftB, 0.0f)
        }
    }
}
