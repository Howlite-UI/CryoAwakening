package com.howlite.cryoawakening.client.render.entity

import com.geckolib.model.GeoModel
import com.geckolib.renderer.base.GeoRenderState
import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.entity.SpinnerEntity
import net.minecraft.resources.Identifier

/**
 * Modèle GeckoLib de l'entité Aérouage (SpinnerEntity).
 */
class SpinnerEntityModel : GeoModel<SpinnerEntity>() {

    override fun getModelResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("spinner")

    override fun getTextureResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("textures/entity/spinner.png")

    override fun getAnimationResource(animatable: SpinnerEntity): Identifier =
        CryoAwakening.id("spinner")
}
