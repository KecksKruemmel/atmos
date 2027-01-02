package de.keckskruemmel.atmos;

import java.util.function.Function;

import com.google.common.collect.ImmutableSet;
import de.keckskruemmel.atmos.block.BunkerLampBlock;
import de.keckskruemmel.atmos.block.HailBlock;
import de.keckskruemmel.atmos.block.RadarBlock;
import de.keckskruemmel.atmos.block.ShelterFixtureBlock;
import de.keckskruemmel.atmos.block.ShelterSignBlock;
import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import de.keckskruemmel.atmos.item.FirstAidKitItem;
import de.keckskruemmel.atmos.item.WeatherRadioItem;
import de.keckskruemmel.atmos.net.AtmosNet;
import de.keckskruemmel.atmos.net.RadarRequestPayload;
import de.keckskruemmel.atmos.net.SettingsChangePayload;
import de.keckskruemmel.atmos.net.SettingsPayload;
import de.keckskruemmel.atmos.sim.NetherWeather;
import de.keckskruemmel.atmos.sim.Config;
import de.keckskruemmel.atmos.sim.Setting;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.sim.WeatherState;
import de.keckskruemmel.atmos.world.GarageShelterFeature;
import de.keckskruemmel.atmos.world.HouseShelterFeature;
import de.keckskruemmel.atmos.world.ShelterAlarm;
import de.keckskruemmel.atmos.world.StormCellarFeature;
import de.keckskruemmel.atmos.world.VillageShelterFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;

@Mod(Atmos.MOD_ID)
public class Atmos {
	public static final String MOD_ID = "atmos";

	public static SoundEvent SIREN_DE_ALERT, SIREN_DE_ALL_CLEAR, SIREN_US_SOUND, SIREN_PNEUMATIC_ALERT, TORNADO_SOUND, WIND_SOUND,
			WIND_STRONG_SOUND, HAIL_SOUND;
	public static Block SIREN, SIREN_US, SIREN_PNEUMATIC, RADAR, SHELTER_SIGN, BUNKER_CONCRETE, BUNKER_FLOOR, BUNKER_PAINT, BUNKER_HAZARD,
			STEEL_SHELF, WATER_CANISTER, VENTILATION_UNIT, EXIT_SIGN, FIRST_AID_CABINET, BUNKER_LAMP, BLAST_DOOR, SIREN_HEAD, SIREN_US_HEAD,
			SIREN_PNEUMATIC_HEAD, HAIL;
	public static final BlockSetType BLAST_DOOR_TYPE = BlockSetType.register(new BlockSetType("atmos_blast_door", true, SoundType.METAL,
			SoundEvents.IRON_DOOR_CLOSE, SoundEvents.IRON_DOOR_OPEN, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundEvents.IRON_TRAPDOOR_OPEN,
			SoundEvents.METAL_PRESSURE_PLATE_CLICK_OFF, SoundEvents.METAL_PRESSURE_PLATE_CLICK_ON, SoundEvents.STONE_BUTTON_CLICK_OFF,
			SoundEvents.STONE_BUTTON_CLICK_ON));
	public static BlockEntityType<SirenBlockEntity> SIREN_ENTITY;
	public static Feature<NoneFeatureConfiguration> STORM_CELLAR, HOUSE_SHELTER, GARAGE_SHELTER, VILLAGE_SHELTER;
	public static Item CANNED_FOOD, EMERGENCY_RATION, FIRST_AID_KIT, WEATHER_RADIO;
	private static final int RADAR_GAP = 10;
	private static final java.util.Map<java.util.UUID, Integer> RADAR_LAST = new java.util.concurrent.ConcurrentHashMap<>();
	private static final java.util.List<Block> BLOCK_ITEMS = new java.util.ArrayList<>();

	public static ResourceLocation id(String path) {
		return new ResourceLocation(MOD_ID, path);
	}

