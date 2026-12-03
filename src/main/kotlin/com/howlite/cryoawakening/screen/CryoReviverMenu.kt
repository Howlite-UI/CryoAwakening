package com.howlite.cryoawakening.screen

import com.howlite.cryoawakening.recipe.CryoReviverRecipes
import net.minecraft.world.Container
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerData
import net.minecraft.world.inventory.SimpleContainerData
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack

/**
 * CryoReviverMenu
 *
 * Conteneur synchronisé du Bio-Réanimateur Éolien :
 * - Slot 0 (x=48, y=24) : Spécimen Intact (ou feuille fossile)
 * - Slot 1 (x=48, y=52) : Catalyseur biologique / minéral
 * - Slot 2 (x=136, y=38) : Sortie réanimée (pousse, graine ou œuf)
 * - ContainerData (6 ints) : wind, capacity, reviveTime, reviveTimeTotal, statusCode, recipeIndex
 */
class CryoReviverMenu(
    containerId: Int,
    playerInventory: Inventory,
    val container: Container,
    val data: ContainerData
) : AbstractContainerMenu(ModMenuTypes.CRYO_REVIVER, containerId) {

    // Constructeur client
    constructor(containerId: Int, playerInventory: Inventory) : this(
        containerId,
        playerInventory,
        SimpleContainer(3),
        SimpleContainerData(6)
    )

    init {
        checkContainerSize(container, 3)
        checkContainerDataCount(data, 6)

        // Slot 0 : Spécimen Intact
        addSlot(object : Slot(container, 0, 48, 24) {
            override fun mayPlace(stack: ItemStack): Boolean = CryoReviverRecipes.isValidSpecimen(stack)
        })

        // Slot 1 : Catalyseur
        addSlot(object : Slot(container, 1, 48, 52) {
            override fun mayPlace(stack: ItemStack): Boolean = CryoReviverRecipes.isValidCatalyst(stack)
        })

        // Slot 2 : Sortie réanimée
        addSlot(object : Slot(container, 2, 136, 38) {
            override fun mayPlace(stack: ItemStack): Boolean = false
        })

        // Inventaire joueur (3×9)
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                addSlot(Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 94 + row * 18))
            }
        }

        // Hotbar (9 slots)
        for (col in 0 until 9) {
            addSlot(Slot(playerInventory, col, 8 + col * 18, 152))
        }

        addDataSlots(data)
    }

    val wind: Int get() = data.get(0)
    val windCapacity: Int get() = data.get(1)
    val reviveTime: Int get() = data.get(2)
    val reviveTimeTotal: Int get() = data.get(3)
    val statusCode: Int get() = data.get(4)
    val recipeIndex: Int get() = data.get(5)

    val isReviving: Boolean get() = statusCode == STATUS_REVIVING && reviveTime > 0

    fun getWindRatio(): Float {
        val cap = if (windCapacity > 0) windCapacity else 12_000
        return (wind.toFloat() / cap.toFloat()).coerceIn(0.0f, 1.0f)
    }

    fun getReviveRatio(): Float {
        val total = if (reviveTimeTotal > 0) reviveTimeTotal else 120
        return (reviveTime.toFloat() / total.toFloat()).coerceIn(0.0f, 1.0f)
    }

    override fun stillValid(player: Player): Boolean = container.stillValid(player)

    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        var result = ItemStack.EMPTY
        val slot = slots[index]
        if (slot.hasItem()) {
            val stack = slot.item
            result = stack.copy()

            if (index == 2) {
                if (!moveItemStackTo(stack, 3, 39, true)) return ItemStack.EMPTY
                slot.onQuickCraft(stack, result)
            } else if (index in 0..1) {
                if (!moveItemStackTo(stack, 3, 39, false)) return ItemStack.EMPTY
            } else {
                var moved = false
                if (CryoReviverRecipes.isValidSpecimen(stack)) {
                    moved = moveItemStackTo(stack, 0, 1, false)
                }
                if (!moved && CryoReviverRecipes.isValidCatalyst(stack)) {
                    moved = moveItemStackTo(stack, 1, 2, false)
                }
                if (!moved) {
                    if (index in 3..29) {
                        if (!moveItemStackTo(stack, 30, 39, false)) return ItemStack.EMPTY
                    } else if (index in 30..38) {
                        if (!moveItemStackTo(stack, 3, 30, false)) return ItemStack.EMPTY
                    }
                }
            }

            if (stack.isEmpty) {
                slot.setByPlayer(ItemStack.EMPTY)
            } else {
                slot.setChanged()
            }

            if (stack.count == result.count) return ItemStack.EMPTY
            slot.onTake(player, stack)
        }
        return result
    }

    companion object {
        const val STATUS_IDLE: Int = 0
        const val STATUS_REVIVING: Int = 1
        const val STATUS_NO_WIND: Int = 2
        const val STATUS_OUTPUT_FULL: Int = 3
    }
}
