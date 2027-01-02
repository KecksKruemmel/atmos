package de.keckskruemmel.atmos.item;

import java.util.Locale;

import de.keckskruemmel.atmos.sim.Hurricane;
import de.keckskruemmel.atmos.sim.Snapshot;
import de.keckskruemmel.atmos.sim.Storms;
import de.keckskruemmel.atmos.sim.Tornado;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.sim.WeatherState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class WeatherRadioItem extends Item {
	public static final double WARN_RANGE = 800, HURRICANE_RANGE = 2000;
	public static final int COOLDOWN = 40;

	public WeatherRadioItem(Properties properties) {
		super(properties);
	}

	@Override
	public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel server) {
			player.displayClientMessage(report(server, player), true);
			player.getCooldowns().addCooldown(this, COOLDOWN);
		}
		return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
	}

	private static Component hurricane(Snapshot snap, double x, double z, Component text) {
		Hurricane nearest = null;
		double best = HURRICANE_RANGE;
		for (Hurricane h : snap.hurricanes) {
			double d = Math.hypot(h.x - x, h.z - z);
			if (d < best) {
				best = d;
				nearest = h;
			}
		}
		if (nearest == null) {
			return text;
		}
		Component warning = Component.translatable("atmos.radio.hurricane", Storms.name(nearest), WeatherManager.compass(nearest.x - x, nearest.z - z), (int) best);
		return Component.empty().append(warning).append(Component.literal(" | ")).append(text);
	}

	public static Component report(ServerLevel level, Player player) {
		if (level.dimension() != Level.OVERWORLD) {
			return Component.translatable("atmos.radio.no_signal");
		}
		WeatherState state = WeatherState.get(level);
		Snapshot snap = state.snapshot(level.getGameTime(), 0);
		double x = player.getX(), z = player.getZ();
		boolean snow = level.getBiome(player.blockPosition()).value().coldEnoughToSnow(player.blockPosition());
		Component text = Component.translatable("atmos.radio.weather", WeatherManager.describe(snap.precip(x, z), snow, snap.thunder(x, z)),
				String.format(Locale.ROOT, "%.0f", snap.pressure(x, z)));
		Tornado nearest = null;
		double best = WARN_RANGE;
		for (Tornado t : state.tornados) {
			double d = Math.hypot(t.x - x, t.z - z);
			if (d < best) {
				best = d;
				nearest = t;
			}
		}
		if (nearest == null) {
			return hurricane(snap, x, z, text);
		}
		Component warning = Component.translatable("atmos.radio.tornado", nearest.ef, WeatherManager.compass(nearest.x - x, nearest.z - z), (int) best);
		return Component.empty().append(warning).append(Component.literal(" | ")).append(text);
	}
}
