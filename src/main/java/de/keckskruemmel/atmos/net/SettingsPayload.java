package de.keckskruemmel.atmos.net;

import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.sim.Setting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SettingsPayload(int[] values, boolean editable, boolean open) implements CustomPacketPayload {
	public static final Type<SettingsPayload> TYPE = new Type<>(Atmos.id("settings"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SettingsPayload> CODEC = CustomPacketPayload.codec(SettingsPayload::write, SettingsPayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeVarIntArray(values);
		buf.writeBoolean(editable);
		buf.writeBoolean(open);
	}

	private static SettingsPayload read(FriendlyByteBuf buf) {
		int[] raw = buf.readVarIntArray(64);
		int[] values = new int[Setting.values().length];
		for (Setting s : Setting.values()) {
			values[s.ordinal()] = s.ordinal() < raw.length ? s.clamp(raw[s.ordinal()]) : s.def;
		}
		return new SettingsPayload(values, buf.readBoolean(), buf.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
