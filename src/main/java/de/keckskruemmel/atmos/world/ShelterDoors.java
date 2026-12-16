package de.keckskruemmel.atmos.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class ShelterDoors extends SavedData {
	public static final String NAME = "atmos_shelter_doors";

	public static final class Opened {
		public final List<BlockPos> doors = new ArrayList<>();
		public long last;
	}

	public final Map<GlobalPos, Opened> opened = new HashMap<>();

	public static ShelterDoors get(ServerLevel level) {
		return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(ShelterDoors::new, (tag, registries) -> ShelterDoors.load(tag)), NAME);
	}

	@Override
	public CompoundTag save(CompoundTag out, net.minecraft.core.HolderLookup.Provider registries) {
		out.merge(saveTag());
		return out;
	}

	private CompoundTag saveTag() {
		ListTag list = new ListTag();
		for (Map.Entry<GlobalPos, Opened> e : opened.entrySet()) {
			CompoundTag c = new CompoundTag();
			c.putString("dimension", e.getKey().dimension().location().toString());
			c.putLong("sign", e.getKey().pos().asLong());
			c.putLong("last", e.getValue().last);
			c.putLongArray("doors", e.getValue().doors.stream().mapToLong(BlockPos::asLong).toArray());
			list.add(c);
		}
		CompoundTag t = new CompoundTag();
		t.put("opened", list);
		return t;
	}

	private static ShelterDoors load(CompoundTag t) {
		ShelterDoors s = new ShelterDoors();
		for (Tag tag : de.keckskruemmel.atmos.sim.NbtCompat.list(t, "opened")) {
			if (tag instanceof CompoundTag c) {
				ResourceLocation dimension = ResourceLocation.tryParse(de.keckskruemmel.atmos.sim.NbtCompat.getStringOr(c, "dimension", ""));
				if (dimension == null) {
					continue;
				}
				Opened o = new Opened();
				o.last = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(c, "last", 0);
				for (long door : de.keckskruemmel.atmos.sim.NbtCompat.longs(c, "doors").orElse(new long[0])) {
					o.doors.add(BlockPos.of(door));
				}
				s.opened.put(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(c, "sign", 0))), o);
			}
		}
		return s;
	}
}
