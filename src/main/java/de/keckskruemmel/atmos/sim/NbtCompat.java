package de.keckskruemmel.atmos.sim;

import java.util.Optional;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Typed NBT reads with defaults, mirroring the getXOr helpers of newer versions. */
public final class NbtCompat {
	private NbtCompat() {
	}

	public static long getLongOr(CompoundTag t, String k, long def) {
		return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getLong(k) : def;
	}

	public static int getIntOr(CompoundTag t, String k, int def) {
		return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getInt(k) : def;
	}

	public static double getDoubleOr(CompoundTag t, String k, double def) {
		return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getDouble(k) : def;
	}

	public static float getFloatOr(CompoundTag t, String k, float def) {
		return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getFloat(k) : def;
	}

	public static boolean getBooleanOr(CompoundTag t, String k, boolean def) {
		return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getBoolean(k) : def;
	}

	public static String getStringOr(CompoundTag t, String k, String def) {
		return t.contains(k, Tag.TAG_STRING) ? t.getString(k) : def;
	}

	public static ListTag list(CompoundTag t, String k) {
		Tag tag = t.get(k);
		return tag instanceof ListTag l ? l : new ListTag();
	}

	public static Optional<long[]> longs(CompoundTag t, String k) {
		return t.contains(k, Tag.TAG_LONG_ARRAY) ? Optional.of(t.getLongArray(k)) : Optional.empty();
	}
}
