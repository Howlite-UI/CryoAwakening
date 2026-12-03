package com.howlite.cryoawakening.network

import com.howlite.cryoawakening.CryoAwakening
import io.netty.buffer.ByteBuf
import net.minecraft.core.BlockPos
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * Payload Client -> Serveur pour interagir avec la Table d'Excavation :
 * - ACTION_DIG (0) : coup d'outil (tool = 0 Burin / 1 Pinceau) à la cellule (cellX, cellY)
 * - ACTION_EXTRACT (1) : extrait immédiatement les fossiles déjà sécurisés et termine la dalle
 * - ACTION_START_NEXT (2) : charge la prochaine dalle depuis le slot d'entrée
 */
data class ExcavationActionPayload(
    val pos: BlockPos,
    val action: Int,
    val cellX: Int,
    val cellY: Int,
    val tool: Int
) : CustomPacketPayload {

    companion object {
        const val ACTION_DIG: Int = 0
        const val ACTION_EXTRACT: Int = 1
        const val ACTION_START_NEXT: Int = 2

        val ID: CustomPacketPayload.Type<ExcavationActionPayload> =
            CustomPacketPayload.Type(CryoAwakening.id("excavation_action"))

        val CODEC: StreamCodec<ByteBuf, ExcavationActionPayload> = StreamCodec.of(
            { buf, p ->
                BlockPos.STREAM_CODEC.encode(buf, p.pos)
                buf.writeByte(p.action)
                buf.writeByte(p.cellX)
                buf.writeByte(p.cellY)
                buf.writeByte(p.tool)
            },
            { buf ->
                ExcavationActionPayload(
                    pos = BlockPos.STREAM_CODEC.decode(buf),
                    action = buf.readByte().toInt(),
                    cellX = buf.readByte().toInt(),
                    cellY = buf.readByte().toInt(),
                    tool = buf.readByte().toInt()
                )
            }
        )
    }

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = ID
}
