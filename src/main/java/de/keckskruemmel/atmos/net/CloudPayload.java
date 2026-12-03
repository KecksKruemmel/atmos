package de.keckskruemmel.atmos.net;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CloudPayload(int x0, int z0, byte[] deck, byte[] heaps, List<Storm> storms) implements CustomPacketPayload {
	public static final int SIZE = 32, CELL = 64, MAX_STORMS = 32;
	public static final Type<CloudPayload> TYPE = new Type<>(Atmos.id("clouds"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CloudPayload> CODEC = CustomPacketPayload.codec(CloudPayload::write, CloudPayload::read);

	public record Storm(long id, float x, float z, float vx, float vz, float radius, float intensity, boolean supercell) {
	}

	private void write(FriendlyByteBuf buf) {
		buf.writeVarInt(x0);
		buf.writeVarInt(z0);
		buf.writeBytes(deck, 0, SIZE * SIZE);
		buf.writeBytes(heaps, 0, SIZE * SIZE);
		int n = Math.min(storms.size(), MAX_STORMS);
		buf.writeVarInt(n);
		for (Storm s : storms.subList(0, n)) {
			buf.writeLong(s.id);
			buf.writeFloat(s.x);
			buf.writeFloat(s.z);
			buf.writeFloat(s.vx);
			buf.writeFloat(s.vz);
			buf.writeFloat(s.radius);
			buf.writeFloat(s.intensity);
			buf.writeBoolean(s.supercell);
		}
	}

	private static CloudPayload read(FriendlyByteBuf buf) {
		int x0 = buf.readVarInt(), z0 = buf.readVarInt();
		byte[] deck = new byte[SIZE * SIZE], heaps = new byte[SIZE * SIZE];
		buf.readBytes(deck);
		buf.readBytes(heaps);
		int n = Math.min(buf.readVarInt(), MAX_STORMS);
		List<Storm> storms = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			storms.add(new Storm(buf.readLong(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
					buf.readFloat(), buf.readBoolean()));
		}
		return new CloudPayload(x0, z0, deck, heaps, storms);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
