package de.keckskruemmel.atmos.world;

import net.minecraft.resources.ResourceLocation;
import com.mojang.serialization.Codec;
import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootTable;

public class VillageShelterFeature extends Feature<NoneFeatureConfiguration> {
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = Frame.table("village_shelter");
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> SUPPLIES = Frame.table("village_shelter_supplies");
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> MEDICAL = Frame.table("village_shelter_medical");
	private static final int FLOOR = -9, LOW = -8, HIGH = -5, CEIL = -4;
	private static final int STAIR = 9;
	private static final int[][] PROBES = {{-9, -STAIR}, {9, -STAIR}, {-9, 25}, {9, 25}, {0, 8}};

	public VillageShelterFeature(Codec<NoneFeatureConfiguration> codec) {
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
		WorldGenLevel level = context.level();
		ChunkPos chunk = new ChunkPos(context.origin());
		StructureStart start = villageStart(level, chunk);
		if (start == null) {
			return false;
		}
		RandomSource random = context.random();
		Frame f = place(context, chunk, start.getPieces().get(0).getBoundingBox(), Rotation.getRandom(random));
		if (f == null) {
			return false;
		}
		hall(f);
		airlock(f);
		rooms(f);
		washroom(f);
		plant(f);
		store(f, random);
		exit(f);
		entrance(f);
		dress(f);
		return true;
	}

	private static void dress(Frame f) {
		f.wainscot(-9, 0, 9, 23, FLOOR, 2);
		f.hazard(-1, FLOOR, 1, 1, 1);
		f.hazard(-1, FLOOR, 3, 1, 3);
		f.hazard(-1, FLOOR, 5, 1, 5);
		for (int x : new int[]{-6, 0, 6}) {
			f.hazard(x - 1, FLOOR, 15, x + 1, 15);
			f.hazard(x - 1, FLOOR, 17, x + 1, 17);
		}
		f.duct(-3, HIGH, 5, -3, 15);
		f.duct(3, HIGH, 5, 3, 15);
		f.put(-3, LOW + 1, 15, Atmos.FIRST_AID_CABINET, Direction.NORTH);
		f.set(3, LOW, 5, Blocks.SPRUCE_SLAB);
		f.set(5, LOW, 5, Blocks.SPRUCE_SLAB);
		f.put(0, HIGH - 1, 5, Atmos.EXIT_SIGN, Direction.SOUTH);
		f.put(0, HIGH - 1, 1, Atmos.EXIT_SIGN, Direction.NORTH);
		for (int z : new int[]{10, 14}) {
			f.fill(-8, HIGH, z, 8, HIGH, z, Frame.CONCRETE);
		}
		for (int x : new int[]{-5, 5}) {
			f.put(x, HIGH - 1, 15, Atmos.BUNKER_LAMP, Direction.NORTH);
		}
		for (int x : new int[]{-4, 4}) {
			f.put(x, LOW, 15, Atmos.STEEL_SHELF, Direction.NORTH);
			f.put(x, LOW + 1, 15, Atmos.STEEL_SHELF, Direction.NORTH);
		}
		for (int x : new int[]{-2, 2}) {
			f.put(x, LOW, 15, Atmos.WATER_CANISTER, Direction.NORTH);
		}
		for (int y = LOW; y <= LOW + 1; y++) {
			for (int z = 17; z <= 20; z++) {
				f.put(4, y, z, Atmos.STEEL_SHELF, Direction.EAST);
			}
			f.put(7, y, 22, Atmos.STEEL_SHELF, Direction.NORTH);
		}
	}

	private static Frame place(FeaturePlaceContext<NoneFeatureConfiguration> context, ChunkPos chunk, BoundingBox town, Rotation first) {
		Frame fallback = null;
		for (int extra = 0; extra <= 12; extra += 4) {
			for (int i = 0; i < 4; i++) {
				Frame f = frame(context, chunk, town, Rotation.values()[(first.ordinal() + i) % 4], extra);
				if (f == null) {
					continue;
				}
				if (f.free(-2, 0, -STAIR, 2, 2, -STAIR + 3)) {
					return f;
				}
				fallback = fallback == null ? f : fallback;
			}
		}
		return fallback;
	}

