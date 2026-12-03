package de.keckskruemmel.atmos.world;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.block.ShelterSignBlock;
import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.sim.Setting;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.sim.WeatherState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

public final class ShelterAlarm {
	public static final Identifier POI_ID = Atmos.id("shelter");
	public static final ResourceKey<PoiType> POI = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, POI_ID);
	static final int CHECK = 10, PLAYER_RANGE = 128, SIREN_RANGE = 160, TORNADO_RANGE = 200, SEARCH = 80, DOORS = 16, CLOSE_AFTER = 200;
	static final int WARN = 24;
	private static final float SPEED = 1.0f;
	private static final Set<GlobalPos> SIRENS = new HashSet<>();
	private static final Set<UUID> FLEEING = new HashSet<>();
	private static final Map<UUID, GuardGoal.Post> GUARDS = new HashMap<>();
	private static final Map<GlobalPos, BlockPos> ENTRANCES = new HashMap<>();
	private static final Set<IronGolem> GUARDING = Collections.newSetFromMap(new WeakHashMap<>());

	private ShelterAlarm() {
	}

	public static void siren(Level level, BlockPos pos, boolean sounding) {
		GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
		if (sounding) {
			SIRENS.add(at);
		} else {
			SIRENS.remove(at);
		}
	}

	public static void clear() {
		SIRENS.clear();
		FLEEING.clear();
		GUARDS.clear();
		ENTRANCES.clear();
		GUARDING.clear();
	}

	public static void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (now % CHECK != 0) {
			return;
		}
		Set<Villager> villagers = new HashSet<>();
		for (ServerPlayer p : level.players()) {
			villagers.addAll(level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(PLAYER_RANGE)));
		}
		boolean enabled = WeatherState.get(level.getServer().overworld()).on(Setting.VILLAGER_FLIGHT);
		List<Villager> alarmed = enabled ? villagers.stream().filter(v -> danger(level, v.blockPosition())).toList() : List.of();
		for (Villager v : villagers) {
			if (alarmed.contains(v) || alarmed.stream().anyMatch(a -> a.distanceToSqr(v) < WARN * WARN)) {
				flee(level, v, now);
			} else if (FLEEING.remove(v.getUUID())) {
				release(level, v);
			}
		}
		guard(level, enabled);
		close(level, now);
	}

	static boolean danger(ServerLevel level, BlockPos pos) {
		for (GlobalPos s : SIRENS) {
			if (s.dimension() == level.dimension() && s.pos().closerThan(pos, SIREN_RANGE)
					&& level.getBlockState(s.pos()).getBlock() instanceof SirenBlock && level.getBlockState(s.pos()).getValue(SirenBlock.ACTIVE)) {
				return true;
			}
		}
		return level.dimension() == Level.OVERWORLD && WeatherManager.alarm(level, pos, TORNADO_RANGE);
	}

	private static void flee(ServerLevel level, Villager v, long now) {
		FLEEING.add(v.getUUID());
		Brain<Villager> brain = v.getBrain();
		brain.setMemory(MemoryModuleType.HEARD_BELL_TIME, now);
		if (v.isSleeping()) {
			v.stopSleeping();
		}
		v.addEffect(new MobEffectInstance(MobEffects.SPEED, CHECK * 3, 1, false, false));
		Optional<BlockPos> sign = level.getPoiManager().findClosest(h -> h.is(POI), v.blockPosition(), SEARCH, PoiManager.Occupancy.ANY);
		if (sign.isEmpty()) {
			follow(level, v);
			panic(level, v);
			return;
		}
		BlockPos spot = spot(level, sign.get());
		if (!inside(v.blockPosition(), spot) || !brain.getMemory(MemoryModuleType.WALK_TARGET).map(t -> inside(t.getTarget().currentBlockPosition(), spot)).orElse(true)) {
			brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(spot, SPEED, 1));
			panic(level, v);
		}
		open(level, sign.get(), now);
	}

	private static void follow(ServerLevel level, Villager baby) {
		if (!baby.isBaby()) {
			return;
		}
		level.getEntitiesOfClass(Villager.class, baby.getBoundingBox().inflate(WARN), a -> !a.isBaby() && FLEEING.contains(a.getUUID())).stream()
				.min((a, b) -> Double.compare(a.distanceToSqr(baby), b.distanceToSqr(baby)))
				.ifPresent(a -> baby.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new EntityTracker(a, false), SPEED, 2)));
	}

	private static void panic(ServerLevel level, Villager v) {
		if (v.getRandom().nextInt(4) == 0) {
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, v.getX(), v.getY() + v.getBbHeight() + 0.2, v.getZ(), 1, 0.25, 0.1, 0.25, 0);
		}
		if (v.getRandom().nextInt(5) == 0) {
			v.playSound(SoundEvents.VILLAGER_NO, 1f, 1f + (v.getRandom().nextFloat() - 0.5f) * 0.2f);
		}
	}

	private static void guard(ServerLevel level, boolean enabled) {
		Set<IronGolem> golems = new HashSet<>();
		for (ServerPlayer p : level.players()) {
			golems.addAll(level.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(PLAYER_RANGE)));
		}
		for (IronGolem g : golems) {
			Optional<BlockPos> sign = enabled && danger(level, g.blockPosition())
					? level.getPoiManager().findClosest(h -> h.is(POI), g.blockPosition(), SEARCH, PoiManager.Occupancy.ANY) : Optional.empty();
			if (sign.isPresent()) {
				if (GUARDING.add(g)) {
					g.goalSelector.addGoal(0, new GuardGoal(g, GUARDS));
				}
				GUARDS.put(g.getUUID(), post(level, sign.get()));
			} else {
				GUARDS.remove(g.getUUID());
			}
		}
	}

	public static GuardGoal.Post post(ServerLevel level, BlockPos sign) {
		BlockPos spot = spot(level, sign);
		BlockPos pos = ENTRANCES.computeIfAbsent(GlobalPos.of(level.dimension(), sign), k -> entrance(level, spot));
		Vec3 out = new Vec3(pos.getX() - spot.getX(), 0, pos.getZ() - spot.getZ());
		out = out.lengthSqr() < 1 ? Vec3.ZERO : out.normalize().scale(8);
		return new GuardGoal.Post(pos, Vec3.atCenterOf(pos).add(out).add(0, 1.5, 0));
	}

	private static BlockPos entrance(ServerLevel level, BlockPos spot) {
		ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(spot));
		Set<BlockPos> seen = new HashSet<>(queue);
		for (int n = 0; !queue.isEmpty() && n < 6000; n++) {
			BlockPos p = queue.poll();
			BlockState s = level.getBlockState(p);
			if (level.canSeeSky(p) && p.getY() >= ground(level, p) - 1 && s.getCollisionShape(level, p).isEmpty() && !(s.getBlock() instanceof DoorBlock)) {
				return p;
			}
			for (Direction d : Direction.values()) {
				BlockPos q = p.relative(d);
				if (passable(level, q) && seen.add(q)) {
					queue.add(q);
				}
			}
		}
		return spot;
	}

	private static int ground(ServerLevel level, BlockPos p) {
		int top = Integer.MIN_VALUE;
		for (int[] d : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
			top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX() + d[0], p.getZ() + d[1]));
		}
		return top;
	}

	private static boolean passable(ServerLevel level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		if (s.getBlock() instanceof TrapDoorBlock) {
			return !level.getBlockState(p.below()).is(Blocks.LADDER);
		}
		return s.getBlock() instanceof DoorBlock || s.is(Blocks.LADDER) || s.getCollisionShape(level, p).isEmpty();
	}

	private static boolean inside(BlockPos pos, BlockPos spot) {
		return Math.abs(pos.getY() - spot.getY()) <= 2 && pos.distToCenterSqr(spot.getX() + 0.5, pos.getY() + 0.5, spot.getZ() + 0.5) < 6 * 6;
	}

	static BlockPos spot(ServerLevel level, BlockPos sign) {
		BlockState state = level.getBlockState(sign);
		BlockPos pos = state.getBlock() instanceof ShelterSignBlock ? sign.relative(state.getValue(ShelterSignBlock.FACING)) : sign;
		for (int i = 0; i < 4 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(); i++) {
			pos = pos.below();
		}
		return pos;
	}

	private static void release(ServerLevel level, Villager v) {
		Brain<Villager> brain = v.getBrain();
		brain.eraseMemory(MemoryModuleType.HEARD_BELL_TIME);
		brain.eraseMemory(MemoryModuleType.HIDING_PLACE);
		brain.eraseMemory(MemoryModuleType.WALK_TARGET);
		brain.updateActivityFromSchedule(level.environmentAttributes(), level.getGameTime(), v.position());
	}

	private static void open(ServerLevel level, BlockPos sign, long now) {
		ShelterDoors saved = ShelterDoors.get(level);
		GlobalPos key = GlobalPos.of(level.dimension(), sign);
		ShelterDoors.Opened o = saved.opened.get(key);
		saved.setDirty();
		if (o != null) {
			o.last = now;
			return;
		}
		o = new ShelterDoors.Opened();
		o.last = now;
		saved.opened.put(key, o);
		for (BlockPos p : BlockPos.betweenClosed(sign.offset(-DOORS, -DOORS, -DOORS), sign.offset(DOORS, DOORS, DOORS))) {
			BlockState s = level.getBlockState(p);
			if (s.getBlock() instanceof DoorBlock door && (!door.type().canOpenByHand() || s.is(Atmos.BLAST_DOOR)) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
					&& !door.isOpen(s)) {
				door.setOpen(null, level, s, p, true);
				o.doors.add(p.immutable());
			} else if (s.getBlock() instanceof TrapDoorBlock && !s.getValue(TrapDoorBlock.OPEN) && !level.getBlockState(p.below()).is(Blocks.LADDER)) {
				level.setBlock(p, s.setValue(TrapDoorBlock.OPEN, true), Block.UPDATE_ALL);
				o.doors.add(p.immutable());
			}
		}
	}

	private static void close(ServerLevel level, long now) {
		ShelterDoors saved = ShelterDoors.get(level);
		for (Iterator<Map.Entry<GlobalPos, ShelterDoors.Opened>> it = saved.opened.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<GlobalPos, ShelterDoors.Opened> e = it.next();
			BlockPos sign = e.getKey().pos();
			if (e.getKey().dimension() != level.dimension() || now - e.getValue().last < CLOSE_AFTER || !level.isLoaded(sign)
					|| !level.getEntitiesOfClass(Villager.class, new AABB(sign).inflate(DOORS)).isEmpty()) {
				continue;
			}
			for (BlockPos p : e.getValue().doors) {
				BlockState s = level.getBlockState(p);
				if (s.getBlock() instanceof DoorBlock door && door.isOpen(s) && !s.getValue(BlockStateProperties.POWERED)) {
					door.setOpen(null, level, s, p, false);
				} else if (s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN) && !s.getValue(BlockStateProperties.POWERED)) {
					level.setBlock(p, s.setValue(TrapDoorBlock.OPEN, false), Block.UPDATE_ALL);
				}
			}
			it.remove();
			saved.setDirty();
		}
	}
}
