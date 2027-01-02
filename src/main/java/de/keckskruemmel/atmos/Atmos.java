package de.keckskruemmel.atmos;

import java.util.function.Function;
import java.util.function.Predicate;

import de.keckskruemmel.atmos.block.BunkerLampBlock;
import de.keckskruemmel.atmos.block.HailBlock;
import de.keckskruemmel.atmos.block.ShelterFixtureBlock;
import de.keckskruemmel.atmos.block.RadarBlock;
import de.keckskruemmel.atmos.block.ShelterSignBlock;
import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import de.keckskruemmel.atmos.item.FirstAidKitItem;
import de.keckskruemmel.atmos.item.WeatherRadioItem;
import de.keckskruemmel.atmos.net.CloudPayload;
import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.net.RadarRequestPayload;
import de.keckskruemmel.atmos.net.SettingsChangePayload;
import de.keckskruemmel.atmos.net.SettingsPayload;
import de.keckskruemmel.atmos.net.StormPayload;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;
import de.keckskruemmel.atmos.sim.Config;
import de.keckskruemmel.atmos.sim.Setting;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.sim.WeatherState;
import de.keckskruemmel.atmos.world.GarageShelterFeature;
import de.keckskruemmel.atmos.world.HouseShelterFeature;
import de.keckskruemmel.atmos.world.ShelterAlarm;
import de.keckskruemmel.atmos.world.StormCellarFeature;
import de.keckskruemmel.atmos.world.VillageShelterFeature;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.block.type.BlockSetTypeBuilder;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public class Atmos implements ModInitializer {
	public static final String MOD_ID = "atmos";

	public static final SoundEvent SIREN_DE_ALERT = sound("siren_de_alert");
	public static final SoundEvent SIREN_DE_ALL_CLEAR = sound("siren_de_all_clear");
	public static final SoundEvent SIREN_US_SOUND = sound("siren_us");
	public static final SoundEvent SIREN_PNEUMATIC_ALERT = sound("siren_pneumatic_alert");
	public static final SoundEvent TORNADO_SOUND = sound("tornado");
	public static final SoundEvent WIND_SOUND = sound("wind");
	public static final SoundEvent WIND_STRONG_SOUND = sound("wind_strong");
	public static final SoundEvent HAIL_SOUND = sound("hail");
	public static final Block SIREN = siren("siren", SirenBlock.Kind.GERMAN, MapColor.METAL);
	public static final Block SIREN_US = siren("siren_us", SirenBlock.Kind.US, MapColor.COLOR_YELLOW);
	public static final Block SIREN_PNEUMATIC = siren("siren_pneumatic", SirenBlock.Kind.PNEUMATIC, MapColor.SNOW);
	private static final int RADAR_GAP = 10;
	private static final java.util.Map<java.util.UUID, Integer> RADAR_LAST = new java.util.concurrent.ConcurrentHashMap<>();
	public static final Block RADAR = block("radar", RadarBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.SNOW).strength(3f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
	public static final Block SHELTER_SIGN = block("shelter_sign", ShelterSignBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_ORANGE).strength(1f).sound(SoundType.METAL).noCollision().noOcclusion());
	public static final Block BUNKER_CONCRETE = block("bunker_concrete", Block::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.STONE).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
	public static final Block BUNKER_FLOOR = block("bunker_concrete_floor", Block::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_GRAY).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
	public static final Block BUNKER_PAINT = block("bunker_paint", Block::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_GREEN).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
	public static final Block BUNKER_HAZARD = block("bunker_hazard_stripe", Block::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_YELLOW).strength(3f, 12f).sound(SoundType.STONE).requiresCorrectToolForDrops());
	public static final Block STEEL_SHELF = fixture("steel_shelf", ShelterFixtureBlock.Fixture.SHELF, MapColor.COLOR_BLUE, SoundType.METAL);
	public static final Block WATER_CANISTER = fixture("water_canister", ShelterFixtureBlock.Fixture.CANISTERS, MapColor.COLOR_BLUE, SoundType.STONE);
	public static final Block VENTILATION_UNIT = fixture("ventilation_unit", ShelterFixtureBlock.Fixture.VENTILATOR, MapColor.COLOR_GREEN, SoundType.METAL);
	public static final Block EXIT_SIGN = block("exit_sign", p -> new ShelterFixtureBlock(p, ShelterFixtureBlock.Fixture.EXIT_SIGN), BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_GREEN).strength(1f).sound(SoundType.METAL).noCollision().noOcclusion().lightLevel(s -> 8));
	public static final Block FIRST_AID_CABINET = block("first_aid_cabinet", p -> new ShelterFixtureBlock(p, ShelterFixtureBlock.Fixture.FIRST_AID), BlockBehaviour.Properties.of()
			.mapColor(MapColor.SNOW).strength(1f).sound(SoundType.METAL).noCollision().noOcclusion());
	public static final Block BUNKER_LAMP = block("bunker_lamp", BunkerLampBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.METAL).strength(1f).sound(SoundType.METAL).noCollision().noOcclusion().lightLevel(s -> 14));
	public static final BlockSetType BLAST_DOOR_TYPE = BlockSetTypeBuilder.copyOf(BlockSetType.IRON).openableByHand(true).register(id("blast_door"));
	public static final Block BLAST_DOOR = block("blast_door", p -> new DoorBlock(BLAST_DOOR_TYPE, p), BlockBehaviour.Properties.of()
			.mapColor(MapColor.METAL).strength(5f, 18f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().pushReaction(PushReaction.DESTROY));
	public static final Block SIREN_HEAD = head("siren_head"), SIREN_US_HEAD = head("siren_us_head"),
			SIREN_PNEUMATIC_HEAD = head("siren_pneumatic_head");
	public static final Block HAIL = hail("hail");
	public static final BlockEntityType<SirenBlockEntity> SIREN_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("siren"),
			FabricBlockEntityTypeBuilder.create(SirenBlockEntity::new, SIREN, SIREN_US, SIREN_PNEUMATIC).build());
	public static final Feature<NoneFeatureConfiguration> STORM_CELLAR = feature("storm_cellar", new StormCellarFeature(NoneFeatureConfiguration.CODEC)),
			HOUSE_SHELTER = feature("house_shelter", new HouseShelterFeature(NoneFeatureConfiguration.CODEC)),
			GARAGE_SHELTER = feature("garage_shelter", new GarageShelterFeature(NoneFeatureConfiguration.CODEC)),
			VILLAGE_SHELTER = feature("village_shelter", new VillageShelterFeature(NoneFeatureConfiguration.CODEC));
	public static final Item CANNED_FOOD = item("canned_food", new Item.Properties().food(new FoodProperties(6, 9.6f, false), Consumables.DEFAULT_FOOD)),
			EMERGENCY_RATION = item("emergency_ration", new Item.Properties().food(new FoodProperties(4, 4.8f, true), Consumables.DEFAULT_FOOD)),
			FIRST_AID_KIT = item("first_aid_kit", new Item.Properties().stacksTo(16), FirstAidKitItem::new),
			WEATHER_RADIO = item("weather_radio", new Item.Properties().stacksTo(1), WeatherRadioItem::new);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	private static SoundEvent sound(String name) {
		Identifier id = id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static Block siren(String name, SirenBlock.Kind kind, MapColor color) {
		return block(name, p -> new SirenBlock(kind, p), BlockBehaviour.Properties.of()
				.mapColor(color).strength(3f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
	}

	private static Block fixture(String name, ShelterFixtureBlock.Fixture fixture, MapColor color, SoundType sound) {
		return block(name, p -> new ShelterFixtureBlock(p, fixture), BlockBehaviour.Properties.of()
				.mapColor(color).strength(2f, 6f).sound(sound).requiresCorrectToolForDrops().noOcclusion());
	}

	private static Feature<NoneFeatureConfiguration> feature(String name, Feature<NoneFeatureConfiguration> feature) {
		return Registry.register(BuiltInRegistries.FEATURE, id(name), feature);
	}

	@SafeVarargs
	private static void shelter(String name, ResourceKey<Biome>... biomes) {
		shelter(name, BiomeSelectors.includeByKey(biomes));
	}

	private static void shelter(String name, Predicate<BiomeSelectionContext> biomes) {
		BiomeModifications.addFeature(biomes, GenerationStep.Decoration.SURFACE_STRUCTURES, ResourceKey.create(Registries.PLACED_FEATURE, id(name)));
	}

	private static Item item(String name, Item.Properties props) {
		return item(name, props, Item::new);
	}

	private static Item item(String name, Item.Properties props, Function<Item.Properties, Item> factory) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
	}

	private static Block head(String name) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new Block(BlockBehaviour.Properties.of().setId(key).noOcclusion().noLootTable()));
	}

	private static Block hail(String name) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new HailBlock(BlockBehaviour.Properties.of().setId(key).mapColor(MapColor.SNOW)
				.strength(0.1f).sound(SoundType.SNOW).replaceable().noCollision().randomTicks().pushReaction(PushReaction.DESTROY)));
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
		return block;
	}

	@Override
	public void onInitialize() {
		Config.init(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
		PayloadTypeRegistry.playS2C().register(WeatherSyncPayload.TYPE, WeatherSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(RadarPayload.TYPE, RadarPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CloudPayload.TYPE, CloudPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(StormPayload.TYPE, StormPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(de.keckskruemmel.atmos.net.NetherPayload.TYPE, de.keckskruemmel.atmos.net.NetherPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RadarRequestPayload.TYPE, RadarRequestPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SettingsChangePayload.TYPE, SettingsChangePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SettingsChangePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			WeatherState st = WeatherState.get(context.server().overworld());
			boolean editable = context.server().isSingleplayerOwner(player.nameAndId())
					|| Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack());
			if (editable && payload.index() >= 0 && payload.index() < Setting.values().length) {
				st.set(Setting.values()[payload.index()], payload.value());
			}
			ServerPlayNetworking.send(player, new SettingsPayload(st.settings.clone(), editable, payload.index() < 0));
		});

		ServerPlayNetworking.registerGlobalReceiver(RadarRequestPayload.TYPE, (payload, context) -> {
			var player = context.player();
			int tick = context.server().getTickCount();
			Integer last = RADAR_LAST.put(player.getUUID(), tick);
			if (last != null && tick - last < RADAR_GAP) {
				RADAR_LAST.put(player.getUUID(), last);
				return;
			}
			int scale = Math.max(4, Math.min(64, payload.scale()));
			ServerLevel level = (ServerLevel) player.level();
			boolean near = player.blockPosition().distSqr(payload.pos()) < 100;
			if (near && level.dimension() == Level.OVERWORLD && level.getBlockState(payload.pos()).is(RADAR)) {
				ServerPlayNetworking.send(player, WeatherManager.radar(level, payload.pos(), scale, false, payload.map()));
			}
		});

		shelter("storm_cellar", Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW, Biomes.SAVANNA);
		shelter("garage_shelter", Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.SAVANNA);
		shelter("house_shelter", Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST, Biomes.TAIGA, Biomes.SNOWY_TAIGA, Biomes.SNOWY_PLAINS);
		shelter("village_shelter", BiomeSelectors.foundInOverworld());
		PointOfInterestHelper.register(ShelterAlarm.POI_ID, 0, 1, SHELTER_SIGN);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> RADAR_LAST.remove(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(WeatherManager::tick);
		ServerTickEvents.END_SERVER_TICK.register(de.keckskruemmel.atmos.sim.NetherWeather::tick);
		ServerTickEvents.END_WORLD_TICK.register(ShelterAlarm::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(de.keckskruemmel.atmos.sim.NetherWeather::stopping);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ShelterAlarm.clear();
			de.keckskruemmel.atmos.sim.HurricaneEffects.clear();
			Config.close();
			de.keckskruemmel.atmos.sim.NetherWeather.clear();
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, env) -> AtmosCommand.register(dispatcher));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
			entries.accept(CANNED_FOOD);
			entries.accept(EMERGENCY_RATION);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(FIRST_AID_KIT);
			entries.accept(WEATHER_RADIO);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> {
			entries.accept(BUNKER_CONCRETE);
			entries.accept(BUNKER_PAINT);
			entries.accept(BUNKER_FLOOR);
			entries.accept(BUNKER_HAZARD);
			entries.accept(BLAST_DOOR);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
			entries.accept(STEEL_SHELF);
			entries.accept(WATER_CANISTER);
			entries.accept(VENTILATION_UNIT);
			entries.accept(BUNKER_LAMP);
			entries.accept(EXIT_SIGN);
			entries.accept(FIRST_AID_CABINET);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(entries -> {
			entries.accept(SIREN);
			entries.accept(SIREN_US);
			entries.accept(SIREN_PNEUMATIC);
			entries.accept(RADAR);
			entries.accept(SHELTER_SIGN);
		});
	}
}
