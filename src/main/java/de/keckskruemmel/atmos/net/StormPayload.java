package de.keckskruemmel.atmos.net;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record StormPayload(int blizzardMode, boolean push, List<HurricaneInfo> hurricanes, List<BlizzardInfo> blizzards) implements CustomPacketPayload {
	public static final Type<StormPayload> TYPE = new Type<>(Atmos.id("storms"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StormPayload> CODEC = CustomPacketPayload.codec(StormPayload::write, StormPayload::read);
	public static final int MAX = 8;

	public record HurricaneInfo(long id, float x, float z, float vx, float vz, float wind, float eye) {
	}

	public record BlizzardInfo(long id, float x, float z, float vx, float vz, float radius, float strength) {
	}

	private void write(FriendlyByteBuf buf) {
		buf.writeVarInt(blizzardMode);
		buf.writeBoolean(push);
		int n = Math.min(hurricanes.size(), MAX);
		buf.writeVarInt(n);
		for (HurricaneInfo h : hurricanes.subList(0, n)) {
			buf.writeLong(h.id);
			buf.writeFloat(h.x);
			buf.writeFloat(h.z);
			buf.writeFloat(h.vx);
			buf.writeFloat(h.vz);
			buf.writeFloat(h.wind);
			buf.writeFloat(h.eye);
		}
		n = Math.min(blizzards.size(), MAX);
		buf.writeVarInt(n);
		for (BlizzardInfo b : blizzards.subList(0, n)) {
			buf.writeLong(b.id);
			buf.writeFloat(b.x);
			buf.writeFloat(b.z);
			buf.writeFloat(b.vx);
			buf.writeFloat(b.vz);
			buf.writeFloat(b.radius);
			buf.writeFloat(b.strength);
		}
	}

	private static StormPayload read(FriendlyByteBuf buf) {
		int mode = buf.readVarInt();
		boolean push = buf.readBoolean();
		int n = Math.min(buf.readVarInt(), MAX);
		List<HurricaneInfo> hs = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			hs.add(new HurricaneInfo(buf.readLong(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
		}
		n = Math.min(buf.readVarInt(), MAX);
		List<BlizzardInfo> bs = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			bs.add(new BlizzardInfo(buf.readLong(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
		}
		return new StormPayload(mode, push, hs, bs);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
