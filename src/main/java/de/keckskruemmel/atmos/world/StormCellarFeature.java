package de.keckskruemmel.atmos.world;

import net.minecraft.resources.ResourceLocation;
import com.mojang.serialization.Codec;
import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;

public class StormCellarFeature extends Feature<NoneFeatureConfiguration> {
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = Frame.table("storm_cellar");
	private static final int[][] PROBES = {{0, 3}, {0, -5}, {-3, -1}, {3, -1}, {-3, 7}, {3, 7}};
	private static final Block DOOR = Blocks.SPRUCE_TRAPDOOR;

	public StormCellarFeature(Codec<NoneFeatureConfiguration> codec) {
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
		RandomSource random = context.random();
		Frame f = new Frame(context.level(), context.origin().below(), Rotation.getRandom(random));
		if (!f.suitable(PROBES, 3, -4) || !f.apart(-3, -4, -5, 3, 4, 7)) {
			return false;
		}
		f.shell(-2, -4, 0, 2, 0, 6, Frame.CONCRETE, Frame.FLOOR);
		entrance(f);
		f.fill(-2, 1, 1, 2, 1, 6, Blocks.GRASS_BLOCK);
		f.fill(-1, 1, 1, 1, 1, 5, Blocks.DIRT);
		f.fill(-1, 2, 1, 1, 2, 5, Blocks.GRASS_BLOCK);
		furnish(f, random);
		dress(f);
		if (random.nextFloat() < 0.35f) {
			f.sirenPole(-3, -5, Atmos.SIREN_US);
		}
		return true;
	}

	private static void entrance(Frame f) {
		f.stairway(-4, 3, Blocks.POLISHED_ANDESITE_STAIRS, Frame.CONCRETE);
		f.fill(-1, -5, -1, 1, 2, -1, Frame.CONCRETE);
		f.fill(0, -3, -1, 0, 1, -1, Blocks.AIR);
		f.fill(0, -3, 0, 0, -2, 0, Blocks.AIR);
		f.fill(0, 1, -2, 0, 1, -2, Blocks.AIR);
		for (int x : new int[]{-1, 1}) {
			f.fill(x, 1, -4, x, 1, -3, Frame.CONCRETE);
			f.fill(x, 1, -2, x, 2, -2, Frame.CONCRETE);
		}
		f.fill(-1, 1, 0, 1, 2, 0, Frame.CONCRETE);
		f.set(0, 1, -4, Frame.trapdoor(DOOR, Direction.EAST, Half.BOTTOM));
		f.set(0, 1, -3, Frame.trapdoor(DOOR, Direction.EAST, Half.TOP));
		f.set(0, 2, -2, Frame.trapdoor(DOOR, Direction.EAST, Half.BOTTOM));
		f.set(0, 2, -1, Frame.trapdoor(DOOR, Direction.EAST, Half.TOP));
	}

	private static void dress(Frame f) {
		f.wainscot(-2, 0, 2, 6, -4, 1);
		f.hazard(-1, -4, 1, 1, 1);
		f.put(0, -1, 1, Atmos.EXIT_SIGN, Direction.SOUTH);
		f.put(1, -2, 2, Atmos.FIRST_AID_CABINET, Direction.WEST);
		f.lampPost(-2, -4);
		f.lampPost(2, -4);
	}

	private static void furnish(Frame f, RandomSource random) {
		f.fill(-1, -3, 1, -1, -3, 2, Blocks.SMOOTH_STONE_SLAB);
		f.fill(-1, -3, 3, -1, -3, 4, Atmos.STEEL_SHELF.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
		f.fill(1, -3, 1, 1, -3, 3, Blocks.SMOOTH_STONE_SLAB);
		f.put(1, -3, 4, Atmos.VENTILATION_UNIT, Direction.WEST);
		f.fill(1, -2, 4, 1, -1, 4, Blocks.IRON_BARS);
		f.loot(-1, -3, 5, Frame.chest(Direction.NORTH), random, LOOT);
		f.loot(1, -3, 5, Blocks.BARREL.defaultBlockState(), random, Frame.SUPPLIES);
		if (random.nextFloat() < 0.3f) {
			f.set(0, -3, 5, Atmos.RADAR);
		} else {
			f.put(0, -3, 5, Atmos.WATER_CANISTER, Direction.NORTH);
		}
		f.lamp(0, -1, 3);
		f.put(0, -2, 5, Atmos.SHELTER_SIGN, Direction.NORTH);
		f.fill(1, 0, 4, 1, 3, 4, Blocks.IRON_BARS);
		f.set(1, 4, 4, Blocks.SMOOTH_STONE_SLAB);
		f.fill(-1, 0, 2, -1, 3, 2, Blocks.IRON_BARS);
		f.set(-1, 4, 2, Blocks.SMOOTH_STONE_SLAB);
	}
}
