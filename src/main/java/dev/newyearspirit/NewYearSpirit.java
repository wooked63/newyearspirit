package dev.newyearspirit;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.SpawnEggItem;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ThreadLocalRandom;

public class NewYearSpirit implements ModInitializer {
    public static final String MOD_ID = "newyearspirit";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final String[] GIFT_COLORS = {"red", "green", "blue"};
    private static final MapColor[] GIFT_MAP_COLORS = {MapColor.RED, MapColor.GREEN, MapColor.BLUE};
    public static final Block[] GIFT_BLOCKS = new Block[3];
    public static final Item[] GIFT_ITEMS = new Item[3];

    public static final String[] ORNAMENT_COLORS = {"red", "gold", "blue"};
    private static final MapColor[] ORNAMENT_MAP_COLORS = {MapColor.RED, MapColor.GOLD, MapColor.BLUE};
    public static final Block[] ORNAMENT_BLOCKS = new Block[3];
    public static final Item[] ORNAMENT_ITEMS = new Item[3];

    public static Block STAR_BLOCK;
    public static Item STAR_ITEM;
    public static Item SNOW_CANNON;
    public static Item CANDY_CANE;
    public static Item GRINCH_EGG;
    public static EntityType<GrinchEntity> GRINCH;

    public static Block randomGiftBlock() {
        return GIFT_BLOCKS[ThreadLocalRandom.current().nextInt(GIFT_BLOCKS.length)];
    }

    public static Item randomGiftItem() {
        return GIFT_ITEMS[ThreadLocalRandom.current().nextInt(GIFT_ITEMS.length)];
    }

    @Override
    public void onInitialize() {
        Config.load();

        // --- Подарки трёх цветов ---
        for (int i = 0; i < GIFT_COLORS.length; i++) {
            Identifier id = Identifier.of(MOD_ID, "gift_" + GIFT_COLORS[i]);
            GIFT_BLOCKS[i] = Registry.register(Registries.BLOCK, id,
                    new GiftBlock(AbstractBlock.Settings.create()
                            .mapColor(GIFT_MAP_COLORS[i])
                            .strength(0.6f)
                            .sounds(BlockSoundGroup.WOOL)
                            .luminance(state -> 4)
                            .nonOpaque()));
            GIFT_ITEMS[i] = Registry.register(Registries.ITEM, id,
                    new BlockItem(GIFT_BLOCKS[i], new Item.Settings()));
        }

        // --- Ёлочные игрушки трёх цветов ---
        for (int i = 0; i < ORNAMENT_COLORS.length; i++) {
            Identifier id = Identifier.of(MOD_ID, "ornament_" + ORNAMENT_COLORS[i]);
            ORNAMENT_BLOCKS[i] = Registry.register(Registries.BLOCK, id,
                    new OrnamentBlock(AbstractBlock.Settings.create()
                            .mapColor(ORNAMENT_MAP_COLORS[i])
                            .strength(0.1f)
                            .sounds(BlockSoundGroup.GLASS)
                            .luminance(state -> 6)
                            .noCollision()
                            .nonOpaque()));
            ORNAMENT_ITEMS[i] = Registry.register(Registries.ITEM, id,
                    new BlockItem(ORNAMENT_BLOCKS[i], new Item.Settings()));
        }

        // --- Звезда ёлки ---
        Identifier starId = Identifier.of(MOD_ID, "tree_star");
        STAR_BLOCK = Registry.register(Registries.BLOCK, starId,
                new StarBlock(AbstractBlock.Settings.create()
                        .mapColor(MapColor.GOLD)
                        .strength(1.0f)
                        .sounds(BlockSoundGroup.AMETHYST_BLOCK)
                        .luminance(state -> 7 + state.get(StarBlock.LEVEL) * 2)
                        .nonOpaque()));
        STAR_ITEM = Registry.register(Registries.ITEM, starId,
                new BlockItem(STAR_BLOCK, new Item.Settings().rarity(Rarity.UNCOMMON)));

        // --- Снежная пушка ---
        SNOW_CANNON = Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "snow_cannon"),
                new SnowCannonItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));

        // --- Леденцовая трость ---
        CANDY_CANE = Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "candy_cane"),
                new CandyCaneItem(new Item.Settings().rarity(Rarity.UNCOMMON)));

        // --- Гринч ---
        GRINCH = Registry.register(Registries.ENTITY_TYPE, Identifier.of(MOD_ID, "grinch"),
                EntityType.Builder.create(GrinchEntity::new, SpawnGroup.MONSTER)
                        .dimensions(0.8f, 2.4f)
                        .maxTrackingRange(10)
                        .build("grinch"));
        FabricDefaultAttributeRegistry.register(GRINCH, GrinchEntity.createGrinchAttributes());
        GRINCH_EGG = Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "grinch_spawn_egg"),
                new SpawnEggItem(GRINCH, 0x4CAF50, 0xD32F2F, new Item.Settings()));

        // --- Вкладка в креативе ---
        Registry.register(Registries.ITEM_GROUP, Identifier.of(MOD_ID, "main"),
                FabricItemGroup.builder()
                        .icon(() -> new ItemStack(STAR_ITEM))
                        .displayName(Text.translatable("itemGroup." + MOD_ID + ".main"))
                        .entries((context, entries) -> {
                            entries.add(STAR_ITEM);
                            for (Item ornament : ORNAMENT_ITEMS) entries.add(ornament);
                            for (Item gift : GIFT_ITEMS) entries.add(gift);
                            entries.add(SNOW_CANNON);
                            entries.add(CANDY_CANE);
                            entries.add(GRINCH_EGG);
                        })
                        .build());

        Countdown.init();
        LOGGER.info("New Year Spirit loaded. Timezone: {}", Config.zone);
    }
}