	private static StructureStart villageStart(WorldGenLevel level, ChunkPos chunk) {
		var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
		for (var e : level.getChunk(chunk.x, chunk.z).getAllStarts().entrySet()) {
			if (e.getValue().isValid() && structures.wrapAsHolder(e.getKey()).is(StructureTags.VILLAGE)) {
				return e.getValue();
			}
		}
		return null;
	}

	private static Frame frame(FeaturePlaceContext<NoneFeatureConfiguration> context, ChunkPos chunk, BoundingBox town, Rotation rotation, int extra) {
		WorldGenLevel level = context.level();
		Frame probe = new Frame(level, BlockPos.ZERO, rotation);
		BlockPos dir = probe.at(0, 0, 1);
		int half = dir.getX() != 0 ? town.getXSpan() / 2 : town.getZSpan() / 2;
		int reach = 8 - half + extra;
		int ox = town.getCenter().getX() + dir.getX() * reach, oz = town.getCenter().getZ() + dir.getZ() * reach;
		probe = new Frame(level, new BlockPos(ox, 0, oz), rotation);
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
		for (int[] p : PROBES) {
			BlockPos at = probe.at(p[0], 0, p[1]);
			minX = Math.min(minX, at.getX());
			maxX = Math.max(maxX, at.getX());
			minZ = Math.min(minZ, at.getZ());
			maxZ = Math.max(maxZ, at.getZ());
		}
		ox += Math.max(0, chunk.getMinBlockX() - 16 - minX) - Math.max(0, maxX - chunk.getMaxBlockX() - 16);
		oz += Math.max(0, chunk.getMinBlockZ() - 16 - minZ) - Math.max(0, maxZ - chunk.getMaxBlockZ() - 16);
		probe = new Frame(level, new BlockPos(ox, 0, oz), rotation);
		var random = level.getLevel().getChunkSource().randomState();
		int ground = Integer.MAX_VALUE;
		for (int[] p : PROBES) {
			BlockPos at = probe.at(p[0], 0, p[1]);
			ground = Math.min(ground, context.chunkGenerator().getBaseHeight(at.getX(), at.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, level, random) - 1);
		}
		return ground < level.getSeaLevel() - 1 ? null : new Frame(level, new BlockPos(ox, ground, oz), rotation);
	}

