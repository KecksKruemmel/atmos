package de.keckskruemmel.atmos.net;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RadarRequestPayload(BlockPos pos, int scale, boolean map) implements CustomPacketPayload {
	public static final Type<RadarRequestPayload> TYPE = new Type<>(Atmos.id("radar_request"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RadarRequestPayload> CODEC = CustomPacketPayload.codec(RadarRequestPayload::write, RadarRequestPayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeBlockPos(pos);
		buf.writeVarInt(scale);
		buf.writeBoolean(map);
	}

	private static RadarRequestPayload read(FriendlyByteBuf buf) {
		return new RadarRequestPayload(buf.readBlockPos(), buf.readVarInt(), buf.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
