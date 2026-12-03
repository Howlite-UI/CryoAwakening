package com.howlite.cryoawakening.block.entity

import com.howlite.cryoawakening.ModBlocks
import com.howlite.cryoawakening.block.CryoReviverBlock
import com.howlite.cryoawakening.energy.IWindHolder
import com.howlite.cryoawakening.energy.WindStorage
import com.howlite.cryoawakening.recipe.CryoReviverRecipes
import com.howlite.cryoawakening.screen.CryoReviverMenu
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.core.NonNullList
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Container
import net.minecraft.world.ContainerHelper
import net.minecraft.world.MenuProvider
import net.minecraft.world.WorldlyContainer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerData
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput

/**
 * CryoReviverBlockEntity (Bio-Réanimateur Éolien)
 *
 * - Implémente IWindHolder (12 000 V max, branché sur Gale Pipes & visible au Gale Monocle).
 * - Slot 0 : Spécimen Intact / Feuille fossile
 * - Slot 1 : Catalyseur biologique / minéral
 * - Slot 2 : Sortie réanimée (pousse, graines ou œuf préhistorique)
 * - Synchronise l'item affiché dans la chambre vitrée au client pour le rendu 3D flottant.
 */
class CryoReviverBlockEntity(pos: BlockPos, state: BlockState) :
    BlockEntity(ModBlocks.CRYO_REVIVER_BLOCK_ENTITY_TYPE, pos, state),
    WorldlyContainer, IWindHolder, MenuProvider {

    val items: NonNullList<ItemStack> = NonNullList.withSize(3, ItemStack.EMPTY)
    val windStorage = WindStorage(capacity = 12_000, maxReceive = 120, maxExtract = 120)

    var reviveTime: Int = 0
    var reviveTimeTotal: Int = 120
    var statusCode: Int = CryoReviverMenu.STATUS_IDLE
    var activeRecipeIndex: Int = -1

    // Identifiant d'item synchronisé au client pour le rendu 3D dans la chambre vitrée
    var clientDisplayItemId: Identifier? = null

    val dataAccess: ContainerData = object : ContainerData {
        override fun get(index: Int): Int = when (index) {
            0 -> windStorage.wind
            1 -> windStorage.capacity
            2 -> reviveTime
            3 -> reviveTimeTotal
            4 -> statusCode
            5 -> activeRecipeIndex
            else -> 0
        }

        override fun set(index: Int, value: Int) {
            when (index) {
                0 -> windStorage.wind = value
                1 -> windStorage.capacity = value
                2 -> reviveTime = value
                3 -> reviveTimeTotal = value
                4 -> statusCode = value
                5 -> activeRecipeIndex = value
            }
        }

        override fun getCount(): Int = 6
    }

    override fun getWindStorage(side: Direction?): WindStorage = windStorage

    override fun getContainerSize(): Int = items.size

    override fun isEmpty(): Boolean = items.all { it.isEmpty }

    override fun getItem(slot: Int): ItemStack = items[slot]

    override fun removeItem(slot: Int, amount: Int): ItemStack {
        val stack = ContainerHelper.removeItem(items, slot, amount)
        if (!stack.isEmpty) {
            setChanged()
            syncClientRender()
        }
        return stack
    }

    override fun removeItemNoUpdate(slot: Int): ItemStack =
        ContainerHelper.takeItem(items, slot)

    override fun setItem(slot: Int, stack: ItemStack) {
        items[slot] = stack
        stack.limitSize(maxStackSize)
        setChanged()
        syncClientRender()
    }

    override fun stillValid(player: Player): Boolean =
        Container.stillValidBlockEntity(this, player)

    override fun clearContent() {
        items.clear()
        setChanged()
        syncClientRender()
    }

    override fun getDisplayName(): Component =
        Component.translatable("container.cryo-awakening.cryo_reviver")

    override fun createMenu(containerId: Int, playerInventory: Inventory, player: Player): AbstractContainerMenu =
        CryoReviverMenu(containerId, playerInventory, this, dataAccess)

    // Entonnoirs / Hoppers
    override fun getSlotsForFace(side: Direction): IntArray = when (side) {
        Direction.UP -> intArrayOf(0)
        Direction.DOWN -> intArrayOf(2)
        else -> intArrayOf(1)
    }

    override fun canPlaceItemThroughFace(index: Int, itemStack: ItemStack, direction: Direction?): Boolean = when (index) {
        0 -> CryoReviverRecipes.isValidSpecimen(itemStack)
        1 -> CryoReviverRecipes.isValidCatalyst(itemStack)
        else -> false
    }

    override fun canTakeItemThroughFace(index: Int, stack: ItemStack, direction: Direction): Boolean =
        index == 2

    /**
     * Renvoie l'ItemStack à faire flotter dans la chambre vitrée (côté client ou serveur) :
     * priorité au spécimen en cours de réanimation (slot 0), sinon le résultat prêt (slot 2).
     */
    fun getDisplayStack(): ItemStack {
        if (!items[0].isEmpty) return items[0]
        if (!items[2].isEmpty) return items[2]
        val id = clientDisplayItemId ?: return ItemStack.EMPTY
        val item = BuiltInRegistries.ITEM.getValue(id)
        return ItemStack(item)
    }

    private fun computeDisplayItemId(): String {
        val stack = when {
            !items[0].isEmpty -> items[0]
            !items[2].isEmpty -> items[2]
            else -> ItemStack.EMPTY
        }
        if (stack.isEmpty) return ""
        return BuiltInRegistries.ITEM.getKey(stack.item).toString()
    }

    private fun syncClientRender() {
        val lvl = level ?: return
        if (!lvl.isClientSide) {
            lvl.sendBlockUpdated(worldPosition, blockState, blockState, Block.UPDATE_CLIENTS)
        }
    }

    companion object {
        fun serverTick(level: Level, pos: BlockPos, state: BlockState, be: CryoReviverBlockEntity) {
            val specimen = be.items[0]
            val catalyst = be.items[1]
            val out = be.items[2]

            val recipeIdx = CryoReviverRecipes.findRecipeIndex(specimen, catalyst)
            val recipe = if (recipeIdx >= 0) CryoReviverRecipes.RECIPES[recipeIdx] else null
            be.activeRecipeIndex = recipeIdx

            var nowActive = false

            if (recipe != null) {
                val canFitOutput = out.isEmpty ||
                    (ItemStack.isSameItemSameComponents(out, recipe.output) &&
                        out.count + recipe.output.count <= out.maxStackSize)

                be.reviveTimeTotal = recipe.reviveTimeTicks

                if (!canFitOutput) {
                    be.statusCode = CryoReviverMenu.STATUS_OUTPUT_FULL
                    if (be.reviveTime > 0) {
                        be.reviveTime = maxOf(0, be.reviveTime - 1)
                        be.setChanged()
                    }
                } else {
                    // Coût Vent exact distribué uniformément sur toute la durée du craft
                    val nextTick = be.reviveTime + 1
                    val windNeeded = ((nextTick * recipe.windCost) / recipe.reviveTimeTicks) -
                        ((be.reviveTime * recipe.windCost) / recipe.reviveTimeTicks)

                    if (be.windStorage.wind >= windNeeded) {
                        be.windStorage.wind -= windNeeded
                        be.reviveTime = nextTick
                        be.statusCode = CryoReviverMenu.STATUS_REVIVING
                        nowActive = true

                        // Doux bourdonnement cristallin pendant la réanimation
                        if (be.reviveTime % 40 == 20) {
                            level.playSound(
                                null,
                                pos,
                                SoundEvents.AMETHYST_BLOCK_CHIME,
                                SoundSource.BLOCKS,
                                0.35f,
                                0.9f + (be.reviveTime.toFloat() / recipe.reviveTimeTicks.toFloat()) * 0.5f
                            )
                        }

                        if (be.reviveTime >= recipe.reviveTimeTicks) {
                            be.reviveTime = 0
                            specimen.shrink(1)
                            catalyst.shrink(1)

                            if (out.isEmpty) {
                                be.items[2] = recipe.output.copy()
                            } else {
                                out.grow(recipe.output.count)
                            }

                            if (level is ServerLevel) {
                                level.playSound(
                                    null,
                                    pos,
                                    SoundEvents.AMETHYST_BLOCK_RESONATE,
                                    SoundSource.BLOCKS,
                                    0.95f,
                                    1.25f
                                )
                                level.sendParticles(
                                    ParticleTypes.HAPPY_VILLAGER,
                                    pos.x + 0.5, pos.y + 0.75, pos.z + 0.5,
                                    14, 0.32, 0.25, 0.32, 0.04
                                )
                                level.sendParticles(
                                    ParticleTypes.GLOW,
                                    pos.x + 0.5, pos.y + 0.65, pos.z + 0.5,
                                    10, 0.22, 0.22, 0.22, 0.02
                                )
                            }
                            be.syncClientRender()
                        }
                        be.setChanged()
                    } else {
                        be.statusCode = CryoReviverMenu.STATUS_NO_WIND
                        if (be.reviveTime > 0) {
                            be.reviveTime = maxOf(0, be.reviveTime - 1)
                            be.setChanged()
                        }
                    }
                }
            } else {
                be.statusCode = CryoReviverMenu.STATUS_IDLE
                if (be.reviveTime > 0) {
                    be.reviveTime = maxOf(0, be.reviveTime - 2)
                    be.setChanged()
                }
            }

            // Met à jour l'état lumineux/actif du bloc uniquement lors d'un changement
            if (state.getValue(CryoReviverBlock.ACTIVE) != nowActive) {
                val updated = state.setValue(CryoReviverBlock.ACTIVE, nowActive)
                level.setBlock(pos, updated, Block.UPDATE_ALL)
                level.sendBlockUpdated(pos, state, updated, Block.UPDATE_CLIENTS)
            }
        }
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.putInt("revive_time", reviveTime)
        output.putInt("revive_time_total", reviveTimeTotal)
        output.putString("display_item", computeDisplayItemId())
        windStorage.save(output)
        ContainerHelper.saveAllItems(output, items)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        reviveTime = input.getInt("revive_time").orElse(0)
        reviveTimeTotal = input.getInt("revive_time_total").orElse(120)
        val disp = input.getString("display_item").orElse("")
        clientDisplayItemId = if (disp.isNotEmpty()) Identifier.tryParse(disp) else null
        windStorage.load(input)
        ContainerHelper.loadAllItems(input, items)
    }

    override fun getUpdatePacket(): Packet<ClientGamePacketListener> =
        ClientboundBlockEntityDataPacket.create(this)

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag {
        val tag = super.getUpdateTag(registries)
        tag.putInt("wind_amount", windStorage.wind)
        tag.putInt("wind_capacity", windStorage.capacity)
        tag.putInt("revive_time", reviveTime)
        tag.putInt("revive_time_total", reviveTimeTotal)
        tag.putString("display_item", computeDisplayItemId())
        return tag
    }
}
