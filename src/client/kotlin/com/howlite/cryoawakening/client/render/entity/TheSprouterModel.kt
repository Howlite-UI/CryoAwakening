package com.howlite.cryoawakening.client.render.entity

import com.geckolib.model.GeoModel
import com.geckolib.renderer.base.BoneSnapshots
import com.geckolib.renderer.base.GeoRenderState
import com.geckolib.renderer.base.RenderPassInfo
import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.entity.TheSprouterEntity
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.resources.Identifier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * TheSprouterModel
 *
 * Modèle GeckoLib pour The Sprouter avec animations procédurales organiques :
 * - Démarche douce à 6 pattes en trépied alterné (style Sniffer).
 * - Long cou et museau allongé qui s'inclinent gracieusement vers le sol pour semer les spores.
 * - Oreilles tombantes et antennes-feuilles qui rebondissent et frémissent doucement.
 * - Jardin de fougères & bourgeons lumineux sur le dos qui ondule dans la brise et secoue son pollen au semis.
 */
class TheSprouterModel : GeoModel<TheSprouterEntity>() {

    override fun getModelResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("the_sprouter")

    override fun getTextureResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("textures/entity/the_sprouter.png")

    override fun getAnimationResource(animatable: TheSprouterEntity): Identifier =
        CryoAwakening.id("the_sprouter")

    fun setCustomAnimations(
        renderPassInfo: RenderPassInfo<LivingEntityRenderState>,
        boneSnapshots: BoneSnapshots
    ) {
        val state = renderPassInfo.renderState()
        val walkPos = state.walkAnimationPos
        val walkSpeed = state.walkAnimationSpeed.coerceIn(0.0f, 1.0f)
        val age = state.ageInTicks

        val netHeadYawDeg = renderPassInfo.getOrDefaultGeckolibData(TheSprouterRenderer.NET_HEAD_YAW, 0.0f) ?: 0.0f
        val headPitchDeg = renderPassInfo.getOrDefaultGeckolibData(TheSprouterRenderer.HEAD_PITCH, 0.0f) ?: 0.0f
        val sproutProgress = renderPassInfo.getOrDefaultGeckolibData(TheSprouterRenderer.SPROUT_PROGRESS, 0.0f) ?: 0.0f

        val lookYawRad = Math.toRadians(netHeadYawDeg.toDouble()).toFloat().coerceIn(-0.6f, 0.6f)
        val lookPitchRad = Math.toRadians(headPitchDeg.toDouble()).toFloat().coerceIn(-0.35f, 0.45f)

        // Courbe fluide d'inclinaison du museau lors du semis (0 -> 1 -> 0)
        val sproutEnv = sin(sproutProgress * PI.toFloat()).coerceIn(0.0f, 1.0f)
        val sniffNuzzle = sin(sproutProgress * PI.toFloat() * 5.0f) * 0.14f * sproutEnv
        // En GeckoLib, rotation X négative incline le museau (-Z) vers le bas
        val sproutDipPitch = -0.44f * sproutEnv

        // 1. Corps-jardin plat : démarche calme + respiration + léger frisson de semis
        val gaitFreq = 0.68f
        val walkSin = sin(walkPos * gaitFreq)
        val walkCos = cos(walkPos * gaitFreq)
        val idleBreath = sin(age * 0.08f) * 0.25f
        val bodyRoll = walkSin * walkSpeed * 0.048f + sin(sproutProgress * PI.toFloat() * 6.0f) * 0.035f * sproutEnv
        val bodyBob = abs(walkSin) * walkSpeed * 0.42f + idleBreath

        boneSnapshots.get("body").ifPresent { body ->
            body.setTranslation(0.0f, bodyBob - 0.8f * sproutEnv, 0.0f)
            body.setRotation(-0.06f * sproutEnv, 0.0f, bodyRoll)
        }

        // 2. Tête & long museau doux
        val headBob = cos(walkPos * gaitFreq * 2.0f) * walkSpeed * 0.04f + sin(age * 0.08f - 0.5f) * 0.035f
        boneSnapshots.get("head").ifPresent { head ->
            head.setRotation(
                -lookPitchRad * (1.0f - sproutEnv) + sproutDipPitch + headBob + sniffNuzzle * 0.4f,
                -lookYawRad * (1.0f - sproutEnv * 0.5f) + sniffNuzzle,
                -bodyRoll * 0.45f
            )
            head.setTranslation(0.0f, -0.7f * sproutEnv, -0.5f * sproutEnv)
        }

        // 3. Oreilles tombantes souples façon Sniffer
        val earFlop = sin(walkPos * gaitFreq * 2.0f) * walkSpeed * 0.14f + sin(age * 0.11f) * 0.05f + sproutEnv * 0.12f
        boneSnapshots.get("ear_left").ifPresent { it.setRotation(0.0f, 0.0f, earFlop) }
        boneSnapshots.get("ear_right").ifPresent { it.setRotation(0.0f, 0.0f, -earFlop) }

        // 4. Antennes-feuilles sur la tête : léger frémissement végétal
        val hornSway = sin(age * 0.14f) * 0.08f + walkSin * walkSpeed * 0.10f
        boneSnapshots.get("horn_left").ifPresent { it.setRotation(hornSway, 0.0f, hornSway * 0.5f) }
        boneSnapshots.get("horn_right").ifPresent { it.setRotation(-hornSway, 0.0f, -hornSway * 0.5f) }

        // 5. Jardin dorsal de fougères et fleurs lumineuses : ondule dans la brise et frémit au semis !
        val gardenSwayX = sin(age * 0.10f) * 0.04f + sin(sproutProgress * PI.toFloat() * 8.0f) * 0.07f * sproutEnv
        val gardenSwayZ = cos(age * 0.09f) * 0.04f + walkSin * walkSpeed * 0.05f
        boneSnapshots.get("back_garden").ifPresent { garden ->
            garden.setRotation(gardenSwayX, 0.0f, gardenSwayZ)
        }

        // 6. Démarche en trépied alterné sur les 6 pattes
        val swingAmp = 0.44f * walkSpeed
        val liftA = (walkCos * walkSpeed * 0.85f).coerceAtLeast(0.0f)
        val liftB = (-walkCos * walkSpeed * 0.85f).coerceAtLeast(0.0f)
        val angleA = walkSin * swingAmp
        val angleB = -walkSin * swingAmp

        boneSnapshots.get("leg_front_left").ifPresent { it.setRotation(angleA, 0.0f, 0.0f); it.setTranslation(0.0f, liftA, 0.0f) }
        boneSnapshots.get("leg_mid_right").ifPresent { it.setRotation(angleA, 0.0f, 0.0f); it.setTranslation(0.0f, liftA, 0.0f) }
        boneSnapshots.get("leg_back_left").ifPresent { it.setRotation(angleA, 0.0f, 0.0f); it.setTranslation(0.0f, liftA, 0.0f) }

        boneSnapshots.get("leg_front_right").ifPresent { it.setRotation(angleB, 0.0f, 0.0f); it.setTranslation(0.0f, liftB, 0.0f) }
        boneSnapshots.get("leg_mid_left").ifPresent { it.setRotation(angleB, 0.0f, 0.0f); it.setTranslation(0.0f, liftB, 0.0f) }
        boneSnapshots.get("leg_back_right").ifPresent { it.setRotation(angleB, 0.0f, 0.0f); it.setTranslation(0.0f, liftB, 0.0f) }
    }
}
