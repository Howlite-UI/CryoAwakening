package com.howlite.cryoawakening.item

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import java.util.function.Consumer

/**
 * IntactSpecimenItem
 *
 * Spécimen fossile intact dégagé via la Table d'Excavation (Flore ou Faune ancienne).
 * Prêt à être réanimé dans le Bio-Réanimateur alimenté au Vent.
 */
class IntactSpecimenItem(
    properties: Properties,
    private val categoryKey: String,
    private val roleKey: String,
    private val accentColor: ChatFormatting
) : Item(properties) {

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun appendHoverText(
        stack: ItemStack,
        context: TooltipContext,
        display: TooltipDisplay,
        builder: Consumer<Component>,
        tooltipFlag: TooltipFlag
    ) {
        builder.accept(CommonComponents.EMPTY)
        builder.accept(Component.translatable(categoryKey).withStyle(accentColor))
        builder.accept(Component.translatable(roleKey).withStyle(ChatFormatting.GRAY))
        super.appendHoverText(stack, context, display, builder, tooltipFlag)
    }
}
