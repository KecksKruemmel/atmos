package de.keckskruemmel.atmos.block;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Backport of Shapes.rotateHorizontal from newer versions: input shape faces north. */
public final class ShapeUtil {
	private ShapeUtil() {
	}

	public static Map<Direction, VoxelShape> rotateHorizontal(VoxelShape north) {
		Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
		map.put(Direction.NORTH, north);
		map.put(Direction.EAST, rotate(north, 1));
		map.put(Direction.SOUTH, rotate(north, 2));
		map.put(Direction.WEST, rotate(north, 3));
		return map;
	}

	private static VoxelShape rotate(VoxelShape shape, int quarters) {
		VoxelShape out = Shapes.empty();
		for (AABB box : shape.toAabbs()) {
			double x0 = box.minX, z0 = box.minZ, x1 = box.maxX, z1 = box.maxZ;
			for (int i = 0; i < quarters; i++) {
				double nx0 = 1 - z1, nx1 = 1 - z0, nz0 = x0, nz1 = x1;
				x0 = nx0;
				x1 = nx1;
				z0 = nz0;
				z1 = nz1;
			}
			out = Shapes.or(out, Shapes.box(x0, box.minY, z0, x1, box.maxY, z1));
		}
		return out.optimize();
	}
}