	public Atmos() {
		Config.init(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get());
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		modBus.addListener(this::register);
		modBus.addListener(this::creativeTabs);
		MinecraftForge.EVENT_BUS.addListener(this::serverTick);
		MinecraftForge.EVENT_BUS.addListener(this::levelTick);
		MinecraftForge.EVENT_BUS.addListener(this::stopping);
		MinecraftForge.EVENT_BUS.addListener(this::stopped);
		MinecraftForge.EVENT_BUS.addListener(this::commands);
		MinecraftForge.EVENT_BUS.addListener(this::loggedOut);
		MinecraftForge.EVENT_BUS.addListener(this::fluidSource);
		AtmosNet.register();
		AtmosNet.serverHandler = Atmos::serverMessage;
		DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> de.keckskruemmel.atmos.client.AtmosClient.init(modBus));
	}

	private void register(RegisterEvent event) {
		event.register(Registries.SOUND_EVENT, helper -> {
			SIREN_DE_ALERT = sound(helper, "siren_de_alert");
			SIREN_DE_ALL_CLEAR = sound(helper, "siren_de_all_clear");
			SIREN_US_SOUND = sound(helper, "siren_us");
			SIREN_PNEUMATIC_ALERT = sound(helper, "siren_pneumatic_alert");
			TORNADO_SOUND = sound(helper, "tornado");
			WIND_SOUND = sound(helper, "wind");
			WIND_STRONG_SOUND = sound(helper, "wind_strong");
			HAIL_SOUND = sound(helper, "hail");
		});
		event.register(Registries.BLOCK, helper -> {
			BlockReg r = new BlockReg(helper);
			SIREN = r.siren("siren", SirenBlock.Kind.GERMAN, MapColor.METAL);
			SIREN_US = r.siren("siren_us", SirenBlock.Kind.US, MapColor.COLOR_YELLOW);
			SIREN_PNEUMATIC = r.siren("siren_pneumatic", SirenBlock.Kind.PNEUMATIC, MapColor.SNOW);
			RADAR = r.block("radar", RadarBlock::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.SNOW).strength(3f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
			SHELTER_SIGN = r.block("shelter_sign", ShelterSignBlock::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_ORANGE).strength(1f).sound(SoundType.METAL).noCollission().noOcclusion());
			BUNKER_CONCRETE = r.block("bunker_concrete", Block::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.STONE).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
			BUNKER_FLOOR = r.block("bunker_concrete_floor", Block::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_GRAY).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
			BUNKER_PAINT = r.block("bunker_paint", Block::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_GREEN).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
			BUNKER_HAZARD = r.block("bunker_hazard_stripe", Block::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_YELLOW).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
			STEEL_SHELF = r.fixture("steel_shelf", ShelterFixtureBlock.Fixture.SHELF, MapColor.COLOR_BLUE, SoundType.METAL);
			WATER_CANISTER = r.fixture("water_canister", ShelterFixtureBlock.Fixture.CANISTERS, MapColor.COLOR_BLUE, SoundType.STONE);
			VENTILATION_UNIT = r.fixture("ventilation_unit", ShelterFixtureBlock.Fixture.VENTILATOR, MapColor.COLOR_GREEN, SoundType.METAL);
			EXIT_SIGN = r.block("exit_sign", p -> new ShelterFixtureBlock(p, ShelterFixtureBlock.Fixture.EXIT_SIGN), BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_GREEN).strength(1f).sound(SoundType.METAL).noCollission().noOcclusion().lightLevel(s -> 8));
			FIRST_AID_CABINET = r.block("first_aid_cabinet", p -> new ShelterFixtureBlock(p, ShelterFixtureBlock.Fixture.FIRST_AID),
					BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(1f).sound(SoundType.METAL).noCollission().noOcclusion());
			BUNKER_LAMP = r.block("bunker_lamp", BunkerLampBlock::new, BlockBehaviour.Properties.of()
					.mapColor(MapColor.METAL).strength(1f).sound(SoundType.METAL).noCollission().noOcclusion().lightLevel(s -> 14));
			BLAST_DOOR = r.block("blast_door", p -> new DoorBlock(p, BLAST_DOOR_TYPE), BlockBehaviour.Properties.of()
					.mapColor(MapColor.METAL).strength(5f, 18f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
					.pushReaction(PushReaction.DESTROY));
			SIREN_HEAD = r.plain("siren_head", new Block(BlockBehaviour.Properties.of().noOcclusion().noLootTable()));
			SIREN_US_HEAD = r.plain("siren_us_head", new Block(BlockBehaviour.Properties.of().noOcclusion().noLootTable()));
			SIREN_PNEUMATIC_HEAD = r.plain("siren_pneumatic_head", new Block(BlockBehaviour.Properties.of().noOcclusion().noLootTable()));
			HAIL = r.plain("hail", new HailBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.1f).sound(SoundType.SNOW)
					.replaceable().noCollission().randomTicks().pushReaction(PushReaction.DESTROY)));
		});
		event.register(Registries.ITEM, helper -> {
			for (Block block : BLOCK_ITEMS) {
				helper.register(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(block), new BlockItem(block, new Item.Properties()));
			}
			CANNED_FOOD = item(helper, "canned_food", new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(6)
					.saturationMod(0.8f).build())));
			EMERGENCY_RATION = item(helper, "emergency_ration", new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(4)
					.saturationMod(0.6f).alwaysEat().build())));
			FIRST_AID_KIT = item(helper, "first_aid_kit", new FirstAidKitItem(new Item.Properties().stacksTo(16)));
			WEATHER_RADIO = item(helper, "weather_radio", new WeatherRadioItem(new Item.Properties().stacksTo(1)));
		});
		event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
			SIREN_ENTITY = BlockEntityType.Builder.of(SirenBlockEntity::new, SIREN, SIREN_US, SIREN_PNEUMATIC).build(null);
			helper.register(id("siren"), SIREN_ENTITY);
		});
		event.register(Registries.FEATURE, helper -> {
			STORM_CELLAR = feature(helper, "storm_cellar", new StormCellarFeature(NoneFeatureConfiguration.CODEC));
			HOUSE_SHELTER = feature(helper, "house_shelter", new HouseShelterFeature(NoneFeatureConfiguration.CODEC));
			GARAGE_SHELTER = feature(helper, "garage_shelter", new GarageShelterFeature(NoneFeatureConfiguration.CODEC));
			VILLAGE_SHELTER = feature(helper, "village_shelter", new VillageShelterFeature(NoneFeatureConfiguration.CODEC));
		});
		event.register(Registries.POINT_OF_INTEREST_TYPE, helper -> helper.register(ShelterAlarm.POI_ID,
				new PoiType(ImmutableSet.copyOf(SHELTER_SIGN.getStateDefinition().getPossibleStates()), 0, 1)));
	}

	private static SoundEvent sound(RegisterEvent.RegisterHelper<SoundEvent> helper, String name) {
		SoundEvent sound = SoundEvent.createVariableRangeEvent(id(name));
		helper.register(id(name), sound);
		return sound;
	}

	private static Item item(RegisterEvent.RegisterHelper<Item> helper, String name, Item item) {
		helper.register(id(name), item);
		return item;
	}

	private static <F extends Feature<?>> F feature(RegisterEvent.RegisterHelper<Feature<?>> helper, String name, F feature) {
		helper.register(id(name), feature);
		return feature;
	}

	private record BlockReg(RegisterEvent.RegisterHelper<Block> helper) {
		Block plain(String name, Block block) {
			helper.register(id(name), block);
			return block;
		}

		Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties props) {
			Block block = plain(name, factory.apply(props));
			BLOCK_ITEMS.add(block);
			return block;
		}

		Block siren(String name, SirenBlock.Kind kind, MapColor color) {
			return block(name, p -> new SirenBlock(kind, p), BlockBehaviour.Properties.of()
					.mapColor(color).strength(3f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
		}

		Block fixture(String name, ShelterFixtureBlock.Fixture fixture, MapColor color, SoundType sound) {
			return block(name, p -> new ShelterFixtureBlock(p, fixture), BlockBehaviour.Properties.of()
					.mapColor(color).strength(2f, 6f).sound(sound).requiresCorrectToolForDrops().noOcclusion());
		}
	}

	private static void serverMessage(ServerPlayer player, Object msg) {
		if (msg instanceof SettingsChangePayload payload) {
			WeatherState st = WeatherState.get(player.server.overworld());
			boolean editable = player.server.isSingleplayerOwner(player.getGameProfile()) || player.hasPermissions(2);
			if (editable && payload.index() >= 0 && payload.index() < Setting.values().length) {
				st.set(Setting.values()[payload.index()], payload.value());
			}
			AtmosNet.send(player, new SettingsPayload(st.settings.clone(), editable, payload.index() < 0));
		} else if (msg instanceof RadarRequestPayload payload) {
			int tick = player.server.getTickCount();
			Integer last = RADAR_LAST.put(player.getUUID(), tick);
			if (last != null && tick - last < RADAR_GAP) {
				RADAR_LAST.put(player.getUUID(), last);
				return;
			}
			int scale = Math.max(4, Math.min(64, payload.scale()));
			ServerLevel level = player.serverLevel();
			boolean near = player.blockPosition().distSqr(payload.pos()) < 100;
			if (near && level.dimension() == Level.OVERWORLD && level.getBlockState(payload.pos()).is(RADAR)) {
				AtmosNet.send(player, WeatherManager.radar(level, payload.pos(), scale, false, payload.map()));
			}
		}
	}

	private void serverTick(TickEvent.ServerTickEvent event) {
		if (event.phase == TickEvent.Phase.END) {
			WeatherManager.tick(event.getServer());
			NetherWeather.tick(event.getServer());
		}
	}

	private void levelTick(TickEvent.LevelTickEvent event) {
		if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) {
			ShelterAlarm.tick(level);
		}
	}

	private void stopping(ServerStoppingEvent event) {
		NetherWeather.stopping(event.getServer());
	}

	private void stopped(ServerStoppedEvent event) {
		ShelterAlarm.clear();
			de.keckskruemmel.atmos.sim.HurricaneEffects.clear();
		Config.close();
		NetherWeather.clear();
	}

	private void commands(RegisterCommandsEvent event) {
		AtmosCommand.register(event.getDispatcher());
	}

	private void fluidSource(net.minecraftforge.event.level.BlockEvent.CreateFluidSourceEvent event) {
		if (event.getLevel() instanceof ServerLevel level && de.keckskruemmel.atmos.sim.StormSurge.nearSurge(level, event.getPos())) {
			event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
		}
	}

	private void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		RADAR_LAST.remove(event.getEntity().getUUID());
	}

	private void creativeTabs(BuildCreativeModeTabContentsEvent event) {
		var tab = event.getTabKey();
		if (tab == CreativeModeTabs.FOOD_AND_DRINKS) {
			event.accept(CANNED_FOOD);
			event.accept(EMERGENCY_RATION);
		} else if (tab == CreativeModeTabs.TOOLS_AND_UTILITIES) {
			event.accept(FIRST_AID_KIT);
			event.accept(WEATHER_RADIO);
		} else if (tab == CreativeModeTabs.BUILDING_BLOCKS) {
			event.accept(BUNKER_CONCRETE);
			event.accept(BUNKER_PAINT);
			event.accept(BUNKER_FLOOR);
			event.accept(BUNKER_HAZARD);
			event.accept(BLAST_DOOR);
		} else if (tab == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
			event.accept(STEEL_SHELF);
			event.accept(WATER_CANISTER);
			event.accept(VENTILATION_UNIT);
			event.accept(BUNKER_LAMP);
			event.accept(EXIT_SIGN);
			event.accept(FIRST_AID_CABINET);
		} else if (tab == CreativeModeTabs.REDSTONE_BLOCKS) {
			event.accept(SIREN);
			event.accept(SIREN_US);
			event.accept(SIREN_PNEUMATIC);
			event.accept(RADAR);
			event.accept(SHELTER_SIGN);
		}
	}
}
