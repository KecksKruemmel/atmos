package de.keckskruemmel.atmos.net;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SettingsChangePayload(int index, int value) implements CustomPacketPayload {
	public static final Type<SettingsChangePayload> TYPE = new Type<>(Atmos.id("settings_change"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SettingsChangePayload> CODEC = CustomPacketPayload.codec(SettingsChangePayload::write,
			SettingsChangePayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeVarInt(index);
		buf.writeVarInt(value);
	}

	private static SettingsChangePayload read(FriendlyByteBuf buf) {
		return new SettingsChangePayload(buf.readVarInt(), buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
