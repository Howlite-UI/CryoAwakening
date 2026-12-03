package com.howlite.cryoawakening.block.entity

import com.howlite.cryoawakening.ModBlocks
import com.howlite.cryoawakening.excavation.ExcavationGame
import com.howlite.cryoawakening.network.ExcavationSyncPayload
import com.howlite.cryoawakening.screen.ExcavationTableMenu
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.core.BlockPos
import net.minecraft.core.NonNullList
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Container
import net.minecraft.world.ContainerHelper
import net.minecraft.world.MenuProvider
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerData
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput

/**
 * ExcavationTableBlockEntity
 *
 * Contient :
 * - Slot 0 : Entrée des blocs fossiles bruts (Fossilized Shale / Glacial Amber)
 * - Slots 1..3 : Plateau de sortie des Spécimens Intacts et trésors bonus dégagés
 * - L'état persistant de la dalle 10×8 en cours de dégagement (sauvegardé sur disque)
 */
class ExcavationTableBlockEntity(pos: BlockPos, state: BlockState) :
    BlockEntity(ModBlocks.EXCAVATION_TABLE_BLOCK_ENTITY_TYPE, pos, state),
    Container, MenuProvider {

    val items: NonNullList<ItemStack> = NonNullList.withSize(4, ItemStack.EMPTY)
    val board: ExcavationGame.BoardState = ExcavationGame.BoardState()
    private var rewardsDispensed: Boolean = false

    // Synchronise les coordonnées 32-bit complètes du BlockPos (découpées en 6 mots 16-bit pour ContainerData)
    val posData: ContainerData = object : ContainerData {
        override fun get(index: Int): Int = when (index) {
            0 -> worldPosition.x and 0xFFFF
            1 -> (worldPosition.x ushr 16) and 0xFFFF
            2 -> worldPosition.y and 0xFFFF
            3 -> (worldPosition.y ushr 16) and 0xFFFF
            4 -> worldPosition.z and 0xFFFF
            5 -> (worldPosition.z ushr 16) and 0xFFFF
            else -> 0
        }

        override fun set(index: Int, value: Int) {}
        override fun getCount(): Int = 6
    }

    override fun getContainerSize(): Int = items.size

    override fun isEmpty(): Boolean = items.all { it.isEmpty }

    override fun getItem(slot: Int): ItemStack = items[slot]

    override fun removeItem(slot: Int, amount: Int): ItemStack {
        val stack = ContainerHelper.removeItem(items, slot, amount)
        if (!stack.isEmpty) setChanged()
        return stack
    }

    override fun removeItemNoUpdate(slot: Int): ItemStack =
        ContainerHelper.takeItem(items, slot)

    override fun setItem(slot: Int, stack: ItemStack) {
        items[slot] = stack
        stack.limitSize(maxStackSize)
        setChanged()
        if (slot == 0 && !stack.isEmpty && level?.isClientSide == false) {
            if (tryAutoStartFromInput()) {
                syncToNearbyViewers()
            }
        }
    }

    override fun stillValid(player: Player): Boolean =
        Container.stillValidBlockEntity(this, player)

    override fun clearContent() {
        items.clear()
        setChanged()
    }

    override fun getDisplayName(): Component =
        Component.translatable("container.cryo-awakening.excavation_table")

    override fun createMenu(containerId: Int, playerInventory: Inventory, player: Player): AbstractContainerMenu =
        ExcavationTableMenu(containerId, playerInventory, this, posData)

    /**
     * Si la table est libre (IDLE) et qu'une dalle fossile valide est dans le slot 0,
     * consomme 1 bloc et génère une nouvelle grille 10×8 prête à être excavée !
     */
    fun tryAutoStartFromInput(): Boolean {
        val lvl = level as? ServerLevel ?: return false
        if (board.status != ExcavationGame.STATUS_IDLE) return false

        val input = items[0]
        val slabType = ExcavationGame.getSlabTypeForStack(input)
        if (slabType == ExcavationGame.SLAB_NONE) return false

        input.shrink(1)
        ExcavationGame.generateBoard(board, slabType, lvl.random)
        rewardsDispensed = false
        setChanged()
        return true
    }

    fun handleStartNext(player: ServerPlayer) {
        val lvl = level as? ServerLevel ?: return
        if (board.status == ExcavationGame.STATUS_WON || board.status == ExcavationGame.STATUS_COLLAPSED) {
            if (!rewardsDispensed) {
                dispenseRewards(player)
            }
            board.reset()
            rewardsDispensed = false
            setChanged()
        }
        if (board.status == ExcavationGame.STATUS_IDLE) {
            if (tryAutoStartFromInput()) {
                lvl.playSound(null, worldPosition, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7f, 1.1f)
            }
        }
        syncToPlayer(player)
    }

    fun handleDig(player: ServerPlayer, cellX: Int, cellY: Int, tool: Int) {
        val lvl = level as? ServerLevel ?: return
        if (board.status != ExcavationGame.STATUS_ACTIVE) {
            syncToPlayer(player)
            return
        }

        val clampedTool = if (tool == ExcavationGame.TOOL_BRUSH) ExcavationGame.TOOL_BRUSH else ExcavationGame.TOOL_CHISEL
        val result = ExcavationGame.applyToolHit(board, cellX, cellY, clampedTool)
        if (!result.changed) return

        var flags = 0
        if (result.hitHardRock) flags = flags or ExcavationSyncPayload.FLAG_HARD_ROCK
        if (result.newlyUncovered.isNotEmpty()) flags = flags or ExcavationSyncPayload.FLAG_NEWLY_UNCOVERED
        if (result.finishedWon) flags = flags or ExcavationSyncPayload.FLAG_WON
        if (result.collapsed) flags = flags or ExcavationSyncPayload.FLAG_COLLAPSED

        // Sons immersifs côté serveur
        when {
            result.hitHardRock -> {
                lvl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.35f, 1.7f)
            }
            clampedTool == ExcavationGame.TOOL_CHISEL -> {
                val s = if (board.slabType == ExcavationGame.SLAB_AMBER) SoundEvents.GLASS_HIT else SoundEvents.STONE_BREAK
                lvl.playSound(null, worldPosition, s, SoundSource.BLOCKS, 0.65f, 0.85f + lvl.random.nextFloat() * 0.25f)
            }
            else -> {
                lvl.playSound(null, worldPosition, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 0.85f, 1.05f + lvl.random.nextFloat() * 0.2f)
            }
        }

        if (result.newlyUncovered.isNotEmpty()) {
            lvl.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.9f, 1.35f)
        }

        if (result.finishedWon) {
            lvl.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6f, 1.35f)
            dispenseRewards(player)
        } else if (result.collapsed) {
            lvl.playSound(null, worldPosition, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.0f, 0.65f)
            dispenseRewards(player)
        }

        setChanged()
        syncToPlayer(player, cellX, cellY, flags)
    }

    /**
     * Permet au joueur d'extraire immédiatement les récompenses déjà dégagées à 100%
     * sans risquer d'effondrer la dalle pour les trésors restants.
     */
    fun handleExtractEarly(player: ServerPlayer) {
        val lvl = level as? ServerLevel ?: return
        if (board.status != ExcavationGame.STATUS_ACTIVE) {
            handleStartNext(player)
            return
        }
        if (!board.isMainUncovered() && board.objects.none { it.uncovered }) {
            syncToPlayer(player)
            return
        }

        board.status = ExcavationGame.STATUS_WON
        dispenseRewards(player)
        lvl.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.9f, 1.25f)
        setChanged()
        syncToPlayer(player, -1, -1, ExcavationSyncPayload.FLAG_WON)
    }

    private fun dispenseRewards(player: ServerPlayer) {
        if (rewardsDispensed) return
        rewardsDispensed = true
        val lvl = level ?: return
        val rewards = board.collectSecuredRewards()

        for (reward in rewards) {
            if (reward.isEmpty) continue
            var remaining = insertIntoOutputSlots(reward)
            if (!remaining.isEmpty) {
                if (!player.inventory.add(remaining)) {
                    Block.popResource(lvl, worldPosition.above(), remaining)
                }
            }
        }
        setChanged()
    }

    private fun insertIntoOutputSlots(stack: ItemStack): ItemStack {
        val copy = stack.copy()
        // 1. Empiler dans les slots de sortie existants (1..3)
        for (slot in 1..3) {
            val cur = items[slot]
            if (!cur.isEmpty && ItemStack.isSameItemSameComponents(cur, copy) && cur.count < cur.maxStackSize) {
                val transfer = minOf(copy.count, cur.maxStackSize - cur.count)
                cur.grow(transfer)
                copy.shrink(transfer)
                if (copy.isEmpty) return ItemStack.EMPTY
            }
        }
        // 2. Placer dans un slot de sortie vide (1..3)
        for (slot in 1..3) {
            if (items[slot].isEmpty) {
                items[slot] = copy.copy()
                return ItemStack.EMPTY
            }
        }
        return copy
    }

    fun buildSyncPayload(hitX: Int = -1, hitY: Int = -1, hitFlags: Int = 0): ExcavationSyncPayload {
        val visTypes = ByteArray(ExcavationGame.CELL_COUNT)
        val visSlots = ByteArray(ExcavationGame.CELL_COUNT)
        val revealAll = board.status == ExcavationGame.STATUS_WON || board.status == ExcavationGame.STATUS_COLLAPSED

        for (y in 0 until ExcavationGame.HEIGHT) {
            for (x in 0 until ExcavationGame.WIDTH) {
                val idx = board.index(x, y)
                val slotNum = board.objectMap[idx].toInt()
                if (slotNum > 0 && (board.layers[idx] <= 0 || revealAll)) {
                    val obj = board.objects.getOrNull(slotNum - 1)
                    if (obj != null) {
                        visTypes[idx] = obj.type.id.toByte()
                        visSlots[idx] = slotNum.toByte()
                    }
                }
            }
        }

        val objIds = IntArray(board.objects.size) { i ->
            val obj = board.objects[i]
            if (obj.uncovered || revealAll) obj.type.id else 0
        }
        var mask = 0
        for (i in board.objects.indices) {
            if (board.objects[i].uncovered) {
                mask = mask or (1 shl i)
            }
        }

        return ExcavationSyncPayload(
            pos = worldPosition,
            slabType = board.slabType,
            status = board.status,
            crack = board.crack,
            layers = board.layers.copyOf(),
            visibleObjectTypes = visTypes,
            visibleObjectSlots = visSlots,
            objectTypeIds = objIds,
            objectUncoveredMask = mask,
            totalObjects = board.objects.size,
            lastHitX = hitX,
            lastHitY = hitY,
            lastHitFlags = hitFlags
        )
    }

    fun syncToPlayer(player: ServerPlayer, hitX: Int = -1, hitY: Int = -1, hitFlags: Int = 0) {
        ServerPlayNetworking.send(player, buildSyncPayload(hitX, hitY, hitFlags))
    }

    private fun syncToNearbyViewers() {
        val lvl = level as? ServerLevel ?: return
        val payload = buildSyncPayload()
        for (p in lvl.players()) {
            if (p.containerMenu is ExcavationTableMenu && p.distanceToSqr(worldPosition.x + 0.5, worldPosition.y + 0.5, worldPosition.z + 0.5) <= 64.0) {
                ServerPlayNetworking.send(p, payload)
            }
        }
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        ContainerHelper.saveAllItems(output, items)
        output.putInt("slab_type", board.slabType)
        output.putInt("status", board.status)
        output.putInt("crack", board.crack)
        output.putBoolean("rewards_dispensed", rewardsDispensed)
        output.putIntArray("layers", IntArray(ExcavationGame.CELL_COUNT) { board.layers[it].toInt() })
        output.putIntArray("obj_map", IntArray(ExcavationGame.CELL_COUNT) { board.objectMap[it].toInt() })

        // Sérialise la liste des objets (4 ints par objet : typeId, originX, originY, uncovered)
        val objPacked = IntArray(board.objects.size * 4)
        for (i in board.objects.indices) {
            val o = board.objects[i]
            objPacked[i * 4] = o.type.id
            objPacked[i * 4 + 1] = o.originX
            objPacked[i * 4 + 2] = o.originY
            objPacked[i * 4 + 3] = if (o.uncovered) 1 else 0
        }
        output.putIntArray("objects", objPacked)
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        ContainerHelper.loadAllItems(input, items)
        board.reset()
        board.slabType = input.getIntOr("slab_type", ExcavationGame.SLAB_NONE)
        board.status = input.getIntOr("status", ExcavationGame.STATUS_IDLE)
        board.crack = input.getIntOr("crack", 0)
        rewardsDispensed = input.getBooleanOr("rewards_dispensed", false)

        val savedLayers = input.getIntArray("layers").orElse(null)
        if (savedLayers != null && savedLayers.size == ExcavationGame.CELL_COUNT) {
            for (i in 0 until ExcavationGame.CELL_COUNT) board.layers[i] = savedLayers[i].toByte()
        }
        val savedMap = input.getIntArray("obj_map").orElse(null)
        if (savedMap != null && savedMap.size == ExcavationGame.CELL_COUNT) {
            for (i in 0 until ExcavationGame.CELL_COUNT) board.objectMap[i] = savedMap[i].toByte()
        }
        val savedObjs = input.getIntArray("objects").orElse(null)
        if (savedObjs != null && savedObjs.size % 4 == 0) {
            val count = savedObjs.size / 4
            for (i in 0 until count) {
                val type = ExcavationGame.HiddenObjectType.byId(savedObjs[i * 4]) ?: continue
                val ox = savedObjs[i * 4 + 1]
                val oy = savedObjs[i * 4 + 2]
                val unc = savedObjs[i * 4 + 3] == 1
                board.objects.add(ExcavationGame.PlacedObject(i, type, ox, oy, unc))
            }
        }
    }
}
