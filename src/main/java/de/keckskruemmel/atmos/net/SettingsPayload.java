package de.keckskruemmel.atmos.net;


import de.keckskruemmel.atmos.sim.Setting;
import net.minecraft.network.FriendlyByteBuf;

public record SettingsPayload(int[] values, boolean editable, boolean open) {

	public void write(FriendlyByteBuf buf) {
		buf.writeVarIntArray(values);
		buf.writeBoolean(editable);
		buf.writeBoolean(open);
	}

	public static SettingsPayload read(FriendlyByteBuf buf) {
		int[] raw = buf.readVarIntArray(64);
		int[] values = new int[Setting.values().length];
		for (Setting s : Setting.values()) {
			values[s.ordinal()] = s.ordinal() < raw.length ? s.clamp(raw[s.ordinal()]) : s.def;
		}
		return new SettingsPayload(values, buf.readBoolean(), buf.readBoolean());
	}
}
