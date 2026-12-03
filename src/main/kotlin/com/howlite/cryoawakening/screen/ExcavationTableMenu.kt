package com.howlite.cryoawakening.screen

import com.howlite.cryoawakening.excavation.ExcavationGame
import net.minecraft.core.BlockPos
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
 * ExcavationTableMenu
 *
 * Conteneur synchronisé pour la Table d'Excavation :
 * - Slot 0 (x=14, y=42) : Entrée de dalle fossile (Fossilized Shale ou Glacial Amber)
 * - Slots 1..3 (x=14, y=78/98/118) : Plateau de sortie des spécimens & trésors extraits
 * - Inventaire joueur centré sous le plateau 10×8 (y=170 et hotbar y=228)
 */
class ExcavationTableMenu(
    containerId: Int,
    playerInventory: Inventory,
    val container: Container,
    val posData: ContainerData
) : AbstractContainerMenu(ModMenuTypes.EXCAVATION_TABLE, containerId) {

    // Constructeur client
    constructor(containerId: Int, playerInventory: Inventory) : this(
        containerId,
        playerInventory,
        SimpleContainer(4),
        SimpleContainerData(6)
    )

    init {
        checkContainerSize(container, 4)
        checkContainerDataCount(posData, 6)

        // Slot 0 : Entrée dalle fossile (colonne gauche)
        addSlot(object : Slot(container, 0, 14, 42) {
            override fun mayPlace(stack: ItemStack): Boolean =
                ExcavationGame.getSlabTypeForStack(stack) != ExcavationGame.SLAB_NONE
        })

        // Slots 1..3 : Sortie des spécimens dégagés (colonne gauche, en bas)
        for (i in 0 until 3) {
            addSlot(object : Slot(container, 1 + i, 14, 84 + i * 20) {
                override fun mayPlace(stack: ItemStack): Boolean = false
            })
        }

        // Inventaire joueur (3×9) centré sous le plateau 10×8 (y=176 et hotbar y=234)
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                addSlot(Slot(playerInventory, col + row * 9 + 9, 58 + col * 18, 176 + row * 18))
            }
        }

        // Hotbar (9 slots)
        for (col in 0 until 9) {
            addSlot(Slot(playerInventory, col, 58 + col * 18, 234))
        }

        addDataSlots(posData)
    }

    val blockPos: BlockPos
        get() {
            val x = (posData.get(0) and 0xFFFF) or ((posData.get(1) and 0xFFFF) shl 16)
            val y = (posData.get(2) and 0xFFFF) or ((posData.get(3) and 0xFFFF) shl 16)
            val z = (posData.get(4) and 0xFFFF) or ((posData.get(5) and 0xFFFF) shl 16)
            return BlockPos(x, y, z)
        }

    override fun stillValid(player: Player): Boolean = container.stillValid(player)

    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        var result = ItemStack.EMPTY
        val slot = slots[index]
        if (slot.hasItem()) {
            val stack = slot.item
            result = stack.copy()

            if (index in 0..3) {
                // Sortie ou entrée vers inventaire joueur
                if (!moveItemStackTo(stack, 4, 40, true)) {
                    return ItemStack.EMPTY
                }
            } else {
                // Inventaire joueur vers slot d'entrée si c'est un bloc fossile
                if (ExcavationGame.getSlabTypeForStack(stack) != ExcavationGame.SLAB_NONE) {
                    if (!moveItemStackTo(stack, 0, 1, false)) {
                        return ItemStack.EMPTY
                    }
                } else if (index in 4..30) {
                    if (!moveItemStackTo(stack, 31, 40, false)) {
                        return ItemStack.EMPTY
                    }
                } else if (index in 31..39) {
                    if (!moveItemStackTo(stack, 4, 31, false)) {
                        return ItemStack.EMPTY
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
}
