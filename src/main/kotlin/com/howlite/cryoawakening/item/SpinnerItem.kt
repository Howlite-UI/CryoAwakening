package com.howlite.cryoawakening.item

import com.geckolib.animatable.GeoItem
import com.geckolib.animatable.client.GeoRenderProvider
import com.geckolib.animatable.instance.AnimatableInstanceCache
import com.geckolib.animatable.manager.AnimatableManager
import com.geckolib.util.GeckoLibUtil
import com.howlite.cryoawakening.entity.ModEntities
import com.howlite.cryoawakening.entity.SpinnerEntity
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemUseAnimation
import net.minecraft.world.level.Level
import java.util.function.Consumer

/**
 * SpinnerItem (Aérouage)
 *
 * Gadget mécanique inspiré de l'Aérouage (Spinner) de Zelda: Twilight Princess.
 * - Clic droit à pied : déploie l'Aérouage sous le joueur en conservant 100% de son inertie.
 * - Clic droit en étant déjà monté : déclenche un boost tournoyant (avec léger cooldown).
 * - L'item reste dans l'inventaire et ne consomme pas de durabilité.
 */
class SpinnerItem(properties: Properties) : Item(properties), GeoItem {

    private val cache: AnimatableInstanceCache = GeckoLibUtil.createInstanceCache(this)

    companion object {
        @JvmField
        var RENDER_PROVIDER: GeoRenderProvider? = null
    }

    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar) {
        // Animation gérée procéduralement dans SpinnerItemRenderer
    }

    override fun getAnimatableInstanceCache(): AnimatableInstanceCache = cache

    override fun createGeoRenderer(consumer: Consumer<GeoRenderProvider>) {
        RENDER_PROVIDER?.let { consumer.accept(it) }
    }

    override fun getUseAnimation(stack: ItemStack): ItemUseAnimation = ItemUseAnimation.NONE

    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResult {
        val currentVehicle = player.vehicle
        if (currentVehicle is SpinnerEntity) {
            if (level.isClientSide && currentVehicle.isLocalInstanceAuthoritative) {
                currentVehicle.triggerBoost()
            }
            return InteractionResult.SUCCESS
        }

        if (level.isClientSide) {
            // Capture l'inertie RÉELLE du joueur côté client avant que startRiding ne la remette à zéro
            SpinnerEntity.captureClientLaunchInertia(player.deltaMovement, player.yRot)
        } else {
            val spinner = SpinnerEntity(ModEntities.SPINNER, level)
            spinner.setPos(player.x, player.y + 0.02, player.z)
            spinner.yRot = player.yRot
            spinner.yBodyRot = player.yRot
            spinner.setOldPosAndRot()
            level.addFreshEntity(spinner)
            player.startRiding(spinner, true, false)
            player.cooldowns.addCooldown(player.getItemInHand(hand), 8)
        }

        return InteractionResult.SUCCESS
    }
}
