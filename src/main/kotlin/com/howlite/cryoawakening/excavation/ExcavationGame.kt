package com.howlite.cryoawakening.excavation

import com.howlite.cryoawakening.ModBlocks
import com.howlite.cryoawakening.item.ModItems
import net.minecraft.util.RandomSource
import net.minecraft.world.item.ItemStack

/**
 * Moteur de données et de logique du mini-jeu d'Excavation de Fossiles (façon Souterrain Pokémon).
 *
 * Grille 10×8 recouverte de 1 à 4 couches de schiste ou d'ambre glaciaire :
 * - Outil 0 (Burin Lourd) : dégage 2 couches au centre et 1 couche en croix (+), stress = +12.
 * - Outil 1 (Pinceau Fin) : dégage 1 couche sur la case ciblée uniquement, stress = +4.
 * - Tout objet (Spécimen principal ou Trésor bonus) dont 100% des cases atteignent la couche 0 est sécurisé !
 */
object ExcavationGame {
    const val WIDTH: Int = 10
    const val HEIGHT: Int = 8
    const val CELL_COUNT: Int = WIDTH * HEIGHT
    const val MAX_CRACK: Int = 100

    const val TOOL_CHISEL: Int = 0
    const val TOOL_BRUSH: Int = 1

    const val SLAB_NONE: Int = 0
    const val SLAB_SHALE: Int = 1
    const val SLAB_AMBER: Int = 2

    const val STATUS_IDLE: Int = 0
    const val STATUS_ACTIVE: Int = 1
    const val STATUS_WON: Int = 2
    const val STATUS_COLLAPSED: Int = 3

    // Couche spéciale : roche dure (Gabbro dense, incassable, juste un obstacle sur 1-2 cases hors fossile)
    const val LAYER_HARD_ROCK: Byte = 5

    /**
     * Spécimens et trésors bonus cachés sous la roche/glace, avec leur masque de silhouette pixel-art.
     */
    enum class HiddenObjectType(
        val id: Int,
        val isMainSpecimen: Boolean,
        val gridW: Int,
        val gridH: Int,
        val mask: IntArray, // 1 = case occupée par le fossile/trésor (taille gridW * gridH)
        val langKey: String
    ) {
        LILAC_FOSSIL(
            id = 1, isMainSpecimen = true, gridW = 3, gridH = 4,
            mask = intArrayOf(
                0, 1, 1,
                1, 1, 0,
                0, 1, 1,
                0, 1, 0
            ),
            langKey = "item.cryo-awakening.intact_lilac_fossil"
        ),
        LUMESH_SPORE(
            id = 2, isMainSpecimen = true, gridW = 3, gridH = 3,
            mask = intArrayOf(
                0, 1, 0,
                1, 1, 1,
                1, 1, 1
            ),
            langKey = "item.cryo-awakening.intact_lumesh_spore"
        ),
        RIMEBLOOM_MOSS(
            id = 3, isMainSpecimen = true, gridW = 4, gridH = 3,
            mask = intArrayOf(
                0, 1, 1, 0,
                1, 1, 1, 1,
                1, 0, 1, 1
            ),
            langKey = "item.cryo-awakening.intact_rimebloom_moss"
        ),
        THAWER_FOSSIL(
            id = 4, isMainSpecimen = true, gridW = 4, gridH = 3,
            mask = intArrayOf(
                1, 1, 1, 0,
                1, 1, 1, 1,
                1, 0, 1, 1
            ),
            langKey = "item.cryo-awakening.intact_thawer_fossil"
        ),
        SPROUTER_FOSSIL(
            id = 5, isMainSpecimen = true, gridW = 4, gridH = 3,
            mask = intArrayOf(
                0, 1, 1, 1,
                1, 1, 1, 1,
                1, 1, 0, 1
            ),
            langKey = "item.cryo-awakening.intact_sprouter_fossil"
        ),
        BONUS_BISMUTH(
            id = 6, isMainSpecimen = false, gridW = 2, gridH = 2,
            mask = intArrayOf(
                1, 1,
                1, 1
            ),
            langKey = "item.cryo-awakening.raw_bismuth"
        ),
        BONUS_TELLURIUM(
            id = 7, isMainSpecimen = false, gridW = 2, gridH = 1,
            mask = intArrayOf(1, 1),
            langKey = "item.cryo-awakening.raw_tellurium"
        ),
        BONUS_LILAC_LEAF(
            id = 8, isMainSpecimen = false, gridW = 2, gridH = 2,
            mask = intArrayOf(
                0, 1,
                1, 1
            ),
            langKey = "item.cryo-awakening.fossilized_lilac_leaf"
        );

        fun createRewardStack(): ItemStack = when (this) {
            LILAC_FOSSIL -> ItemStack(ModItems.INTACT_LILAC_FOSSIL)
            LUMESH_SPORE -> ItemStack(ModItems.INTACT_LUMESH_SPORE)
            RIMEBLOOM_MOSS -> ItemStack(ModItems.INTACT_RIMEBLOOM_MOSS)
            THAWER_FOSSIL -> ItemStack(ModItems.INTACT_THAWER_FOSSIL)
            SPROUTER_FOSSIL -> ItemStack(ModItems.INTACT_SPROUTER_FOSSIL)
            BONUS_BISMUTH -> ItemStack(ModItems.RAW_BISMUTH, 2)
            BONUS_TELLURIUM -> ItemStack(ModItems.RAW_TELLURIUM, 1)
            BONUS_LILAC_LEAF -> ItemStack(ModItems.FOSSILIZED_LILAC_LEAF, 2)
        }

        companion object {
            fun byId(id: Int): HiddenObjectType? = entries.firstOrNull { it.id == id }
        }
    }

