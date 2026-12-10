package com.howlite.cryoawakening.client.render.item

import com.geckolib.animatable.client.GeoRenderProvider
import com.geckolib.renderer.GeoItemRenderer

/**
 * Fournisseur de rendu client GeckoLib pour l'Aérouage (SpinnerItem).
 */
object SpinnerRenderProvider : GeoRenderProvider {

    private val renderer by lazy { SpinnerItemRenderer() }

    override fun getGeoItemRenderer(): GeoItemRenderer<*> {
        return renderer
    }
}
