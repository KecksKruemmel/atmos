package de.keckskruemmel.atmos.net;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Forge replacement for the Fabric payload registry. Every payload keeps its own
 * write/read pair; clientbound messages are handed to {@link #clientHandler},
 * which the client entrypoint installs, so this class never touches client code.
 */
public final class AtmosNet {
	private static final String VERSION = "1";
	public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Atmos.id("main"), () -> VERSION, VERSION::equals,
			VERSION::equals);
	public static Consumer<Object> clientHandler = msg -> {
	};
	public static BiConsumer<ServerPlayer, Object> serverHandler = (player, msg) -> {
	};
	private static int nextId;

	private AtmosNet() {
	}

	public static void register() {
		toClient(WeatherSyncPayload.class, WeatherSyncPayload::write, WeatherSyncPayload::read);
		toClient(RadarPayload.class, RadarPayload::write, RadarPayload::read);
		toClient(CloudPayload.class, CloudPayload::write, CloudPayload::read);
		toClient(SettingsPayload.class, SettingsPayload::write, SettingsPayload::read);
		toClient(StormPayload.class, StormPayload::write, StormPayload::read);
		toClient(NetherPayload.class, NetherPayload::write, NetherPayload::read);
		toServer(RadarRequestPayload.class, RadarRequestPayload::write, RadarRequestPayload::read);
		toServer(SettingsChangePayload.class, SettingsChangePayload::write, SettingsChangePayload::read);
	}

	private static <T> void toClient(Class<T> type, BiConsumer<T, FriendlyByteBuf> write, Function<FriendlyByteBuf, T> read) {
		CHANNEL.messageBuilder(type, nextId++, NetworkDirection.PLAY_TO_CLIENT).encoder(write).decoder(read)
				.consumerMainThread((T msg, Supplier<NetworkEvent.Context> ctx) -> clientHandler.accept(msg)).add();
	}

	private static <T> void toServer(Class<T> type, BiConsumer<T, FriendlyByteBuf> write, Function<FriendlyByteBuf, T> read) {
		CHANNEL.messageBuilder(type, nextId++, NetworkDirection.PLAY_TO_SERVER).encoder(write).decoder(read)
				.consumerMainThread((T msg, Supplier<NetworkEvent.Context> ctx) -> {
					ServerPlayer player = ctx.get().getSender();
					if (player != null) {
						serverHandler.accept(player, msg);
					}
				}).add();
	}

	public static void send(ServerPlayer player, Object msg) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
	}

	public static void sendToServer(Object msg) {
		CHANNEL.sendToServer(msg);
	}
}
