package de.keckskruemmel.atmos.sim;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

public final class WeatherState extends SavedData {
	public static final String NAME = "atmos";
	private static final int MAX_REPAIRS = 50_000;

	public record Repair(BlockPos pos, BlockState state, long time) {
	}

	public final List<PressureSystem> systems = new ArrayList<>();
	public final List<StormCell> cells = new ArrayList<>();
	public final List<Tornado> tornados = new ArrayList<>();
	public final Deque<Repair> repairs = new ArrayDeque<>();
	public final List<Hurricane> hurricanes = new ArrayList<>();
	public final List<Blizzard> blizzards = new ArrayList<>();
	public final LongLinkedOpenHashSet surge = new LongLinkedOpenHashSet(), drifts = new LongLinkedOpenHashSet();
	public long nextHurricane;
	public final int[] settings = new int[Setting.values().length];
	public boolean started = false;
	public long nextId = 1, nextLow, nextHigh;
	public final List<double[]> anchors = new ArrayList<>();
	public int regions = 1;
	public static final double REGION = 4000;
	public Snapshot current;
	public long currentTime = -1;
	public long quietUntil;
	public double seasonShift;

	public WeatherState() {
		System.arraycopy(Config.defaults(), 0, settings, 0, settings.length);
	}

	public int get(Setting s) {
		return settings[s.ordinal()];
	}

	public boolean on(Setting s) {
		return settings[s.ordinal()] > 0;
	}

	public void set(Setting s, int value) {
		settings[s.ordinal()] = s.clamp(value);
		setDirty();
		Config.save(this);
	}

	public static WeatherState get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(WeatherState::new, (tag, registries) -> WeatherState.load(tag)), NAME);
	}

	public long id() {
		setDirty();
		return nextId++;
	}

	public void anchor(List<? extends net.minecraft.world.entity.Entity> players) {
		anchors.clear();
		for (var p : players) {
			anchors.add(new double[]{p.getX(), p.getZ()});
		}
		group();
	}

	public void group() {
		List<double[]> heads = new ArrayList<>();
		for (double[] a : anchors) {
			if (distance(heads, a[0], a[1]) > REGION) {
				heads.add(a);
			}
		}
		regions = Math.max(1, heads.size());
	}

	public boolean far(double x, double z, double r) {
		return distance(anchors, x, z) > r;
	}

	private static double distance(List<double[]> points, double x, double z) {
		double best = Double.MAX_VALUE;
		for (double[] a : points) {
			best = Math.min(best, Math.hypot(a[0] - x, a[1] - z));
		}
		return best;
	}

	public Snapshot now(long time) {
		if (current == null || currentTime != time) {
			current = snapshot(time, 0);
			currentTime = time;
		}
		return current;
	}

	public Snapshot snapshot(double time, double dt) {
		Snapshot s = new Snapshot(systems, cells, on(Setting.HURRICANES) ? hurricanes : List.of(), on(Setting.BLIZZARD) ? blizzards : List.of(), time, dt);
		s.year = Season.serverYear;
		return s;
	}

	public StormCell cell(long id) {
		for (StormCell c : cells) {
			if (c.id == id) {
				return c;
			}
		}
		return null;
	}

	public void remember(BlockPos pos, BlockState state, long time) {
		if (repairs.size() >= MAX_REPAIRS) {
			repairs.pollFirst();
		}
		repairs.addLast(new Repair(pos.immutable(), state, time));
	}

	private static <T> void putList(CompoundTag tag, String key, List<T> items, Function<T, CompoundTag> save) {
		ListTag list = new ListTag();
		for (T item : items) {
			list.add(save.apply(item));
		}
		tag.put(key, list);
	}

	private static <T> void readList(CompoundTag tag, String key, List<T> out, Function<CompoundTag, T> load) {
		for (Tag t : de.keckskruemmel.atmos.sim.NbtCompat.list(tag, key)) {
			if (t instanceof CompoundTag c) {
				out.add(load.apply(c));
			}
		}
	}

	@Override
	public CompoundTag save(CompoundTag out, net.minecraft.core.HolderLookup.Provider registries) {
		out.merge(saveTag());
		return out;
	}

	private CompoundTag saveTag() {
		CompoundTag t = new CompoundTag();
		putList(t, "systems", systems, PressureSystem::save);
		putList(t, "cells", cells, StormCell::save);
		putList(t, "tornados", tornados, Tornado::save);
		putList(t, "hurricanes", hurricanes, Hurricane::save);
		putList(t, "blizzards", blizzards, Blizzard::save);
		t.putLongArray("surge", surge.toLongArray());
		t.putLongArray("drifts", drifts.toLongArray());
		t.putLong("nextHurricane", nextHurricane);
		ListTag rep = new ListTag();
		for (Repair r : repairs) {
			CompoundTag c = new CompoundTag();
			c.putLong("pos", r.pos.asLong());
			c.putLong("time", r.time);
			c.put("state", NbtUtils.writeBlockState(r.state));
			rep.add(c);
		}
		t.put("repairs", rep);
		CompoundTag set = new CompoundTag();
		for (Setting s : Setting.values()) {
			set.putInt(s.key(), get(s));
		}
		t.put("settings", set);
		t.putBoolean("started", started);
		t.putLong("nextId", nextId);
		t.putLong("nextLow", nextLow);
		t.putLong("nextHigh", nextHigh);
		t.putDouble("seasonShift", seasonShift);
		return t;
	}

	private static WeatherState load(CompoundTag t) {
		WeatherState s = new WeatherState();
		readList(t, "systems", s.systems, PressureSystem::load);
		readList(t, "cells", s.cells, StormCell::load);
		readList(t, "tornados", s.tornados, Tornado::load);
		readList(t, "hurricanes", s.hurricanes, Hurricane::load);
		readList(t, "blizzards", s.blizzards, Blizzard::load);
		de.keckskruemmel.atmos.sim.NbtCompat.longs(t, "surge").ifPresent(a -> s.surge.addAll(LongArrayList.wrap(a)));
		de.keckskruemmel.atmos.sim.NbtCompat.longs(t, "drifts").ifPresent(a -> s.drifts.addAll(LongArrayList.wrap(a)));
		s.nextHurricane = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "nextHurricane", 0);
		for (Tag tag : de.keckskruemmel.atmos.sim.NbtCompat.list(t, "repairs")) {
			if (tag instanceof CompoundTag c) {
				BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), c.getCompound("state"));
				s.repairs.addLast(new Repair(BlockPos.of(de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(c, "pos", 0)), state, de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(c, "time", 0)));
			}
		}
		CompoundTag set = t.getCompound("settings");
		s.settings[Setting.DESTRUCTION.ordinal()] = de.keckskruemmel.atmos.sim.NbtCompat.getBooleanOr(t, "destruction", true) ? 1 : 0;
		s.settings[Setting.REPAIR.ordinal()] = de.keckskruemmel.atmos.sim.NbtCompat.getBooleanOr(t, "repair", false) ? 1 : 0;
		for (Setting k : Setting.values()) {
			s.settings[k.ordinal()] = k.clamp(de.keckskruemmel.atmos.sim.NbtCompat.getIntOr(set, k.key(), s.settings[k.ordinal()]));
		}
		s.started = de.keckskruemmel.atmos.sim.NbtCompat.getBooleanOr(t, "started", false);
		s.nextId = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "nextId", 1);
		s.nextLow = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "nextLow", 0);
		s.nextHigh = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "nextHigh", 0);
		s.seasonShift = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "seasonShift", 0);
		return s;
	}
}
