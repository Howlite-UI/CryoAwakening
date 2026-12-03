package com.howlite.cryoawakening.network

import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.excavation.ExcavationGame
import io.netty.buffer.ByteBuf
import net.minecraft.core.BlockPos
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * Payload Serveur -> Client synchronisant l'état complet de la grille 10×8 d'une Table d'Excavation.
 * Les objets cachés ne sont transmis que pour les cases déjà dégagées (ou en fin de dalle) afin
 * de conserver le mystère tout en offrant un rendu instantané côté client !
 */
data class ExcavationSyncPayload(
    val pos: BlockPos,
    val slabType: Int,
    val status: Int,
    val crack: Int,
    val layers: ByteArray,
    val visibleObjectTypes: ByteArray, // 0 = rien/caché, sinon HiddenObjectType.id
    val visibleObjectSlots: ByteArray, // 0 = rien, 1..3 = index d'objet (pour colorer/surligner quand sécurisé)
    val objectTypeIds: IntArray,       // Types des objets sécurisés (ou tous en fin de partie), 0 si encore caché
    val objectUncoveredMask: Int,      // Bitmask des objets sécurisés (bit 0 = principal, bits 1..2 = bonus)
    val totalObjects: Int,
    val lastHitX: Int,
    val lastHitY: Int,
    val lastHitFlags: Int              // bit 0 = hardRock, bit 1 = newlyUncovered, bit 2 = won, bit 3 = collapsed
) : CustomPacketPayload {

    companion object {
        const val FLAG_HARD_ROCK: Int = 1
        const val FLAG_NEWLY_UNCOVERED: Int = 2
        const val FLAG_WON: Int = 4
        const val FLAG_COLLAPSED: Int = 8

        val ID: CustomPacketPayload.Type<ExcavationSyncPayload> =
            CustomPacketPayload.Type(CryoAwakening.id("excavation_sync"))

        val CODEC: StreamCodec<ByteBuf, ExcavationSyncPayload> = StreamCodec.of(
            { buf, p ->
                BlockPos.STREAM_CODEC.encode(buf, p.pos)
                buf.writeByte(p.slabType)
                buf.writeByte(p.status)
                buf.writeByte(p.crack)
                buf.writeBytes(p.layers, 0, ExcavationGame.CELL_COUNT)
                buf.writeBytes(p.visibleObjectTypes, 0, ExcavationGame.CELL_COUNT)
                buf.writeBytes(p.visibleObjectSlots, 0, ExcavationGame.CELL_COUNT)
                buf.writeByte(p.objectTypeIds.size)
                for (id in p.objectTypeIds) buf.writeByte(id)
                buf.writeByte(p.objectUncoveredMask)
                buf.writeByte(p.totalObjects)
                buf.writeByte(p.lastHitX)
                buf.writeByte(p.lastHitY)
                buf.writeByte(p.lastHitFlags)
            },
            { buf ->
                val pos = BlockPos.STREAM_CODEC.decode(buf)
                val slabType = buf.readByte().toInt()
                val status = buf.readByte().toInt()
                val crack = buf.readByte().toInt()
                val layers = ByteArray(ExcavationGame.CELL_COUNT)
                val visTypes = ByteArray(ExcavationGame.CELL_COUNT)
                val visSlots = ByteArray(ExcavationGame.CELL_COUNT)
                buf.readBytes(layers)
                buf.readBytes(visTypes)
                buf.readBytes(visSlots)
                val objCount = buf.readByte().toInt().coerceIn(0, 8)
                val objIds = IntArray(objCount) { buf.readByte().toInt() }
                val mask = buf.readByte().toInt()
                val totalObjects = buf.readByte().toInt()
                val hitX = buf.readByte().toInt()
                val hitY = buf.readByte().toInt()
                val hitFlags = buf.readByte().toInt()
                ExcavationSyncPayload(
                    pos, slabType, status, crack,
                    layers, visTypes, visSlots,
                    objIds, mask, totalObjects,
                    hitX, hitY, hitFlags
                )
            }
        )
    }

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = ID

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExcavationSyncPayload) return false
        return pos == other.pos && slabType == other.slabType && status == other.status && crack == other.crack &&
            layers.contentEquals(other.layers) && visibleObjectTypes.contentEquals(other.visibleObjectTypes)
    }

    override fun hashCode(): Int = pos.hashCode() * 31 + crack
}