    data class PlacedObject(
        val slotIndex: Int, // 0 = spécimen principal, 1..2 = trésors bonus
        val type: HiddenObjectType,
        val originX: Int,
        val originY: Int,
        var uncovered: Boolean = false
    ) {
        fun occupies(x: Int, y: Int): Boolean {
            val lx = x - originX
            val ly = y - originY
            if (lx !in 0 until type.gridW || ly !in 0 until type.gridH) return false
            return type.mask[ly * type.gridW + lx] == 1
        }
    }

    /**
     * État complet d'une dalle en cours d'excavation (utilisé côté serveur et synchronisé vers le client).
     */
    class BoardState {
        var slabType: Int = SLAB_NONE
        var status: Int = STATUS_IDLE
        var crack: Int = 0
        val layers: ByteArray = ByteArray(CELL_COUNT)
        // Pour chaque case : 0 = vide, 1 = objet 0 (principal), 2 = objet 1, 3 = objet 2
        val objectMap: ByteArray = ByteArray(CELL_COUNT)
        val objects: MutableList<PlacedObject> = mutableListOf()

        fun reset() {
            slabType = SLAB_NONE
            status = STATUS_IDLE
            crack = 0
            layers.fill(0)
            objectMap.fill(0)
            objects.clear()
        }

        fun index(x: Int, y: Int): Int = y * WIDTH + x

        fun isMainUncovered(): Boolean = objects.firstOrNull()?.uncovered == true

        fun areAllUncovered(): Boolean = objects.isNotEmpty() && objects.all { it.uncovered }

        /**
         * Retourne le type d'objet caché à (x, y) UNIQUEMENT si la case a été dégagée (layer == 0),
         * ou en fin de partie (WON / COLLAPSED) pour révéler la dalle !
         */
        fun getVisibleObjectAt(x: Int, y: Int): PlacedObject? {
            if (x !in 0 until WIDTH || y !in 0 until HEIGHT) return null
            val idx = index(x, y)
            val objIdx = objectMap[idx].toInt() - 1
            if (objIdx !in objects.indices) return null
            if (layers[idx] <= 0 || status == STATUS_WON || status == STATUS_COLLAPSED) {
                return objects[objIdx]
            }
            return null
        }

        fun recalculateUncovered(): List<PlacedObject> {
            val newlyUncovered = mutableListOf<PlacedObject>()
            for (obj in objects) {
                if (obj.uncovered) continue
                var allClear = true
                for (ly in 0 until obj.type.gridH) {
                    for (lx in 0 until obj.type.gridW) {
                        if (obj.type.mask[ly * obj.type.gridW + lx] == 1) {
                            val gx = obj.originX + lx
                            val gy = obj.originY + ly
                            if (layers[index(gx, gy)] > 0) {
                                allClear = false
                                break
                            }
                        }
                    }
                    if (!allClear) break
                }
                if (allClear) {
                    obj.uncovered = true
                    newlyUncovered.add(obj)
                }
            }
            return newlyUncovered
        }

        fun collectSecuredRewards(): List<ItemStack> {
            val rewards = mutableListOf<ItemStack>()
            for (obj in objects) {
                if (obj.uncovered) {
                    rewards.add(obj.type.createRewardStack())
                }
            }
            // Lot de consolation si la dalle s'effondre sans avoir dégagé le spécimen principal
            if (status == STATUS_COLLAPSED && !isMainUncovered()) {
                rewards.add(ItemStack(ModItems.FOSSIL_FRAGMENTS, 2))
            }
            return rewards
        }
    }

