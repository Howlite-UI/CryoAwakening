package com.howlite.cryoawakening.client.compat.jei

import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.ModBlocks
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder
import mezz.jei.api.gui.builder.ITooltipBuilder
import mezz.jei.api.gui.drawable.IDrawable
import mezz.jei.api.gui.ingredient.IRecipeSlotsView
import mezz.jei.api.helpers.IGuiHelper
import mezz.jei.api.recipe.IFocusGroup
import mezz.jei.api.recipe.RecipeIngredientRole
import mezz.jei.api.recipe.category.IRecipeCategory
import mezz.jei.api.recipe.types.IRecipeType
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.util.ARGB
import net.minecraft.world.item.ItemStack
import kotlin.math.sin

/**
 * Catégorie JEI pour le Bio-Réanimateur Éolien (Cryo Reviver).
 */
class CryoReviverRecipeCategory(private val guiHelper: IGuiHelper) : IRecipeCategory<CryoReviverJeiRecipe> {

    companion object {
        val RECIPE_TYPE: IRecipeType<CryoReviverJeiRecipe> =
            IRecipeType.create(CryoAwakening.id("cryo_reviver"), CryoReviverJeiRecipe::class.java)
    }

    private val icon: IDrawable = guiHelper.createDrawableItemStack(ItemStack(ModBlocks.CRYO_REVIVER))

    override fun getRecipeType(): IRecipeType<CryoReviverJeiRecipe> = RECIPE_TYPE

    override fun getTitle(): Component = Component.translatable("block.cryo-awakening.cryo_reviver")

    override fun getIcon(): IDrawable = icon

    override fun getWidth(): Int = 152

    override fun getHeight(): Int = 62

    override fun setRecipe(builder: IRecipeLayoutBuilder, recipe: CryoReviverJeiRecipe, focuses: IFocusGroup) {
        // Spécimen Intact (haut)
        builder.addSlot(RecipeIngredientRole.INPUT, 34, 8)
            .addItemStacks(recipe.specimens)

        // Catalyseur (bas)
        builder.addSlot(RecipeIngredientRole.INPUT, 34, 36)
            .addItemStacks(recipe.catalysts)

        // Sortie vivante
        builder.addSlot(RecipeIngredientRole.OUTPUT, 122, 22)
            .add(recipe.output)
    }

    override fun draw(
        recipe: CryoReviverJeiRecipe,
        recipeSlotsView: IRecipeSlotsView,
        graphics: GuiGraphicsExtractor,
        mouseX: Double,
        mouseY: Double
    ) {
        // Fond ardoise Cryo
        graphics.fill(RenderPipelines.GUI, 0, 0, width, height, 0xFF151C24.toInt())
        graphics.outline(0, 0, width, height, 0xFF3E4E5E.toInt())

        // Jauge de Vent remplie (x=6..18, y=5..57)
        graphics.fill(RenderPipelines.GUI, 6, 5, 18, 57, 0xFF0B1118.toInt())
        graphics.outline(6, 5, 12, 52, 0xFF32475B.toInt())
        graphics.fill(RenderPipelines.GUI, 8, 9, 16, 55, 0xFF38BDF8.toInt())
        graphics.horizontalLine(8, 15, 9, 0xFFCFFAFE.toInt())

        // Cadres de slots
        drawSlotFrame(graphics, 33, 7, 0xFF818CF8.toInt())
        drawSlotFrame(graphics, 33, 35, 0xFFF59E0B.toInt())
        drawSlotFrame(graphics, 121, 21, 0xFF34D399.toInt())

        // Chambre d'hélice animée (x=58..112, y=13..49)
        val cx = 58
        val cy = 13
        val cw = 54
        val ch = 36
        val ar = (recipe.accentRgb ushr 16) and 0xFF
        val ag = (recipe.accentRgb ushr 8) and 0xFF
        val ab = recipe.accentRgb and 0xFF

        graphics.fill(RenderPipelines.GUI, cx, cy, cx + cw, cy + ch, 0xFF0B131B.toInt())
        graphics.outline(cx, cy, cw, ch, ARGB.color(200, ar, ag, ab))

        val time = (System.currentTimeMillis() % 10000L) / 1000.0f
        val progress = ((System.currentTimeMillis() / 35L) % 100L) / 100.0f
        val steps = 23
        val litSteps = (steps * progress).toInt()

        for (i in 0 until steps) {
            val px = cx + 4 + i * 2
            val phase = i * 0.45f - time * 4.5f
            val y1 = cy + ch / 2 + (sin(phase) * 10.0f).toInt()
            val y2 = cy + ch / 2 + (sin(phase + Math.PI.toFloat()) * 10.0f).toInt()
            val lit = i <= litSteps
            val c1 = if (lit) ARGB.color(255, ar, ag, ab) else 0xFF1F3040.toInt()
            val c2 = if (lit) ARGB.color(255, minOf(255, ar + 50), minOf(255, ag + 50), minOf(255, ab + 50)) else 0xFF1A2836.toInt()
            graphics.fill(RenderPipelines.GUI, px, y1 - 1, px + 2, y1 + 1, c1)
            graphics.fill(RenderPipelines.GUI, px, y2 - 1, px + 2, y2 + 1, c2)
        }
    }

    private fun drawSlotFrame(graphics: GuiGraphicsExtractor, x: Int, y: Int, border: Int) {
        graphics.fill(RenderPipelines.GUI, x, y, x + 18, y + 18, 0xFF0E141B.toInt())
        graphics.outline(x, y, 18, 18, border)
    }

    override fun getTooltip(
        tooltip: ITooltipBuilder,
        recipe: CryoReviverJeiRecipe,
        recipeSlotsView: IRecipeSlotsView,
        mouseX: Double,
        mouseY: Double
    ) {
        if (mouseX in 5.0..19.0 && mouseY in 4.0..58.0) {
            tooltip.add(Component.translatable("gui.cryo-awakening.cryo_reviver.wind_cost", recipe.windCost))
        } else if (mouseX in 58.0..112.0 && mouseY in 13.0..49.0) {
            val seconds = recipe.reviveTimeTicks / 20.0f
            tooltip.add(Component.translatable("gui.cryo-awakening.cryo_reviver.revive_time", "%.1f".format(seconds)))
        }
    }
}
