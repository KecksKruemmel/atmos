package de.keckskruemmel.atmos.net;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record WeatherSyncPayload(float precip, float thunder, float windX, float windZ, float hail, float fog,
		List<TornadoInfo> tornados, float year) implements CustomPacketPayload {
	public static final Type<WeatherSyncPayload> TYPE = new Type<>(Atmos.id("sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WeatherSyncPayload> CODEC = CustomPacketPayload.codec(WeatherSyncPayload::write, WeatherSyncPayload::read);

	/** Sent as precipitation when Atmos leaves the overworld weather to Minecraft. */
	public static final float OFF = -1;

	public record TornadoInfo(long id, double x, double z, float vx, float vz, float width, int ef) {
	}

	private void write(FriendlyByteBuf buf) {
		buf.writeFloat(precip);
		buf.writeFloat(thunder);
		buf.writeFloat(windX);
		buf.writeFloat(windZ);
		buf.writeFloat(hail);
		buf.writeFloat(fog);
		buf.writeVarInt(tornados.size());
		for (TornadoInfo t : tornados) {
			buf.writeLong(t.id);
			buf.writeDouble(t.x);
			buf.writeDouble(t.z);
			buf.writeFloat(t.vx);
			buf.writeFloat(t.vz);
			buf.writeFloat(t.width);
			buf.writeVarInt(t.ef);
		}
		buf.writeFloat(year);
	}

	private static WeatherSyncPayload read(FriendlyByteBuf buf) {
		float precip = buf.readFloat(), thunder = buf.readFloat(), wx = buf.readFloat(), wz = buf.readFloat();
		float hail = buf.readFloat(), fog = buf.readFloat();
		int n = Math.min(buf.readVarInt(), 64);
		List<TornadoInfo> list = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			list.add(new TornadoInfo(buf.readLong(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt()));
		}
		return new WeatherSyncPayload(precip, thunder, wx, wz, hail, fog, list, buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
