package de.keckskruemmel.atmos.net;


import net.minecraft.network.FriendlyByteBuf;

public record SettingsChangePayload(int index, int value) {

	public void write(FriendlyByteBuf buf) {
		buf.writeVarInt(index);
		buf.writeVarInt(value);
	}

	public static SettingsChangePayload read(FriendlyByteBuf buf) {
		return new SettingsChangePayload(buf.readVarInt(), buf.readVarInt());
	}
}
