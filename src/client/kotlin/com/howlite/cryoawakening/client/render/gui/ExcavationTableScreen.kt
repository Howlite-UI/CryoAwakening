package com.howlite.cryoawakening.client.render.gui

import com.howlite.cryoawakening.excavation.ExcavationGame
import com.howlite.cryoawakening.item.ModItems
import com.howlite.cryoawakening.network.ExcavationActionPayload
import com.howlite.cryoawakening.network.ExcavationSyncPayload
import com.howlite.cryoawakening.screen.ExcavationTableMenu
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.ARGB
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * ExcavationTableScreen
 *
 * Interface interactive de la Table d'Excavation avec mini-jeu de dégagement 10×8
 * façon Souterrain Pokémon :
 * - Clic Gauche sur la grille : creuse avec l'outil sélectionné (Burin Lourd `+` ou Pinceau Fin `1×1`).
 * - Clic Droit sur la grille (ou touches 1 / 2) : alterne instantanément entre Burin et Pinceau.
 * - Barre de fissure dynamique en haut + particules de débris + micro secousse à l'impact.
 * - Bouton Extraire pour sécuriser ses trouvailles avant effondrement, et Suivant pour enchaîner les dalles !
 */
class ExcavationTableScreen(
    menu: ExcavationTableMenu,
    playerInventory: Inventory,
    title: Component
) : AbstractContainerScreen<ExcavationTableMenu>(menu, playerInventory, title, 306, 258) {

    companion object {
        const val BOARD_X: Int = 52
        const val BOARD_Y: Int = 26
        const val CELL_SIZE: Int = 18
        const val BOARD_W: Int = ExcavationGame.WIDTH * CELL_SIZE  // 180
        const val BOARD_H: Int = ExcavationGame.HEIGHT * CELL_SIZE // 144

        const val RIGHT_PANEL_X: Int = 238
        const val RIGHT_PANEL_W: Int = 60

        private val CHISEL_ICON: ItemStack by lazy { ItemStack(ModItems.EXCAVATION_CHISEL) }
        private val BRUSH_ICON: ItemStack by lazy { ItemStack(Items.BRUSH) }

        @Volatile
        var latestSync: ExcavationSyncPayload? = null
    }

    private data class DebrisParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Int,
        var color: Int,
        var life: Int,
        val maxLife: Int
    )

    private var selectedTool: Int = ExcavationGame.TOOL_CHISEL
    private var boardState: ExcavationSyncPayload? = null
    private var shakeTicks: Int = 0
    private var bannerFlashTicks: Int = 0
    private val particles: MutableList<DebrisParticle> = mutableListOf()

    private fun targetPos(): net.minecraft.core.BlockPos {
        return if (menu.blockPos != net.minecraft.core.BlockPos.ZERO) {
            menu.blockPos
        } else {
            boardState?.pos ?: latestSync?.pos ?: menu.blockPos
        }
    }

    override fun init() {
        super.init()
        titleLabelX = BOARD_X
        titleLabelY = 5
        inventoryLabelX = 58
        inventoryLabelY = 166

        val pending = latestSync
        if (pending != null && (pending.pos == menu.blockPos || menu.blockPos == net.minecraft.core.BlockPos.ZERO)) {
            boardState = pending
        }
    }

    fun applySync(payload: ExcavationSyncPayload) {
        if (payload.pos != menu.blockPos && menu.blockPos != net.minecraft.core.BlockPos.ZERO) return
        val prevCrack = boardState?.crack ?: 0
        boardState = payload

        if (payload.lastHitX in 0 until ExcavationGame.WIDTH && payload.lastHitY in 0 until ExcavationGame.HEIGHT) {
            val hitHard = (payload.lastHitFlags and ExcavationSyncPayload.FLAG_HARD_ROCK) != 0
            val hitWon = (payload.lastHitFlags and ExcavationSyncPayload.FLAG_WON) != 0
            val hitCollapsed = (payload.lastHitFlags and ExcavationSyncPayload.FLAG_COLLAPSED) != 0
            val hitUncovered = (payload.lastHitFlags and ExcavationSyncPayload.FLAG_NEWLY_UNCOVERED) != 0

            val isHeavy = (payload.crack - prevCrack) >= 8 || hitHard
            if (isHeavy || hitCollapsed) {
                shakeTicks = if (hitCollapsed) 10 else if (hitHard) 6 else 4
            }
            if (hitUncovered || hitWon || hitCollapsed) {
                bannerFlashTicks = 18
            }

            spawnDebrisBurst(
                cellX = payload.lastHitX,
                cellY = payload.lastHitY,
                slabType = payload.slabType,
                sparkle = hitUncovered || hitWon,
                heavy = isHeavy
            )
        }
    }

    private fun spawnDebrisBurst(cellX: Int, cellY: Int, slabType: Int, sparkle: Boolean, heavy: Boolean) {
        val cx = BOARD_X + cellX * CELL_SIZE + CELL_SIZE * 0.5f
        val cy = BOARD_Y + cellY * CELL_SIZE + CELL_SIZE * 0.5f
        val count = if (sparkle) 18 else if (heavy) 12 else 6
        val baseColor = when {
            sparkle -> 0xFF5CFFD0.toInt()
            slabType == ExcavationGame.SLAB_AMBER -> 0xFF66D9FF.toInt()
            else -> 0xFF8C9AA8.toInt()
        }
        val altColor = when {
            sparkle -> 0xFFFFE57F.toInt()
            slabType == ExcavationGame.SLAB_AMBER -> 0xFFC8F4FF.toInt()
            else -> 0xFF566370.toInt()
        }

        for (i in 0 until count) {
            val angle = Random.nextFloat() * (Math.PI * 2.0).toFloat()
            val speed = 0.8f + Random.nextFloat() * (if (heavy) 2.6f else 1.5f)
            val life = 10 + Random.nextInt(10)
            particles.add(
                DebrisParticle(
                    x = cx + (Random.nextFloat() - 0.5f) * 6.0f,
                    y = cy + (Random.nextFloat() - 0.5f) * 6.0f,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - 1.2f,
                    size = if (Random.nextBoolean()) 3 else 2,
                    color = if (i % 2 == 0) baseColor else altColor,
                    life = life,
                    maxLife = life
                )
            )
        }
    }

    override fun containerTick() {
        super.containerTick()
        if (shakeTicks > 0) shakeTicks--
        if (bannerFlashTicks > 0) bannerFlashTicks--

        // Vérifie si un sync vient d'arriver avant l'ouverture complète
        val latest = latestSync
        if (boardState == null && latest != null && latest.pos == menu.blockPos) {
            boardState = latest
        }

        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx
            p.y += p.vy
            p.vy += 0.24f
            p.life--
            if (p.life <= 0) it.remove()
        }
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        val shakeX = if (shakeTicks > 0) ((shakeTicks % 2) * 2 - 1) * (if (shakeTicks > 5) 2 else 1) else 0
        val shakeY = if (shakeTicks > 0) (((shakeTicks + 1) % 2) * 2 - 1) else 0

        val gx = leftPos
        val gy = topPos

        // 1. Cadre principal de l'établi d'excavation (bois sombre + schiste technique)
        renderPanelFrame(graphics, gx, gy, imageWidth, imageHeight)

        // 2. Colonne gauche : Slots Entrée & Sortie
        renderLeftSlotLabels(graphics, gx, gy)

        // 3. Barre de fissure / stabilité au-dessus de la grille 10×8
        val state = boardState
        renderCrackHeader(graphics, gx + BOARD_X + shakeX, gy + 14 + shakeY, BOARD_W, 10, state)

        // 4. Grille interactive 10×8
        renderExcavationBoard(graphics, gx + BOARD_X + shakeX, gy + BOARD_Y + shakeY, mouseX, mouseY, state)

        // 5. Panneau droit : Outils (Burin / Pinceau), compteur et boutons d'action
        renderRightControlPanel(graphics, gx + RIGHT_PANEL_X, gy + BOARD_Y, mouseX, mouseY, state)

        // 6. Slots d'inventaire + items + titre (standard AbstractContainerScreen)
        super.extractRenderState(graphics, mouseX, mouseY, partialTick)

        // 7. Particules de débris pixel-art par-dessus le plateau
        for (p in particles) {
            val a = ((p.life.toFloat() / p.maxLife.toFloat()) * 255.0f).toInt().coerceIn(0, 255)
            val rgb = p.color and 0x00FFFFFF
            val col = (a shl 24) or rgb
            val px = (gx + p.x).toInt()
            val py = (gy + p.y).toInt()
            graphics.fill(RenderPipelines.GUI, px, py, px + p.size, py + p.size, col)
        }
    }

    override fun extractLabels(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        graphics.text(font, title, titleLabelX, titleLabelY, 0xFFE6F4FF.toInt(), false)
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF94A3B8.toInt(), false)
    }

    private fun renderPanelFrame(graphics: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) {
        // Fond ardoise sombre Cryo
        graphics.fill(RenderPipelines.GUI, x, y, x + w, y + h, 0xF2151C24.toInt())
        // Bordure extérieure biseautée style Minecraft
        graphics.outline(x, y, w, h, 0xFF0A0E12.toInt())
        graphics.outline(x + 1, y + 1, w - 2, h - 2, 0xFF3E4E5E.toInt())
        graphics.horizontalLine(x + 2, x + w - 3, y + 2, 0xFF566B7D.toInt())
        graphics.horizontalLine(x + 2, x + w - 3, y + h - 3, 0xFF0E141A.toInt())

        // Fonds des slots de la colonne gauche (slot 0 entrée, slots 1..3 sortie)
        drawSlotBox(graphics, x + 13, y + 41, highlightBorder = 0xFF38BDF8.toInt())
        for (i in 0 until 3) {
            drawSlotBox(graphics, x + 13, y + 83 + i * 20, highlightBorder = 0xFF2EE8A5.toInt())
        }

        // Fonds de l'inventaire joueur (3×9 + hotbar)
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                drawSlotBox(graphics, x + 57 + col * 18, y + 175 + row * 18, highlightBorder = 0xFF2B3744.toInt())
            }
        }
        for (col in 0 until 9) {
            drawSlotBox(graphics, x + 57 + col * 18, y + 233, highlightBorder = 0xFF2B3744.toInt())
        }
    }

    private fun drawSlotBox(graphics: GuiGraphicsExtractor, x: Int, y: Int, highlightBorder: Int) {
        graphics.fill(RenderPipelines.GUI, x, y, x + 18, y + 18, 0xFF0E141B.toInt())
        graphics.outline(x, y, 18, 18, highlightBorder)
        graphics.horizontalLine(x + 1, x + 16, y + 1, 0xFF090D12.toInt())
    }

    private fun renderLeftSlotLabels(graphics: GuiGraphicsExtractor, gx: Int, gy: Int) {
        graphics.centeredText(font, Component.translatable("gui.cryo-awakening.excavation.slab"), gx + 22, gy + 30, 0xFF9BD4F0.toInt())
        graphics.centeredText(font, Component.translatable("gui.cryo-awakening.excavation.loot"), gx + 22, gy + 72, 0xFF66F2C2.toInt())
    }

    private fun renderCrackHeader(
        graphics: GuiGraphicsExtractor,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        state: ExcavationSyncPayload?
    ) {
        val crack = state?.crack ?: 0
        val ratio = (crack.toFloat() / ExcavationGame.MAX_CRACK.toFloat()).coerceIn(0.0f, 1.0f)

        // Barre de roche/glace de fond
        graphics.fill(RenderPipelines.GUI, x, y, x + w, y + h, 0xFF232E3A.toInt())
        graphics.outline(x, y, w, h, 0xFF0B1016.toInt())

        // Couleur de stress (cyan -> ambre -> rouge danger)
        val barColor = when {
            ratio >= 0.78f -> 0xFFE63946.toInt()
            ratio >= 0.48f -> 0xFFF4A261.toInt()
            else -> 0xFF38BDF8.toInt()
        }

        // Remplissage progressif de droite à gauche (comme la faille qui s'avance !)
        val crackPixels = (ratio * (w - 4)).toInt()
        if (crackPixels > 0) {
            val startX = x + w - 2 - crackPixels
            graphics.fill(RenderPipelines.GUI, startX, y + 2, x + w - 2, y + h - 2, barColor)

            // Tracé en zigzag pixel-art de la fissure au centre de la zone fissurée
            var zigY = y + h / 2
            var cx = x + w - 4
            var step = 0
            while (cx > startX) {
                val segLen = 5
                val nextX = (cx - segLen).coerceAtLeast(startX)
                val offsetY = if (step % 2 == 0) -2 else 2
                val ny = (y + h / 2 + offsetY).coerceIn(y + 2, y + h - 3)
                graphics.horizontalLine(nextX, cx, zigY, 0xFF0B0D10.toInt())
                graphics.verticalLine(nextX, minOf(zigY, ny), maxOf(zigY, ny), 0xFF0B0D10.toInt())
                zigY = ny
                cx = nextX
                step++
            }
        }

        val stabilityPct = (100 - crack).coerceIn(0, 100)
        val label = "${stabilityPct}%"
        graphics.text(font, Component.literal(label), x + 4, y + 1, 0xFFE6F4FF.toInt(), true)
    }

    private fun renderExcavationBoard(
        graphics: GuiGraphicsExtractor,
        bx: Int,
        by: Int,
        mouseX: Int,
        mouseY: Int,
        state: ExcavationSyncPayload?
    ) {
        graphics.fill(RenderPipelines.GUI, bx - 1, by - 1, bx + BOARD_W + 1, by + BOARD_H + 1, 0xFF090D12.toInt())

        if (state == null || state.status == ExcavationGame.STATUS_IDLE) {
            // Plateau vide prêt à recevoir une dalle fossile
            graphics.fill(RenderPipelines.GUI, bx, by, bx + BOARD_W, by + BOARD_H, 0xFF101720.toInt())
            // Motif discret de grille vide
            for (r in 0 until ExcavationGame.HEIGHT) {
                for (c in 0 until ExcavationGame.WIDTH) {
                    val cx = bx + c * CELL_SIZE
                    val cy = by + r * CELL_SIZE
                    val tint = if ((r + c) % 2 == 0) 0xFF141D28.toInt() else 0xFF111923.toInt()
                    graphics.fill(RenderPipelines.GUI, cx + 1, cy + 1, cx + CELL_SIZE - 1, cy + CELL_SIZE - 1, tint)
                }
            }
            graphics.centeredText(
                font,
                Component.translatable("gui.cryo-awakening.excavation.insert_hint_1"),
                bx + BOARD_W / 2,
                by + BOARD_H / 2 - 10,
                0xFF9BD4F0.toInt()
            )
            graphics.centeredText(
                font,
                Component.translatable("gui.cryo-awakening.excavation.insert_hint_2"),
                bx + BOARD_W / 2,
                by + BOARD_H / 2 + 2,
                0xFF6B8499.toInt()
            )
            return
        }

        val isAmber = state.slabType == ExcavationGame.SLAB_AMBER
        val time = (System.currentTimeMillis() % 10000L) / 1000.0f

        // 1. Rendu des 10×8 cellules
        for (y in 0 until ExcavationGame.HEIGHT) {
            for (x in 0 until ExcavationGame.WIDTH) {
                val idx = y * ExcavationGame.WIDTH + x
                val px = bx + x * CELL_SIZE
                val py = by + y * CELL_SIZE
                val layer = state.layers[idx].toInt()
                val visType = state.visibleObjectTypes[idx].toInt()
                val visSlot = state.visibleObjectSlots[idx].toInt()

                // Fond de lit excavé (layer 0)
                val bedColor = if (isAmber) {
                    if ((x + y) % 2 == 0) 0xFF0E2634.toInt() else 0xFF0B202C.toInt()
                } else {
                    if ((x + y) % 2 == 0) 0xFF1B2028.toInt() else 0xFF171C23.toInt()
                }
                graphics.fill(RenderPipelines.GUI, px, py, px + CELL_SIZE, py + CELL_SIZE, bedColor)

                // Silhouette pixel-art du fossile / trésor s'il est révélé
                if (visType != 0) {
                    val isSecured = visSlot > 0 && ((state.objectUncoveredMask and (1 shl (visSlot - 1))) != 0)
                    renderRevealedObjectCell(graphics, px, py, visType, isSecured, time, x, y)
                }

                // Couche de roche/glace au-dessus (si layer > 0)
                if (layer > 0) {
                    val revealFade = (state.status == ExcavationGame.STATUS_WON || state.status == ExcavationGame.STATUS_COLLAPSED) && visType != 0
                    renderCrustLayer(graphics, px, py, layer, isAmber, x, y, semiTransparent = revealFade)
                }
            }
        }

        // 2. Prévisualisation de zone d'outil au survol (uniquement en cours d'excavation)
        if (state.status == ExcavationGame.STATUS_ACTIVE &&
            mouseX in bx until (bx + BOARD_W) &&
            mouseY in by until (by + BOARD_H)
        ) {
            val hx = (mouseX - bx) / CELL_SIZE
            val hy = (mouseY - by) / CELL_SIZE
            if (selectedTool == ExcavationGame.TOOL_CHISEL) {
                drawHoverCell(graphics, bx, by, hx, hy, 0xCC38BDF8.toInt())
                drawHoverCell(graphics, bx, by, hx - 1, hy, 0x6638BDF8.toInt())
                drawHoverCell(graphics, bx, by, hx + 1, hy, 0x6638BDF8.toInt())
                drawHoverCell(graphics, bx, by, hx, hy - 1, 0x6638BDF8.toInt())
                drawHoverCell(graphics, bx, by, hx, hy + 1, 0x6638BDF8.toInt())
            } else {
                drawHoverCell(graphics, bx, by, hx, hy, 0xDD5CFFD0.toInt())
            }
        }

        // 3. Bannière de fin (Victoire ou Effondrement)
        if (state.status == ExcavationGame.STATUS_WON || state.status == ExcavationGame.STATUS_COLLAPSED) {
            val won = state.status == ExcavationGame.STATUS_WON
            val mainSecured = (state.objectUncoveredMask and 1) != 0
            val bannerColor = if (won || mainSecured) 0xD40A2E26.toInt() else 0xD4321014.toInt()
            val borderColor = if (won || mainSecured) 0xFF3EF7BE.toInt() else 0xFFE63946.toInt()
            val titleKey = when {
                won -> "gui.cryo-awakening.excavation.status_won"
                mainSecured -> "gui.cryo-awakening.excavation.status_partial"
                else -> "gui.cryo-awakening.excavation.status_collapsed"
            }

            val barH = 26
            val barY = by + BOARD_H - barH - 4
            graphics.fill(RenderPipelines.GUI, bx + 6, barY, bx + BOARD_W - 6, barY + barH, bannerColor)
            graphics.outline(bx + 6, barY, BOARD_W - 12, barH, borderColor)
            graphics.centeredText(font, Component.translatable(titleKey), bx + BOARD_W / 2, barY + 4, borderColor)
            graphics.centeredText(
                font,
                Component.translatable("gui.cryo-awakening.excavation.collect_hint"),
                bx + BOARD_W / 2,
                barY + 14,
                0xFFE0F2FE.toInt()
            )
        }
    }

    private fun renderRevealedObjectCell(
        graphics: GuiGraphicsExtractor,
        px: Int,
        py: Int,
        typeId: Int,
        secured: Boolean,
        time: Float,
        gx: Int,
        gy: Int
    ) {
        val (baseCol, hiCol, darkCol) = when (typeId) {
            ExcavationGame.HiddenObjectType.LILAC_FOSSIL.id -> Triple(0xFFC084FC.toInt(), 0xFFF0D4FF.toInt(), 0xFF6B21A8.toInt())
            ExcavationGame.HiddenObjectType.LUMESH_SPORE.id -> Triple(0xFFFB923C.toInt(), 0xFFFFE082.toInt(), 0xFF9A3412.toInt())
            ExcavationGame.HiddenObjectType.RIMEBLOOM_MOSS.id -> Triple(0xFF34D399.toInt(), 0xFFA7F3D0.toInt(), 0xFF065F46.toInt())
            ExcavationGame.HiddenObjectType.THAWER_FOSSIL.id -> Triple(0xFF38BDF8.toInt(), 0xFFBAE6FD.toInt(), 0xFF075985.toInt())
            ExcavationGame.HiddenObjectType.SPROUTER_FOSSIL.id -> Triple(0xFF4ADE80.toInt(), 0xFFDCFCE7.toInt(), 0xFF166534.toInt())
            ExcavationGame.HiddenObjectType.BONUS_BISMUTH.id -> Triple(0xFFF472B6.toInt(), 0xFFFDE68A.toInt(), 0xFF831843.toInt())
            ExcavationGame.HiddenObjectType.BONUS_TELLURIUM.id -> Triple(0xFFFBBF24.toInt(), 0xFFFEF3C7.toInt(), 0xFF92400E.toInt())
            else -> Triple(0xFFA78BFA.toInt(), 0xFFDDD6FE.toInt(), 0xFF4C1D95.toInt())
        }

        // Bloc sculpté pixel-art du fossile dans la cellule 18×18
        graphics.fill(RenderPipelines.GUI, px + 1, py + 1, px + CELL_SIZE - 1, py + CELL_SIZE - 1, darkCol)
        graphics.fill(RenderPipelines.GUI, px + 2, py + 2, px + CELL_SIZE - 2, py + CELL_SIZE - 2, baseCol)
        // Reflet pixel-art en haut à gauche + nervure organique selon la position
        graphics.fill(RenderPipelines.GUI, px + 3, py + 3, px + 8, py + 5, hiCol)
        graphics.fill(RenderPipelines.GUI, px + 3, py + 5, px + 5, py + 8, hiCol)
        if (((gx * 7 + gy * 13) and 1) == 0) {
            graphics.fill(RenderPipelines.GUI, px + 9, py + 9, px + 13, py + 13, darkCol)
            graphics.fill(RenderPipelines.GUI, px + 10, py + 10, px + 12, py + 12, hiCol)
        }

        // Halo pulsant quand le spécimen entier est 100% dégagé et sécurisé !
        if (secured) {
            val pulse = (0.5f + 0.5f * sin(time * 6.0f + (gx + gy) * 0.4f))
            val alpha = (75 + (pulse * 110).toInt()).coerceIn(0, 220)
            graphics.outline(px, py, CELL_SIZE, CELL_SIZE, ARGB.color(alpha, 110, 255, 225))
        }
    }

    private fun renderCrustLayer(
        graphics: GuiGraphicsExtractor,
        px: Int,
        py: Int,
        layer: Int,
        isAmber: Boolean,
        gx: Int,
        gy: Int,
        semiTransparent: Boolean
    ) {
        val alphaMask = if (semiTransparent) 0x88000000.toInt() else 0xFF000000.toInt()

        if (layer == ExcavationGame.LAYER_HARD_ROCK.toInt()) {
            // Galet de Gabbro dur incassable (sombre, métallique avec reflets)
            val main = (0x00222730 or alphaMask)
            val rim = (0x00495466 or alphaMask)
            val dark = (0x00111419 or alphaMask)
            graphics.fill(RenderPipelines.GUI, px, py, px + CELL_SIZE, py + CELL_SIZE, dark)
            graphics.fill(RenderPipelines.GUI, px + 1, py + 1, px + CELL_SIZE - 1, py + CELL_SIZE - 1, main)
            graphics.fill(RenderPipelines.GUI, px + 3, py + 3, px + 7, py + 6, rim)
            graphics.fill(RenderPipelines.GUI, px + 11, py + 10, px + 14, py + 13, rim)
            return
        }

        val (fillRgb, topBevelRgb, botBevelRgb, speckRgb) = if (isAmber) {
            when (layer) {
                1 -> intArrayOf(0x36758C, 0x58A6BF, 0x224D5E, 0x7ED7F2)
                2 -> intArrayOf(0x286787, 0x4592B8, 0x184359, 0x62C4E8)
                3 -> intArrayOf(0x1E5278, 0x3578A6, 0x11344F, 0x4BA3D6)
                else -> intArrayOf(0x143D63, 0x265E91, 0x0B243D, 0x3982BD)
            }
        } else {
            when (layer) {
                1 -> intArrayOf(0x6E7C8A, 0x8C9BA8, 0x4E5963, 0xA4B3C2)
                2 -> intArrayOf(0x556270, 0x707F8F, 0x3B454F, 0x8594A3)
                3 -> intArrayOf(0x414C59, 0x5A6775, 0x2A323B, 0x697887)
                else -> intArrayOf(0x2E3742, 0x444F5E, 0x1D232B, 0x526070)
            }
        }

        graphics.fill(RenderPipelines.GUI, px, py, px + CELL_SIZE, py + CELL_SIZE, fillRgb or alphaMask)
        // Biseau pixel-art haut/gauche clair et bas/droite sombre
        graphics.horizontalLine(px, px + CELL_SIZE - 1, py, topBevelRgb or alphaMask)
        graphics.verticalLine(px, py, py + CELL_SIZE - 1, topBevelRgb or alphaMask)
        graphics.horizontalLine(px, px + CELL_SIZE - 1, py + CELL_SIZE - 1, botBevelRgb or alphaMask)
        graphics.verticalLine(px + CELL_SIZE - 1, py, py + CELL_SIZE - 1, botBevelRgb or alphaMask)

        // Grain pixel-art déterministe par case (aspect roche/glace naturelle)
        val h = (gx * 37 + gy * 73 + layer * 19) and 15
        val sx = px + 3 + (h % 9)
        val sy = py + 3 + ((h / 2) % 9)
        graphics.fill(RenderPipelines.GUI, sx, sy, sx + 3, sy + 2, speckRgb or alphaMask)
        if (layer >= 3) {
            // Petit trait de strate/givre sur les couches épaisses
            graphics.horizontalLine(px + 4, px + 13, py + 11, botBevelRgb or alphaMask)
        }
    }

    private fun drawHoverCell(graphics: GuiGraphicsExtractor, bx: Int, by: Int, cx: Int, cy: Int, color: Int) {
        if (cx !in 0 until ExcavationGame.WIDTH || cy !in 0 until ExcavationGame.HEIGHT) return
        val px = bx + cx * CELL_SIZE
        val py = by + cy * CELL_SIZE
        graphics.outline(px, py, CELL_SIZE, CELL_SIZE, color)
        graphics.outline(px + 1, py + 1, CELL_SIZE - 2, CELL_SIZE - 2, color)
    }

    private fun renderRightControlPanel(
        graphics: GuiGraphicsExtractor,
        rx: Int,
        ry: Int,
        mouseX: Int,
        mouseY: Int,
        state: ExcavationSyncPayload?
    ) {
        // 1. Bouton Outil 1 : BURIN LOURD (zone +)
        renderToolButton(
            graphics = graphics,
            x = rx, y = ry, w = RIGHT_PANEL_W, h = 34,
            icon = CHISEL_ICON,
            label = Component.translatable("gui.cryo-awakening.excavation.tool_chisel"),
            subLabel = "[1] +",
            selected = selectedTool == ExcavationGame.TOOL_CHISEL,
            accent = 0xFF38BDF8.toInt(),
            mouseX = mouseX, mouseY = mouseY
        )

        // 2. Bouton Outil 2 : PINCEAU FIN (zone 1×1)
        renderToolButton(
            graphics = graphics,
            x = rx, y = ry + 38, w = RIGHT_PANEL_W, h = 34,
            icon = BRUSH_ICON,
            label = Component.translatable("gui.cryo-awakening.excavation.tool_brush"),
            subLabel = "[2] 1x1",
            selected = selectedTool == ExcavationGame.TOOL_BRUSH,
            accent = 0xFF3EF7BE.toInt(),
            mouseX = mouseX, mouseY = mouseY
        )

        // 3. Compteur de spécimens découverts sur cette dalle
        val total = state?.totalObjects ?: 0
        var found = 0
        if (state != null) {
            for (i in 0 until total) {
                if ((state.objectUncoveredMask and (1 shl i)) != 0) found++
            }
        }
        val mainFound = state != null && ((state.objectUncoveredMask and 1) != 0)

        val infoY = ry + 78
        graphics.fill(RenderPipelines.GUI, rx, infoY, rx + RIGHT_PANEL_W, infoY + 32, 0xFF0E151D.toInt())
        graphics.outline(rx, infoY, RIGHT_PANEL_W, 32, if (mainFound) 0xFF3EF7BE.toInt() else 0xFF2B3A4A.toInt())
        graphics.centeredText(font, Component.translatable("gui.cryo-awakening.excavation.found"), rx + RIGHT_PANEL_W / 2, infoY + 4, 0xFF94A3B8.toInt())
        val countColor = if (mainFound) 0xFF5CFFD0.toInt() else 0xFFE2E8F0.toInt()
        graphics.centeredText(font, "$found / $total", rx + RIGHT_PANEL_W / 2, infoY + 16, countColor)

        // 4. Bouton d'action contextuel : EXTRAIRE (si actif & au moins 1 objet sécurisé) ou SUIVANT (si terminé)
        val btnY = ry + 116
        val btnH = 26
        val isActive = state?.status == ExcavationGame.STATUS_ACTIVE
        val isFinished = state?.status == ExcavationGame.STATUS_WON || state?.status == ExcavationGame.STATUS_COLLAPSED
        val canExtract = isActive && found > 0
        val hasNextSlab = !menu.container.getItem(0).isEmpty
        val canNext = isFinished || (state?.status == ExcavationGame.STATUS_IDLE && hasNextSlab)

        val hover = mouseX in rx..(rx + RIGHT_PANEL_W) && mouseY in btnY..(btnY + btnH)
        when {
            canExtract -> {
                val bg = if (hover) 0xFF145243.toInt() else 0xFF0F3D33.toInt()
                val border = if (mainFound) 0xFF3EF7BE.toInt() else 0xFF38BDF8.toInt()
                graphics.fill(RenderPipelines.GUI, rx, btnY, rx + RIGHT_PANEL_W, btnY + btnH, bg)
                graphics.outline(rx, btnY, RIGHT_PANEL_W, btnH, border)
                graphics.centeredText(font, Component.translatable("gui.cryo-awakening.excavation.btn_extract"), rx + RIGHT_PANEL_W / 2, btnY + 9, 0xFFE6FFF7.toInt())
            }
            canNext -> {
                val bg = if (hover) 0xFF1E4466.toInt() else 0xFF16324C.toInt()
                graphics.fill(RenderPipelines.GUI, rx, btnY, rx + RIGHT_PANEL_W, btnY + btnH, bg)
                graphics.outline(rx, btnY, RIGHT_PANEL_W, btnH, 0xFF38BDF8.toInt())
                val key = if (hasNextSlab) "gui.cryo-awakening.excavation.btn_next" else "gui.cryo-awakening.excavation.btn_clear"
                graphics.centeredText(font, Component.translatable(key), rx + RIGHT_PANEL_W / 2, btnY + 9, 0xFFE0F2FE.toInt())
            }
            else -> {
                graphics.fill(RenderPipelines.GUI, rx, btnY, rx + RIGHT_PANEL_W, btnY + btnH, 0xFF121820.toInt())
                graphics.outline(rx, btnY, RIGHT_PANEL_W, btnH, 0xFF232E3A.toInt())
                graphics.centeredText(font, Component.translatable("gui.cryo-awakening.excavation.btn_extract"), rx + RIGHT_PANEL_W / 2, btnY + 9, 0xFF475569.toInt())
            }
        }
    }

    private fun renderToolButton(
        graphics: GuiGraphicsExtractor,
        x: Int, y: Int, w: Int, h: Int,
        icon: ItemStack,
        label: Component,
        subLabel: String,
        selected: Boolean,
        accent: Int,
        mouseX: Int, mouseY: Int
    ) {
        val hover = mouseX in x..(x + w) && mouseY in y..(y + h)
        val bg = when {
            selected -> 0xFF183142.toInt()
            hover -> 0xFF1B2733.toInt()
            else -> 0xFF111820.toInt()
        }
        val border = if (selected) accent else if (hover) 0xFF52667A.toInt() else 0xFF283544.toInt()

        graphics.fill(RenderPipelines.GUI, x, y, x + w, y + h, bg)
        graphics.outline(x, y, w, h, border)
        graphics.item(icon, x + 3, y + 4)
        graphics.text(font, label, x + 21, y + 6, if (selected) -1 else 0xFFCBD5E1.toInt(), false)
        graphics.text(font, Component.literal(subLabel), x + 21, y + 19, if (selected) accent else 0xFF64748B.toInt(), false)
    }

    override fun mouseClicked(event: MouseButtonEvent, isDouble: Boolean): Boolean {
        val mx = event.x().toInt()
        val my = event.y().toInt()
        val btn = event.button()

        val bx = leftPos + BOARD_X
        val by = topPos + BOARD_Y

        // 1. Interaction sur la grille 10×8
        if (mx in bx until (bx + BOARD_W) && my in by until (by + BOARD_H)) {
            if (btn == 1) {
                // Clic droit sur le plateau -> alterne rapidement Burin <-> Pinceau !
                toggleTool()
                return true
            }
            if (btn == 0) {
                val state = boardState
                if (state != null && state.status == ExcavationGame.STATUS_ACTIVE) {
                    val cellX = (mx - bx) / CELL_SIZE
                    val cellY = (my - by) / CELL_SIZE
                    ClientPlayNetworking.send(
                        ExcavationActionPayload(targetPos(), ExcavationActionPayload.ACTION_DIG, cellX, cellY, selectedTool)
                    )
                    return true
                }
            }
        }

        // 2. Boutons du panneau droit
        val rx = leftPos + RIGHT_PANEL_X
        val ry = topPos + BOARD_Y
        if (btn == 0 && mx in rx..(rx + RIGHT_PANEL_W)) {
            if (my in ry..(ry + 34)) {
                selectTool(ExcavationGame.TOOL_CHISEL)
                return true
            }
            if (my in (ry + 38)..(ry + 72)) {
                selectTool(ExcavationGame.TOOL_BRUSH)
                return true
            }
            val btnY = ry + 116
            if (my in btnY..(btnY + 26)) {
                val state = boardState
                if (state != null && state.status == ExcavationGame.STATUS_ACTIVE) {
                    val hasAnyFound = state.objectUncoveredMask != 0
                    if (hasAnyFound) {
                        ClientPlayNetworking.send(
                            ExcavationActionPayload(targetPos(), ExcavationActionPayload.ACTION_EXTRACT, 0, 0, 0)
                        )
                        return true
                    }
                } else {
                    ClientPlayNetworking.send(
                        ExcavationActionPayload(targetPos(), ExcavationActionPayload.ACTION_START_NEXT, 0, 0, 0)
                    )
                    return true
                }
            }
        }

        return super.mouseClicked(event, isDouble)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_1) {
            selectTool(ExcavationGame.TOOL_CHISEL)
            return true
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_2) {
            selectTool(ExcavationGame.TOOL_BRUSH)
            return true
        }
        return super.keyPressed(event)
    }

    private fun toggleTool() {
        val next = if (selectedTool == ExcavationGame.TOOL_CHISEL) ExcavationGame.TOOL_BRUSH else ExcavationGame.TOOL_CHISEL
        selectTool(next)
    }

    private fun selectTool(tool: Int) {
        if (selectedTool != tool) {
            selectedTool = tool
            minecraft.soundManager.play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), if (tool == ExcavationGame.TOOL_CHISEL) 0.9f else 1.3f, 0.45f)
            )
        }
    }
}
