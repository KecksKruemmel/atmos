package de.keckskruemmel.atmos.world;

import net.minecraft.resources.ResourceLocation;
import com.mojang.serialization.Codec;
import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;

public class HouseShelterFeature extends Feature<NoneFeatureConfiguration> {
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = Frame.table("house_shelter");
	private static final int[][] PROBES = {{0, 5}, {0, -7}, {-4, -1}, {4, -1}, {-4, 9}, {4, 9}, {0, 11}};

	public HouseShelterFeature(Codec<NoneFeatureConfiguration> codec) {
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
		RandomSource random = context.random();
		Frame f = new Frame(context.level(), context.origin().below(), Rotation.getRandom(random));
		if (!f.suitable(PROBES, 3, -5) || !f.apart(-4, -5, -7, 4, 3, 11)) {
			return false;
		}
		f.stairway(-6, 5, Blocks.POLISHED_ANDESITE_STAIRS, Frame.CONCRETE);
		f.fill(-1, 1, -6, -1, 1, -3, Blocks.IRON_BARS);
		f.fill(1, 1, -6, 1, 1, -3, Blocks.IRON_BARS);
		f.fill(0, 1, -3, 0, 1, -3, Blocks.IRON_BARS);
		f.shell(-4, -5, -1, 4, -1, 9, Frame.CONCRETE, Frame.FLOOR);
		f.cover(-4, -1, 4, 9, 0);
		rooms(f);
		dayRoom(f, random);
		emergencyExit(f);
		dress(f);
		return true;
	}

	private static void dress(Frame f) {
		f.wainscot(-4, -1, 4, 9, -5, 1);
		f.hazard(-1, -5, 0, 1, 1);
		f.hazard(-1, -5, 3, 1, 3);
		f.duct(1, -2, 3, 1, 8);
		f.put(0, -2, 3, Atmos.EXIT_SIGN, Direction.SOUTH);
		f.put(-2, -3, 8, Atmos.FIRST_AID_CABINET, Direction.NORTH);
		f.lampPost(-2, -7);
		f.lampPost(2, -7);
	}

	private static void rooms(Frame f) {
		f.fill(-3, -4, 2, 3, -2, 2, Frame.CONCRETE);
		f.fill(-2, -4, 0, -2, -2, 1, Frame.CONCRETE);
		f.fill(2, -4, 0, 2, -2, 1, Frame.CONCRETE);
		f.pressureDoor(0, -4, -1);
		f.pressureDoor(0, -4, 2);
		f.lamp(1, -2, 1);
		f.fill(-3, -4, 2, -3, -3, 2, Blocks.AIR);
		f.fill(3, -4, 2, 3, -3, 2, Blocks.AIR);
		f.fill(-3, -4, 0, -3, -3, 0, Blocks.SAND);
		f.fill(-3, -2, 0, -3, 1, 0, Blocks.IRON_BARS);
		f.set(-3, 2, 0, Blocks.SMOOTH_STONE_SLAB);
		f.set(3, -4, 0, Blocks.COMPOSTER);
	}

	private static void dayRoom(Frame f, RandomSource random) {
		for (int z = 3; z <= 7; z += 2) {
			for (int y = -4; y <= -2; y++) {
				f.bed(-3, y, z, Blocks.GRAY_BED);
			}
		}
		for (int z = 5; z <= 6; z++) {
			f.set(3, -4, z, Frame.stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
		}
		for (int y = -4; y <= -3; y++) {
			f.put(3, y, 3, Atmos.STEEL_SHELF, Direction.WEST);
			f.put(3, y, 4, Atmos.STEEL_SHELF, Direction.WEST);
		}
		f.put(3, -4, 7, Atmos.WATER_CANISTER, Direction.WEST);
		f.put(3, -4, 8, Atmos.VENTILATION_UNIT, Direction.WEST);
		f.fill(3, -3, 8, 3, 1, 8, Blocks.IRON_BARS);
		f.set(3, 2, 8, Blocks.SMOOTH_STONE_SLAB);
		f.put(2, -4, 8, Atmos.WATER_CANISTER, Direction.NORTH);
		if (random.nextFloat() < 0.3f) {
			f.set(1, -4, 8, Atmos.RADAR);
		} else {
			f.put(1, -4, 8, Atmos.WATER_CANISTER, Direction.NORTH);
		}
		f.loot(-2, -4, 8, Frame.chest(Direction.NORTH), random, LOOT);
		f.loot(-1, -4, 8, Blocks.BARREL.defaultBlockState(), random, Frame.SUPPLIES);
		f.lamp(0, -2, 4);
		f.lamp(0, -2, 7);
		f.put(2, -3, 8, Atmos.SHELTER_SIGN, Direction.NORTH);
	}

	private static void emergencyExit(Frame f) {
		f.door(0, -4, 9, Atmos.BLAST_DOOR, Direction.SOUTH);
		f.put(0, -2, 8, Atmos.EXIT_SIGN, Direction.NORTH);
		f.fill(-1, -5, 10, 1, -1, 11, Frame.CONCRETE);
		f.fill(0, -4, 10, 0, -1, 10, Frame.ladder(Direction.NORTH));
		f.set(0, 0, 10, Frame.trapdoor(Blocks.IRON_TRAPDOOR, Direction.NORTH, Half.TOP));
		f.set(0, 0, 11, Frame.lever(AttachFace.FLOOR, Direction.NORTH));
	}
}
