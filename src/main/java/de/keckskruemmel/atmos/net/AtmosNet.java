package de.keckskruemmel.atmos.net;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class AtmosNet {
	public static Consumer<Object> clientHandler = msg -> {
	};
	public static BiConsumer<ServerPlayer, Object> serverHandler = (player, msg) -> {
	};

	private record Entry<T>(Class<T> type, BiConsumer<T, FriendlyByteBuf> write, Function<FriendlyByteBuf, T> read) {
		void encode(Object msg, FriendlyByteBuf buf) {
			write.accept(type.cast(msg), buf);
		}
	}

	private static final List<Entry<?>> ENTRIES = List.of(
			new Entry<>(WeatherSyncPayload.class, WeatherSyncPayload::write, WeatherSyncPayload::read),
			new Entry<>(RadarPayload.class, RadarPayload::write, RadarPayload::read),
			new Entry<>(CloudPayload.class, CloudPayload::write, CloudPayload::read),
			new Entry<>(SettingsPayload.class, SettingsPayload::write, SettingsPayload::read),
			new Entry<>(StormPayload.class, StormPayload::write, StormPayload::read),
			new Entry<>(NetherPayload.class, NetherPayload::write, NetherPayload::read),
			new Entry<>(RadarRequestPayload.class, RadarRequestPayload::write, RadarRequestPayload::read),
			new Entry<>(SettingsChangePayload.class, SettingsChangePayload::write, SettingsChangePayload::read));
	private static final int FIRST_SERVERBOUND = 6;

	public record ToClient(Object msg) implements CustomPacketPayload {
		public static final Type<ToClient> TYPE = new Type<>(Atmos.id("to_client"));

		@Override
		public Type<ToClient> type() {
			return TYPE;
		}
	}

	public record ToServer(Object msg) implements CustomPacketPayload {
		public static final Type<ToServer> TYPE = new Type<>(Atmos.id("to_server"));

		@Override
		public Type<ToServer> type() {
			return TYPE;
		}
	}

	private AtmosNet() {
	}

	private static void write(FriendlyByteBuf buf, Object msg) {
		for (int i = 0; i < ENTRIES.size(); i++) {
			if (ENTRIES.get(i).type == msg.getClass()) {
				buf.writeByte(i);
				ENTRIES.get(i).encode(msg, buf);
				return;
			}
		}
		throw new IllegalArgumentException(msg.getClass().getName());
	}

	private static Object read(FriendlyByteBuf buf, boolean serverbound) {
		int i = buf.readUnsignedByte();
		if (i >= ENTRIES.size() || (i >= FIRST_SERVERBOUND) != serverbound) {
			throw new IllegalArgumentException("Bad Atmos message id " + i);
		}
		return ENTRIES.get(i).read.apply(buf);
	}

	public static void register(RegisterPayloadHandlersEvent event) {
		var registrar = event.registrar("1");
		registrar.playToClient(ToClient.TYPE,
				StreamCodec.<FriendlyByteBuf, ToClient>of((buf, p) -> write(buf, p.msg), buf -> new ToClient(read(buf, false))),
				(p, ctx) -> clientHandler.accept(p.msg));
		registrar.playToServer(ToServer.TYPE,
				StreamCodec.<FriendlyByteBuf, ToServer>of((buf, p) -> write(buf, p.msg), buf -> new ToServer(read(buf, true))),
				(p, ctx) -> {
					if (ctx.player() instanceof ServerPlayer player) {
						serverHandler.accept(player, p.msg);
					}
				});
	}

	public static void send(ServerPlayer player, Object msg) {
		PacketDistributor.sendToPlayer(player, new ToClient(msg));
	}

	public static void sendToServer(Object msg) {
		PacketDistributor.sendToServer(new ToServer(msg));
	}
}
