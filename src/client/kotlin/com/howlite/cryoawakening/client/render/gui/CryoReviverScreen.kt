package com.howlite.cryoawakening.client.render.gui

import com.howlite.cryoawakening.recipe.CryoReviverRecipes
import com.howlite.cryoawakening.screen.CryoReviverMenu
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.util.ARGB
import net.minecraft.world.entity.player.Inventory
import kotlin.math.sin

/**
 * CryoReviverScreen
 *
 * Interface interactive du Bio-Réanimateur Éolien :
 * - Jauge verticale de Vent (cyan lumineux + tooltip exact)
 * - Emplacements Spécimen (haut) & Catalyseur (bas) -> Hélice bio-éolienne animée -> Sortie vivante
 * - Couleur d'accent dynamique adaptée à l'espèce en cours de réanimation (Lilas, Lumesh, Rimebloom, Thawer, Sprouter)
 */
class CryoReviverScreen(
    menu: CryoReviverMenu,
    playerInventory: Inventory,
    title: Component
) : AbstractContainerScreen<CryoReviverMenu>(menu, playerInventory, title, 176, 176) {

    override fun init() {
        super.init()
        titleLabelX = 8
        titleLabelY = 6
        inventoryLabelX = 8
        inventoryLabelY = 83
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        val gx = leftPos
        val gy = topPos
        val time = (System.currentTimeMillis() % 100000L) / 1000.0f

        // 1. Cadre principal Cryo Slate
        renderPanelFrame(graphics, gx, gy, imageWidth, imageHeight)

        // 2. Jauge verticale d'énergie Vent (x+14, y+19, 14x52)
        renderWindGauge(graphics, gx + 14, gy + 19, 14, 52, time)

        // 3. Connecteurs & Chambre d'hélice bio-éolienne (x+68..131, y+22..68)
        renderBioHelixChamber(graphics, gx, gy, time)

        // 4. Indicateur de statut compact sous les slots
        renderStatusChip(graphics, gx + 70, gy + 66, 62, 13)

        // 5. Rendu standard des slots, items et titres
        super.extractRenderState(graphics, mouseX, mouseY, partialTick)
    }

    override fun extractLabels(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        graphics.text(font, title, titleLabelX, titleLabelY, 0xFFE6F4FF.toInt(), false)
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF94A3B8.toInt(), false)
    }

    override fun extractTooltip(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        super.extractTooltip(graphics, mouseX, mouseY)

        // Tooltip de la jauge de Vent
        if (isHovering(13, 18, 16, 54, mouseX.toDouble(), mouseY.toDouble())) {
            val text = Component.translatable(
                "gui.cryo-awakening.cryo_reviver.wind",
                "%,d".format(menu.wind),
                "%,d".format(menu.windCapacity)
            )
            graphics.setTooltipForNextFrame(font, text, mouseX, mouseY)
        }
    }

    private fun renderPanelFrame(graphics: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) {
        graphics.fill(RenderPipelines.GUI, x, y, x + w, y + h, 0xF2151C24.toInt())
        graphics.outline(x, y, w, h, 0xFF0A0E12.toInt())
        graphics.outline(x + 1, y + 1, w - 2, h - 2, 0xFF3E4E5E.toInt())
        graphics.horizontalLine(x + 2, x + w - 3, y + 2, 0xFF566B7D.toInt())
        graphics.horizontalLine(x + 2, x + w - 3, y + h - 3, 0xFF0E141A.toInt())

        // Encadrés des 3 slots machine
        drawSlotBox(graphics, x + 47, y + 23, 0xFF818CF8.toInt()) // Spécimen
        drawSlotBox(graphics, x + 47, y + 51, 0xFFF59E0B.toInt()) // Catalyseur
        drawSlotBox(graphics, x + 135, y + 37, 0xFF34D399.toInt()) // Sortie

        // Inventaire joueur (3×9 + hotbar)
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                drawSlotBox(graphics, x + 7 + col * 18, y + 93 + row * 18, 0xFF2B3744.toInt())
            }
        }
        for (col in 0 until 9) {
            drawSlotBox(graphics, x + 7 + col * 18, y + 151, 0xFF2B3744.toInt())
        }
    }

    private fun drawSlotBox(graphics: GuiGraphicsExtractor, x: Int, y: Int, borderCol: Int) {
        graphics.fill(RenderPipelines.GUI, x, y, x + 18, y + 18, 0xFF0E141B.toInt())
        graphics.outline(x, y, 18, 18, borderCol)
        graphics.horizontalLine(x + 1, x + 16, y + 1, 0xFF090D12.toInt())
    }

    private fun renderWindGauge(graphics: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, time: Float) {
        graphics.fill(RenderPipelines.GUI, x, y, x + w, y + h, 0xFF0B1118.toInt())
        graphics.outline(x, y, w, h, 0xFF32475B.toInt())

        val ratio = menu.getWindRatio()
        val innerH = h - 4
        val fillH = (innerH * ratio).toInt().coerceIn(0, innerH)

        if (fillH > 0) {
            val topY = y + h - 2 - fillH
            // Dégradé vertical de Vent (bleu profond -> cyan lumineux)
            for (dy in 0 until fillH) {
                val t = 1.0f - (dy.toFloat() / innerH.toFloat())
                val pulse = 0.85f + 0.15f * sin(time * 4.5f - dy * 0.25f)
                val r = ((28 + t * 55) * pulse).toInt().coerceIn(0, 255)
                val g = ((145 + t * 95) * pulse).toInt().coerceIn(0, 255)
                val b = ((210 + t * 45) * pulse).toInt().coerceIn(0, 255)
                graphics.horizontalLine(x + 2, x + w - 3, topY + dy, ARGB.color(255, r, g, b))
            }
            // Reflet de crête en haut de la colonne de vent
            graphics.horizontalLine(x + 2, x + w - 3, topY, 0xFFCFFAFE.toInt())
        }

        // Graduations techniques discrètes
        for (i in 1..3) {
            val gy = y + (h * i) / 4
            graphics.horizontalLine(x + 2, x + 5, gy, 0x88101822.toInt())
        }
    }

    private fun renderBioHelixChamber(graphics: GuiGraphicsExtractor, gx: Int, gy: Int, time: Float) {
        val accentRgb = CryoReviverRecipes.RECIPES.getOrNull(menu.recipeIndex)?.accentRgb ?: 0x3EF7BE
        val ratio = menu.getReviveRatio()
        val active = menu.isReviving

        // Tuyaux fins reliant Spécimen (65,32) et Catalyseur (65,60) à la chambre centrale
        val pipeCol = if (active) (0xFF000000.toInt() or accentRgb) else 0xFF2B3A4A.toInt()
        graphics.horizontalLine(gx + 65, gx + 71, gy + 32, pipeCol)
        graphics.horizontalLine(gx + 65, gx + 71, gy + 60, pipeCol)
        graphics.verticalLine(gx + 71, gy + 32, gy + 60, pipeCol)
        graphics.horizontalLine(gx + 128, gx + 134, gy + 46, if (ratio > 0.85f) pipeCol else 0xFF2B3A4A.toInt())

        // Fenêtre de chambre bio-éolienne (x+72..128, y+22..62)
        val cx = gx + 72
        val cy = gy + 24
        val cw = 56
        val ch = 38
        graphics.fill(RenderPipelines.GUI, cx, cy, cx + cw, cy + ch, 0xFF0B131B.toInt())
        graphics.outline(cx, cy, cw, ch, if (active) (0xCC000000.toInt() or accentRgb) else 0xFF2B3A4A.toInt())

        // Hélice pixel-art double brin (s'illumine progressivement de gauche à droite selon ratio)
        val steps = 24
        val activeSteps = (steps * ratio).toInt()
        val ar = (accentRgb ushr 16) and 0xFF
        val ag = (accentRgb ushr 8) and 0xFF
        val ab = accentRgb and 0xFF

        for (i in 0 until steps) {
            val px = cx + 4 + i * 2
            val phase = i * 0.45f - (if (active) time * 5.0f else time * 1.1f)
            val s1 = sin(phase)
            val s2 = sin(phase + Math.PI.toFloat())
            val y1 = cy + ch / 2 + (s1 * 11.0f).toInt()
            val y2 = cy + ch / 2 + (s2 * 11.0f).toInt()

            val lit = active && i <= activeSteps
            val col1 = if (lit) ARGB.color(255, ar, ag, ab) else 0xFF1F3040.toInt()
            val col2 = if (lit) ARGB.color(255, minOf(255, ar + 50), minOf(255, ag + 50), minOf(255, ab + 50)) else 0xFF1A2836.toInt()

            // Barreau d'ADN reliant les 2 brins tous les 3 pas
            if (i % 3 == 0) {
                val rungCol = if (lit) ARGB.color(140, ar, ag, ab) else 0x55223344
                graphics.verticalLine(px, minOf(y1, y2), maxOf(y1, y2), rungCol)
            }
            graphics.fill(RenderPipelines.GUI, px, y1 - 1, px + 2, y1 + 1, col1)
            graphics.fill(RenderPipelines.GUI, px, y2 - 1, px + 2, y2 + 1, col2)
        }
    }

    private fun renderStatusChip(graphics: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) {
        val (text, color) = when (menu.statusCode) {
            CryoReviverMenu.STATUS_REVIVING -> {
                val pct = (menu.getReviveRatio() * 100.0f).toInt().coerceIn(0, 100)
                Pair(Component.literal("$pct%"), 0xFF5CFFD0.toInt())
            }
            CryoReviverMenu.STATUS_NO_WIND -> {
                Pair(Component.translatable("gui.cryo-awakening.cryo_reviver.status_no_wind"), 0xFFF87171.toInt())
            }
            CryoReviverMenu.STATUS_OUTPUT_FULL -> {
                Pair(Component.translatable("gui.cryo-awakening.cryo_reviver.status_full"), 0xFFFBBF24.toInt())
            }
            else -> {
                Pair(Component.translatable("gui.cryo-awakening.cryo_reviver.status_idle"), 0xFF7D93A8.toInt())
            }
        }
        graphics.centeredText(font, text, x + w / 2, y + 2, color)
    }
}
