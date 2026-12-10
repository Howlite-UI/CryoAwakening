package com.howlite.cryoawakening.client.model.item

import com.geckolib.model.GeoModel
import com.geckolib.renderer.base.GeoRenderState
import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.item.SpinnerItem
import net.minecraft.resources.Identifier

/**
 * Modèle GeckoLib de l'item Aérouage (SpinnerItem).
 */
class SpinnerItemModel : GeoModel<SpinnerItem>() {

    override fun getModelResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("spinner")

    override fun getTextureResource(renderState: GeoRenderState): Identifier =
        CryoAwakening.id("textures/entity/spinner.png")

    override fun getAnimationResource(animatable: SpinnerItem): Identifier =
        CryoAwakening.id("spinner")
}
