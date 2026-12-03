package de.keckskruemmel.atmos.net;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record NetherPayload(int kind, float strength) implements CustomPacketPayload {
	public static final Type<NetherPayload> TYPE = new Type<>(Atmos.id("nether"));
	public static final StreamCodec<RegistryFriendlyByteBuf, NetherPayload> CODEC = CustomPacketPayload.codec(NetherPayload::write, NetherPayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeVarInt(kind + 1);
		buf.writeFloat(strength);
	}

	private static NetherPayload read(FriendlyByteBuf buf) {
		int kind = Math.min(buf.readVarInt(), 5) - 1;
		return new NetherPayload(kind, Math.max(0, Math.min(1, buf.readFloat())));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
