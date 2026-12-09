package de.keckskruemmel.atmos.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public final class Villages {
	private Villages() {
	}

	public static List<BoundingBox> pieces(WorldGenLevel level, BoundingBox area, boolean paths) {
		var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
		StructureManager manager = level.getLevel().structureManager();
		if (level instanceof WorldGenRegion region) {
			manager = manager.forWorldGenRegion(region);
		}
		Set<StructureStart> starts = Collections.newSetFromMap(new IdentityHashMap<>());
		for (int x = SectionPos.blockToSectionCoord(area.minX()); x <= SectionPos.blockToSectionCoord(area.maxX()); x++) {
			for (int z = SectionPos.blockToSectionCoord(area.minZ()); z <= SectionPos.blockToSectionCoord(area.maxZ()); z++) {
				starts.addAll(manager.startsForStructure(new ChunkPos(x, z), s -> structures.wrapAsHolder(s).is(StructureTags.VILLAGE)));
			}
		}
		List<BoundingBox> found = new ArrayList<>();
		for (StructureStart start : starts) {
			for (StructurePiece piece : start.getPieces()) {
				if (piece.getBoundingBox().intersects(area) && (paths || !street(piece))) {
					found.add(piece.getBoundingBox());
				}
			}
		}
		return found;
	}

	public static boolean free(WorldGenLevel level, BoundingBox box) {
		return pieces(level, box, false).isEmpty();
	}

	private static boolean street(StructurePiece piece) {
		return piece instanceof PoolElementStructurePiece pool && pool.getElement().toString().contains("/streets/");
	}
}
