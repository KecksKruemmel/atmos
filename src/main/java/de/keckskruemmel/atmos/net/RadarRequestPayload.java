package de.keckskruemmel.atmos.net;


import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

public record RadarRequestPayload(BlockPos pos, int scale, boolean map) {

	public void write(FriendlyByteBuf buf) {
		buf.writeBlockPos(pos);
		buf.writeVarInt(scale);
		buf.writeBoolean(map);
	}

	public static RadarRequestPayload read(FriendlyByteBuf buf) {
		return new RadarRequestPayload(buf.readBlockPos(), buf.readVarInt(), buf.readBoolean());
	}
}