	private static void hall(Frame f) {
		f.shell(-9, FLOOR, 4, 9, CEIL, 23, Frame.CONCRETE, Frame.FLOOR);
		for (int z = 6; z <= 14; z += 2) {
			for (int y = LOW; y <= LOW + 2; y++) {
				f.bed(-8, y, z, Blocks.GRAY_BED);
				f.bed(8, y, z, Blocks.BLUE_BED);
			}
		}
		for (int z = 8; z <= 13; z++) {
			f.fill(-1, LOW, z, 1, LOW, z, Blocks.SPRUCE_SLAB);
			f.set(-2, LOW, z, Frame.stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
			f.set(2, LOW, z, Frame.stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
		}
		for (int x : new int[]{-5, 0, 5}) {
			for (int z : new int[]{7, 12, 15}) {
				f.lamp(x, HIGH, z);
			}
		}
		f.set(4, LOW, 5, Atmos.RADAR);
		f.set(3, HIGH - 1, 15, Atmos.SHELTER_SIGN);
	}

	private static void airlock(Frame f) {
		f.stairway(-STAIR, STAIR, Blocks.POLISHED_ANDESITE_STAIRS, Frame.CONCRETE);
		f.shell(-2, FLOOR, 0, 2, CEIL, 4, Frame.CONCRETE, Frame.FLOOR);
		f.pressureDoor(0, LOW, 0);
		f.pressureDoor(0, LOW, 4);
		f.lamp(0, HIGH, 2);
	}

	private static void rooms(Frame f) {
		f.fill(-8, LOW, 16, 8, HIGH, 16, Frame.CONCRETE);
		f.fill(-3, LOW, 17, -3, HIGH, 22, Frame.CONCRETE);
		f.fill(3, LOW, 17, 3, HIGH, 22, Frame.CONCRETE);
		for (int x : new int[]{-6, 0, 6}) {
			f.pressureDoor(x, LOW, 16);
			f.lamp(x, HIGH, 19);
		}
	}

	private static void washroom(Frame f) {
		for (int z = 17; z <= 21; z += 2) {
			f.set(-8, LOW, z, Blocks.COMPOSTER);
			f.fill(-8, LOW, z + 1, -8, LOW + 1, z + 1, Frame.CONCRETE);
		}
		for (int x = -7; x <= -5; x++) {
			f.put(x, LOW, 22, Atmos.WATER_CANISTER, Direction.NORTH);
		}
	}

	private static void plant(Frame f) {
		f.fill(-2, LOW, 18, -2, LOW + 1, 18, Blocks.SAND);
		pipe(f, -2, 18, LOW + 2);
		f.put(2, LOW, 18, Atmos.VENTILATION_UNIT, Direction.WEST);
		pipe(f, 2, 18, LOW + 1);
		f.set(2, LOW, 20, Blocks.BLAST_FURNACE);
		pipe(f, 2, 20, LOW + 1);
		f.fill(-2, LOW, 21, 2, HIGH, 22, Blocks.GLASS);
		f.fill(-1, LOW + 1, 22, 1, LOW + 2, 22, Blocks.WATER);
	}

	private static void pipe(Frame f, int x, int z, int fromY) {
		if (f.free(x, 0, z, x, 2, z)) {
			f.fill(x, fromY, z, x, 1, z, Blocks.IRON_BARS);
			f.set(x, 2, z, Blocks.SMOOTH_STONE_SLAB);
		} else {
			f.fill(x, fromY, z, x, -1, z, Blocks.IRON_BARS);
		}
	}

	private static void store(Frame f, RandomSource random) {
		for (int z = 17; z <= 21; z += 2) {
			f.loot(8, LOW, z, Frame.chest(Direction.WEST), random, LOOT);
			f.loot(8, LOW, z + 1, Blocks.BARREL.defaultBlockState(), random, SUPPLIES);
			f.loot(8, LOW + 1, z + 1, Blocks.BARREL.defaultBlockState(), random, SUPPLIES);
		}
		f.loot(4, LOW, 22, Frame.chest(Direction.EAST), random, MEDICAL);
		f.loot(4, LOW, 21, Blocks.BARREL.defaultBlockState(), random, Frame.SUPPLIES);
		f.loot(5, LOW, 22, Blocks.BARREL.defaultBlockState(), random, SUPPLIES);
	}

	private static void exit(Frame f) {
		f.door(6, LOW, 23, Atmos.BLAST_DOOR, Direction.SOUTH);
		f.put(6, HIGH - 1, 22, Atmos.EXIT_SIGN, Direction.NORTH);
		f.fill(5, FLOOR, 24, 7, -1, 25, Frame.CONCRETE);
		f.fill(6, LOW, 24, 6, -1, 24, Frame.ladder(Direction.NORTH));
		if (f.free(6, 0, 24, 6, 1, 25)) {
			f.set(6, 0, 24, Frame.trapdoor(Blocks.IRON_TRAPDOOR, Direction.NORTH, Half.TOP));
			f.set(6, 0, 25, Frame.lever(AttachFace.FLOOR, Direction.NORTH));
		}
	}

	private static void entrance(Frame f) {
		for (int x : new int[]{-2, 2}) {
			if (f.free(x, 1, -STAIR, x, 2, -STAIR)) {
				f.set(x, 1, -STAIR, Blocks.COBBLESTONE_WALL);
				f.set(x, 2, -STAIR, Blocks.LANTERN);
			}
		}
		if (f.free(-2, 1, -STAIR + 1, 2, 1, -STAIR + 3)) {
			for (int x : new int[]{-2, 2}) {
				f.fill(x, 1, -STAIR + 1, x, 1, -STAIR + 3, Blocks.COBBLESTONE_WALL);
			}
		}
		if (f.free(-3, 1, -STAIR + 2, -3, 5, -STAIR + 2)) {
			f.sirenPole(-3, -STAIR + 2, Atmos.SIREN);
		}
	}
}
