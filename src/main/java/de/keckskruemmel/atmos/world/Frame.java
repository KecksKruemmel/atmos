package de.keckskruemmel.atmos.world;

import net.minecraft.resources.ResourceLocation;
import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

record Frame(WorldGenLevel level, BlockPos origin, Rotation rotation) {
	static final Block CONCRETE = Atmos.BUNKER_CONCRETE;
	static final Block FLOOR = Atmos.BUNKER_FLOOR;
	static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> SUPPLIES = table("shelter_supplies");

	static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> table(String name) {
		return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Atmos.id("chests/" + name));
	}

	BlockPos at(int x, int y, int z) {
		return switch (rotation) {
			case CLOCKWISE_90 -> origin.offset(-z, y, x);
			case CLOCKWISE_180 -> origin.offset(-x, y, -z);
			case COUNTERCLOCKWISE_90 -> origin.offset(z, y, -x);
			default -> origin.offset(x, y, z);
		};
	}

	BoundingBox box(int x1, int y1, int z1, int x2, int y2, int z2) {
		return BoundingBox.fromCorners(at(x1, y1, z1), at(x2, y2, z2));
	}

	boolean apart(int x1, int y1, int z1, int x2, int y2, int z2) {
		return Villages.pieces(level, box(x1, y1, z1, x2, y2, z2), true).isEmpty();
	}

	boolean free(int x1, int y1, int z1, int x2, int y2, int z2) {
		return Villages.free(level, box(x1, y1, z1, x2, y2, z2));
	}

	void set(int x, int y, int z, BlockState state) {
		level.setBlock(at(x, y, z), state.rotate(rotation), Block.UPDATE_CLIENTS);
	}

	void set(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
	}

	void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
		for (int x = x1; x <= x2; x++) {
			for (int y = y1; y <= y2; y++) {
				for (int z = z1; z <= z2; z++) {
					set(x, y, z, state);
				}
			}
		}
	}

	void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
		fill(x1, y1, z1, x2, y2, z2, block.defaultBlockState());
	}

	void shell(int x1, int y1, int z1, int x2, int y2, int z2, Block wall, Block floor) {
		fill(x1, y1, z1, x2, y2, z2, wall);
		fill(x1, y1, z1, x2, y1, z2, floor);
		fill(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1, Blocks.AIR);
	}

	void cover(int x1, int z1, int x2, int z2, int fromY) {
		for (int x = x1; x <= x2; x++) {
			for (int z = z1; z <= z2; z++) {
				for (int y = fromY; y <= 0; y++) {
					if (level.getBlockState(at(x, y, z)).isAir()) {
						set(x, y, z, y == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT);
					}
				}
			}
		}
	}

	void stairway(int z0, int n, Block tread, Block wall) {
		BlockState step = tread.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
		for (int k = 1; k <= n; k++) {
			int y = -k, z = z0 + k - 1;
			fill(-1, y - 1, z, 1, y - 1, z, wall);
			set(0, y, z, step);
			fill(0, y + 1, z, 0, y + 3, z, Blocks.AIR);
			fill(-1, y, z, -1, Math.min(0, y + 3), z, wall);
			fill(1, y, z, 1, Math.min(0, y + 3), z, wall);
			if (y + 4 <= 0) {
				set(0, y + 4, z, wall);
			}
		}
	}

	void loot(int x, int y, int z, BlockState container, RandomSource random, net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> table) {
		set(x, y, z, container);
		net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, random, at(x, y, z), table);
	}

	int surface(int x, int z) {
		BlockPos.MutableBlockPos p = at(x, 4, z).mutable();
		for (int i = 0; i < 9; i++, p.move(Direction.DOWN)) {
			if (level.getBlockState(p).isSolid()) {
				return p.getY();
			}
		}
		return Integer.MIN_VALUE;
	}

	boolean suitable(int[][] probes, int tolerance, int floorY) {
		if (!level.getFluidState(at(0, 0, 0)).isEmpty() || !level.getFluidState(at(0, 1, 0)).isEmpty()) {
			return false;
		}
		for (int[] p : probes) {
			if (Math.abs(surface(p[0], p[1]) - origin.getY()) > tolerance || !level.getFluidState(at(p[0], 1, p[1])).isEmpty()) {
				return false;
			}
		}
		return level.getBlockState(at(probes[0][0], floorY - 1, probes[0][1])).isSolid();
	}

	static BlockState stairs(Block block, Direction facing) {
		return block.defaultBlockState().setValue(StairBlock.FACING, facing);
	}

	static BlockState trapdoor(Block block, Direction facing, Half half) {
		return block.defaultBlockState().setValue(TrapDoorBlock.FACING, facing).setValue(TrapDoorBlock.HALF, half);
	}

	static BlockState lever(AttachFace face, Direction facing) {
		return Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, face).setValue(LeverBlock.FACING, facing);
	}

	static BlockState ladder(Direction facing) {
		return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing);
	}

	static BlockState chest(Direction facing) {
		return Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing);
	}

	void door(int x, int y, int z, Block block, Direction facing) {
		BlockState door = block.defaultBlockState().setValue(DoorBlock.FACING, facing);
		set(x, y, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		set(x, y + 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	void pressureDoor(int x, int y, int z) {
		door(x, y, z, Atmos.BLAST_DOOR, Direction.SOUTH);
		set(x, y + 2, z, CONCRETE);
	}

	void bed(int x, int y, int z, Block block) {
		BlockState foot = block.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
		set(x, y, z, foot.setValue(BedBlock.PART, BedPart.FOOT));
		set(x, y, z + 1, foot.setValue(BedBlock.PART, BedPart.HEAD));
	}

	void wainscot(int x1, int z1, int x2, int z2, int floorY, int height) {
		for (int x = x1; x <= x2; x++) {
			for (int z = z1; z <= z2; z++) {
				for (int y = floorY + 1; y <= floorY + height; y++) {
					if (!level.getBlockState(at(x, y, z)).is(CONCRETE)) {
						continue;
					}
					for (Direction d : Direction.Plane.HORIZONTAL) {
						if (level.getBlockState(at(x, y, z).relative(d)).isAir()) {
							set(x, y, z, Atmos.BUNKER_PAINT);
							break;
						}
					}
				}
			}
		}
	}

	void hazard(int x1, int y, int z1, int x2, int z2) {
		fill(x1, y, z1, x2, y, z2, Atmos.BUNKER_HAZARD);
	}

	void duct(int x1, int y, int z1, int x2, int z2) {
		fill(x1, y, z1, x2, y, z2, Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
	}

	void put(int x, int y, int z, Block block, Direction facing) {
		set(x, y, z, block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing));
	}

	void lamp(int x, int y, int z) {
		set(x, y, z, Atmos.BUNKER_LAMP.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.CEILING));
	}

	void lampPost(int x, int z) {
		set(x, 1, z, Blocks.COBBLESTONE_WALL);
		set(x, 2, z, Blocks.LANTERN);
	}

	void sirenPole(int x, int z, Block siren) {
		fill(x, 1, z, x, 4, z, Blocks.SPRUCE_FENCE);
		set(x, 5, z, siren);
		level.scheduleTick(at(x, 5, z), siren, 20);
	}
}
