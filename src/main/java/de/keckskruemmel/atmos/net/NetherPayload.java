package de.keckskruemmel.atmos.net;


import net.minecraft.network.FriendlyByteBuf;

public record NetherPayload(int kind, float strength) {

	public void write(FriendlyByteBuf buf) {
		buf.writeVarInt(kind + 1);
		buf.writeFloat(strength);
	}

	public static NetherPayload read(FriendlyByteBuf buf) {
		int kind = Math.min(buf.readVarInt(), 5) - 1;
		return new NetherPayload(kind, Math.max(0, Math.min(1, buf.readFloat())));
	}
}
