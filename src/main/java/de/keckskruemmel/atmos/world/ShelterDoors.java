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
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class ShelterDoors extends SavedData {
	public static final SavedDataType<ShelterDoors> TYPE = new SavedDataType<>("atmos_shelter_doors", ShelterDoors::new,
			CompoundTag.CODEC.xmap(ShelterDoors::load, ShelterDoors::save), null);

	public static final class Opened {
		public final List<BlockPos> doors = new ArrayList<>();
		public long last;
	}

	public final Map<GlobalPos, Opened> opened = new HashMap<>();

	public static ShelterDoors get(ServerLevel level) {
		return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	private CompoundTag save() {
		ListTag list = new ListTag();
		for (Map.Entry<GlobalPos, Opened> e : opened.entrySet()) {
			CompoundTag c = new CompoundTag();
			c.putString("dimension", e.getKey().dimension().identifier().toString());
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
		for (Tag tag : t.getListOrEmpty("opened")) {
			if (tag instanceof CompoundTag c) {
				Identifier dimension = Identifier.tryParse(c.getStringOr("dimension", ""));
				if (dimension == null) {
					continue;
				}
				Opened o = new Opened();
				o.last = c.getLongOr("last", 0);
				for (long door : c.getLongArray("doors").orElse(new long[0])) {
					o.doors.add(BlockPos.of(door));
				}
				s.opened.put(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(c.getLongOr("sign", 0))), o);
			}
		}
		return s;
	}
}
