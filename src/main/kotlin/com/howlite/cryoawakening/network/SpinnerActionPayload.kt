package com.howlite.cryoawakening.network

import com.howlite.cryoawakening.CryoAwakening
import io.netty.buffer.ByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * Payload réseau C2S envoyé par le client qui pilote l'Aérouage (client-authoritative,
 * comme Boat / Horse) pour synchroniser l'état visuel, les boosts, et le démontage au serveur.
 */
data class SpinnerActionPayload(
    val spinnerId: Int,
    val rideMode: Int,
    val wallFacing: Int,
    val spinSpeed: Float,
    val boostTicks: Int,
    val railPitch: Float,
    val dismount: Boolean
) : CustomPacketPayload {

    companion object {
        val ID: CustomPacketPayload.Type<SpinnerActionPayload> =
            CustomPacketPayload.Type(CryoAwakening.id("spinner_state_sync"))

        val CODEC: StreamCodec<ByteBuf, SpinnerActionPayload> = StreamCodec.of(
            { buf, payload ->
                buf.writeInt(payload.spinnerId)
                buf.writeByte(payload.rideMode)
                buf.writeByte(payload.wallFacing)
                buf.writeFloat(payload.spinSpeed)
                buf.writeShort(payload.boostTicks)
                buf.writeFloat(payload.railPitch)
                buf.writeBoolean(payload.dismount)
            },
            { buf ->
                SpinnerActionPayload(
                    spinnerId = buf.readInt(),
                    rideMode = buf.readByte().toInt(),
                    wallFacing = buf.readByte().toInt(),
                    spinSpeed = buf.readFloat(),
                    boostTicks = buf.readShort().toInt(),
                    railPitch = buf.readFloat(),
                    dismount = buf.readBoolean()
                )
            }
        )
    }

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = ID
}
