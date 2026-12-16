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
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;

public class GarageShelterFeature extends Feature<NoneFeatureConfiguration> {
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = Frame.table("garage_shelter");
	private static final int[][] PROBES = {{0, 3}, {-3, -1}, {3, -1}, {-3, 8}, {3, 8}};

	public GarageShelterFeature(Codec<NoneFeatureConfiguration> codec) {
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
		RandomSource random = context.random();
		Frame f = new Frame(context.level(), context.origin().below(), Rotation.getRandom(random));
		if (!f.suitable(PROBES, 2, -3) || !f.apart(-3, -3, -1, 3, 4, 8)) {
			return false;
		}
		garage(f, random);
		bunker(f, random);
		dress(f);
		return true;
	}

	private static void dress(Frame f) {
		f.wainscot(-2, 1, 2, 6, -3, 1);
		f.hazard(-1, -3, 2, 1, 2);
		f.put(1, 1, 7, Atmos.STEEL_SHELF, Direction.NORTH);
		f.put(2, 1, 7, Atmos.STEEL_SHELF, Direction.NORTH);
	}

	private static void garage(Frame f, RandomSource random) {
		f.cover(-3, -1, 3, 8, -2);
		f.fill(-3, 0, -1, 3, 0, 8, Blocks.SMOOTH_STONE);
		f.fill(-3, 1, -1, 3, 3, 8, Blocks.BIRCH_PLANKS);
		f.fill(-2, 1, -1, 2, 3, 7, Blocks.AIR);
		f.fill(-3, 4, -1, 3, 4, 8, Blocks.SPRUCE_SLAB);
		f.fill(-3, 2, 3, -3, 2, 5, Blocks.GLASS_PANE);
		f.fill(3, 2, 3, 3, 2, 5, Blocks.GLASS_PANE);
		f.lamp(0, 3, 4);
		f.set(-2, 1, 7, Blocks.CRAFTING_TABLE);
		f.loot(-1, 1, 7, Blocks.BARREL.defaultBlockState(), random, BuiltInLootTables.VILLAGE_TOOLSMITH);
	}

	private static void bunker(Frame f, RandomSource random) {
		f.shell(-2, -3, 1, 2, 0, 6, Frame.CONCRETE, Frame.FLOOR);
		f.set(0, 0, 2, Frame.trapdoor(Blocks.IRON_TRAPDOOR, Direction.SOUTH, Half.TOP));
		f.fill(0, -2, 2, 0, -1, 2, Frame.ladder(Direction.SOUTH));
		f.set(1, 1, 2, Frame.lever(AttachFace.FLOOR, Direction.NORTH));
		f.set(1, -1, 2, Frame.lever(AttachFace.CEILING, Direction.NORTH));
		f.set(-1, -2, 3, Blocks.SMOOTH_STONE_SLAB);
		f.put(-1, -2, 4, Atmos.STEEL_SHELF, Direction.EAST);
		f.put(-1, -2, 5, Atmos.VENTILATION_UNIT, Direction.EAST);
		f.put(1, -2, 3, Atmos.STEEL_SHELF, Direction.WEST);
		f.put(1, -2, 4, Atmos.WATER_CANISTER, Direction.WEST);
		f.put(1, -1, 4, Atmos.FIRST_AID_CABINET, Direction.WEST);
		f.put(-1, -1, 2, Atmos.EXIT_SIGN, Direction.EAST);
		f.loot(0, -2, 5, Frame.chest(Direction.NORTH), random, LOOT);
		f.loot(1, -2, 5, Blocks.BARREL.defaultBlockState(), random, Frame.SUPPLIES);
		f.lamp(0, -1, 4);
	}
}