    fun getSlabTypeForStack(stack: ItemStack): Int = when {
        stack.`is`(ModBlocks.FOSSILIZED_SHALE_ITEM) -> SLAB_SHALE
        stack.`is`(ModBlocks.GLACIAL_AMBER_ITEM) -> SLAB_AMBER
        else -> SLAB_NONE
    }

    /**
     * Génère une nouvelle dalle 10×8 procédurale avec 1 spécimen principal garanti,
     * 1 à 2 trésors bonus, et des couches de roche/glace organiques (1..4) + 1-2 galets durs.
     */
    fun generateBoard(board: BoardState, slabType: Int, random: RandomSource) {
        board.reset()
        board.slabType = slabType
        board.status = STATUS_ACTIVE
        board.crack = 0

        // 1. Choisir le spécimen principal selon le type de bloc fossile
        val mainType = if (slabType == SLAB_SHALE) {
            when (random.nextInt(10)) {
                in 0..2 -> HiddenObjectType.LILAC_FOSSIL     // 30%
                in 3..5 -> HiddenObjectType.RIMEBLOOM_MOSS   // 30%
                in 6..8 -> HiddenObjectType.THAWER_FOSSIL    // 30% (Faune terrestre!)
                else -> HiddenObjectType.LUMESH_SPORE        // 10%
            }
        } else {
            // GLACIAL_AMBER
            when (random.nextInt(10)) {
                in 0..3 -> HiddenObjectType.LUMESH_SPORE     // 40%
                in 4..7 -> HiddenObjectType.SPROUTER_FOSSIL  // 40% (Faune germeuse!)
                8 -> HiddenObjectType.THAWER_FOSSIL          // 10%
                else -> HiddenObjectType.LILAC_FOSSIL        // 10%
            }
        }

        placeObjectRandomly(board, mainType, random)

        // 2. Placer 1 à 2 trésors bonus sans chevauchement
        val bonusCount = 1 + random.nextInt(2)
        for (i in 0 until bonusCount) {
            val bonusType = if (slabType == SLAB_AMBER) {
                when (random.nextInt(3)) {
                    0 -> HiddenObjectType.BONUS_TELLURIUM
                    1 -> HiddenObjectType.BONUS_BISMUTH
                    else -> HiddenObjectType.BONUS_LILAC_LEAF
                }
            } else {
                when (random.nextInt(3)) {
                    0 -> HiddenObjectType.BONUS_BISMUTH
                    1 -> HiddenObjectType.BONUS_LILAC_LEAF
                    else -> HiddenObjectType.BONUS_TELLURIUM
                }
            }
            placeObjectRandomly(board, bonusType, random)
        }

        // 3. Générer des couches de roche/glace organiques (épaisseur 1..4 avec bosses douces)
        val cx1 = random.nextFloat() * WIDTH
        val cy1 = random.nextFloat() * HEIGHT
        val cx2 = random.nextFloat() * WIDTH
        val cy2 = random.nextFloat() * HEIGHT

        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                val d1 = kotlin.math.hypot((x - cx1).toDouble(), (y - cy1).toDouble())
                val d2 = kotlin.math.hypot((x - cx2).toDouble(), (y - cy2).toDouble())
                var thickness = 2
                if (d1 < 3.2 || d2 < 2.8) thickness++
                if (d1 < 1.6) thickness++
                if (d1 > 5.2 && d2 > 4.8 && random.nextFloat() < 0.55f) thickness--
                if (random.nextFloat() < 0.22f) thickness += if (random.nextBoolean()) 1 else -1

                // Garantir qu'aucune case de fossile n'est déjà révélée à la couche 0
                val minLayer = if (board.objectMap[board.index(x, y)].toInt() != 0) 2 else 1
                board.layers[board.index(x, y)] = thickness.coerceIn(minLayer, 4).toByte()
            }
        }

        // 4. Placer 1 à 2 petits galets de Gabbro dur (uniquement sur cases vides, jamais sur un fossile !)
        val rockCount = 1 + random.nextInt(2)
        var placedRocks = 0
        for (attempt in 0 until 25) {
            if (placedRocks >= rockCount) break
            val rx = random.nextInt(WIDTH)
            val ry = random.nextInt(HEIGHT)
            val idx = board.index(rx, ry)
            if (board.objectMap[idx].toInt() == 0 && board.layers[idx] != LAYER_HARD_ROCK) {
                board.layers[idx] = LAYER_HARD_ROCK
                placedRocks++
            }
        }
    }

    private fun placeObjectRandomly(board: BoardState, type: HiddenObjectType, random: RandomSource): Boolean {
        val maxX = WIDTH - type.gridW
        val maxY = HEIGHT - type.gridH
        if (maxX < 0 || maxY < 0) return false

        for (attempt in 0 until 45) {
            val ox = random.nextInt(maxX + 1)
            val oy = random.nextInt(maxY + 1)
            if (canPlaceAt(board, type, ox, oy)) {
                val slotIdx = board.objects.size
                val placed = PlacedObject(slotIdx, type, ox, oy, uncovered = false)
                board.objects.add(placed)
                val marker = (slotIdx + 1).toByte()
                for (ly in 0 until type.gridH) {
                    for (lx in 0 until type.gridW) {
                        if (type.mask[ly * type.gridW + lx] == 1) {
                            board.objectMap[board.index(ox + lx, oy + ly)] = marker
                        }
                    }
                }
                return true
            }
        }
        return false
    }

    private fun canPlaceAt(board: BoardState, type: HiddenObjectType, ox: Int, oy: Int): Boolean {
        for (ly in 0 until type.gridH) {
            for (lx in 0 until type.gridW) {
                if (type.mask[ly * type.gridW + lx] == 1) {
                    val gx = ox + lx
                    val gy = oy + ly
                    if (board.objectMap[board.index(gx, gy)].toInt() != 0) return false
                }
            }
        }
        return true
    }

    data class DigResult(
        val changed: Boolean,
        val hitHardRock: Boolean,
        val newlyUncovered: List<PlacedObject>,
        val finishedWon: Boolean,
        val collapsed: Boolean
    )

    /**
     * Applique un coup d'outil (Burin Lourd ou Pinceau Fin) sur la case (x, y).
     */
    fun applyToolHit(board: BoardState, x: Int, y: Int, tool: Int): DigResult {
        if (board.status != STATUS_ACTIVE) {
            return DigResult(false, false, emptyList(), false, false)
        }
        if (x !in 0 until WIDTH || y !in 0 until HEIGHT) {
            return DigResult(false, false, emptyList(), false, false)
        }

        val centerIdx = board.index(x, y)
        val centerLayer = board.layers[centerIdx]

        // Cliquer sur une roche dure fait résonner un coup métallique et fissure la dalle !
        if (centerLayer == LAYER_HARD_ROCK) {
            board.crack = (board.crack + if (tool == TOOL_CHISEL) 14 else 5).coerceAtMost(MAX_CRACK)
            val collapsed = board.crack >= MAX_CRACK
            if (collapsed) board.status = STATUS_COLLAPSED
            return DigResult(true, true, emptyList(), false, collapsed)
        }

        var didDigAny = false
        if (tool == TOOL_CHISEL) {
            // Burin Lourd : -2 couches au centre, -1 couche sur les 4 voisins orthogonaux (+)
            if (centerLayer > 0) {
                board.layers[centerIdx] = (centerLayer - 2).coerceAtLeast(0).toByte()
                didDigAny = true
            }
            val neighbors = arrayOf(Pair(x - 1, y), Pair(x + 1, y), Pair(x, y - 1), Pair(x, y + 1))
            for ((nx, ny) in neighbors) {
                if (nx in 0 until WIDTH && ny in 0 until HEIGHT) {
                    val nIdx = board.index(nx, ny)
                    val nl = board.layers[nIdx]
                    if (nl in 1..4) {
                        board.layers[nIdx] = (nl - 1).toByte()
                        didDigAny = true
                    }
                }
            }
            if (!didDigAny) return DigResult(false, false, emptyList(), false, false)
            board.crack = (board.crack + 11).coerceAtMost(MAX_CRACK)
        } else {
            // Pinceau Fin : -1 couche uniquement sur la case ciblée
            if (centerLayer <= 0) return DigResult(false, false, emptyList(), false, false)
            board.layers[centerIdx] = (centerLayer - 1).toByte()
            didDigAny = true
            board.crack = (board.crack + 4).coerceAtMost(MAX_CRACK)
        }

        val newlyUncovered = board.recalculateUncovered()
        val wonAll = board.areAllUncovered()
        val collapsed = !wonAll && board.crack >= MAX_CRACK

        if (wonAll) {
            board.status = STATUS_WON
        } else if (collapsed) {
            board.status = STATUS_COLLAPSED
        }

        return DigResult(
            changed = true,
            hitHardRock = false,
            newlyUncovered = newlyUncovered,
            finishedWon = wonAll,
            collapsed = collapsed
        )
    }
}
