package de.keckskruemmel.atmos.net;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RadarPayload(boolean open, BlockPos pos, int cx, int cz, int scale, int size, byte[] precip, byte[] flags,
		byte[] terrain, List<FrontLine> fronts, List<Marker> markers, List<Line> lines) implements CustomPacketPayload {
	public static final Type<RadarPayload> TYPE = new Type<>(Atmos.id("radar"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RadarPayload> CODEC = CustomPacketPayload.codec(RadarPayload::write, RadarPayload::read);
	public static final int FLAG_HAIL = 1, FLAG_SNOW = 2;
	public static final int MAX_FRONTS = 64, MAX_MARKERS = 128, MAX_LINES = 32;
	public static final int LOW = 0, HIGH = 1, TORNADO = 2, SUPERCELL = 3, HURRICANE = 4;
	public static final int TERRAIN_DEEP = 1, TERRAIN_OCEAN = 2, TERRAIN_RIVER = 3, TERRAIN_BEACH = 4, TERRAIN_LAND = 5, TERRAIN_FOREST = 6,
			TERRAIN_DRY = 7, TERRAIN_SNOW = 8, TERRAIN_MOUNTAIN = 9, TERRAIN_JUNGLE = 10, TERRAIN_SWAMP = 11;

	public record FrontLine(int type, int[] xs, int[] zs) {
	}

	public record Marker(int kind, int x, int z, float vx, float vz, Component label) {
	}

	public record Line(int color, Component text) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(open);
		buf.writeBlockPos(pos);
		buf.writeVarInt(cx);
		buf.writeVarInt(cz);
		buf.writeVarInt(scale);
		buf.writeVarInt(size);
		buf.writeByteArray(precip);
		buf.writeByteArray(flags);
		buf.writeByteArray(terrain);
		int n = Math.min(fronts.size(), MAX_FRONTS);
		buf.writeVarInt(n);
		for (FrontLine f : fronts.subList(0, n)) {
			buf.writeVarInt(f.type);
			buf.writeVarIntArray(f.xs);
			buf.writeVarIntArray(f.zs);
		}
		n = Math.min(markers.size(), MAX_MARKERS);
		buf.writeVarInt(n);
		for (Marker m : markers.subList(0, n)) {
			buf.writeVarInt(m.kind);
			buf.writeVarInt(m.x);
			buf.writeVarInt(m.z);
			buf.writeFloat(m.vx);
			buf.writeFloat(m.vz);
			ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, m.label);
		}
		n = Math.min(lines.size(), MAX_LINES);
		buf.writeVarInt(n);
		for (Line l : lines.subList(0, n)) {
			buf.writeInt(l.color);
			ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, l.text);
		}
	}

	private static RadarPayload read(RegistryFriendlyByteBuf buf) {
		boolean open = buf.readBoolean();
		BlockPos pos = buf.readBlockPos();
		int cx = buf.readVarInt(), cz = buf.readVarInt(), scale = buf.readVarInt(), size = buf.readVarInt();
		byte[] precip = buf.readByteArray(65536), flags = buf.readByteArray(65536), terrain = buf.readByteArray(16384);
		int n = Math.min(buf.readVarInt(), MAX_FRONTS);
		List<FrontLine> fronts = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			fronts.add(new FrontLine(buf.readVarInt(), buf.readVarIntArray(64), buf.readVarIntArray(64)));
		}
		n = Math.min(buf.readVarInt(), MAX_MARKERS);
		List<Marker> markers = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			markers.add(new Marker(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
		}
		n = Math.min(buf.readVarInt(), MAX_LINES);
		List<Line> lines = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			lines.add(new Line(buf.readInt(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
		}
		return new RadarPayload(open, pos, cx, cz, scale, size, precip, flags, terrain, fronts, markers, lines);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
