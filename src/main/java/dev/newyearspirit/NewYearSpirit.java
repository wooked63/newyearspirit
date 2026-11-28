package dev.newyearspirit;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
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
    private static final MapColor[] MAP_COLORS = {MapColor.RED, MapColor.GREEN, MapColor.BLUE};

    public static final Block[] GIFT_BLOCKS = new Block[3];
    public static final Item[] GIFT_ITEMS = new Item[3];
    public static Item SNOW_CANNON;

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
                            .mapColor(MAP_COLORS[i])
                            .strength(0.6f)
                            .sounds(BlockSoundGroup.WOOL)
                            .luminance(state -> 4)
                            .nonOpaque()));
            GIFT_ITEMS[i] = Registry.register(Registries.ITEM, id,
                    new BlockItem(GIFT_BLOCKS[i], new Item.Settings()));
        }

        // --- Снежная пушка ---
        SNOW_CANNON = Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "snow_cannon"),
                new SnowCannonItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));

        // --- Вкладка в креативе ---
        Registry.register(Registries.ITEM_GROUP, Identifier.of(MOD_ID, "main"),
                FabricItemGroup.builder()
                        .icon(() -> new ItemStack(GIFT_ITEMS[0]))
                        .displayName(Text.translatable("itemGroup." + MOD_ID + ".main"))
                        .entries((context, entries) -> {
                            for (Item gift : GIFT_ITEMS) entries.add(gift);
                            entries.add(SNOW_CANNON);
                        })
                        .build());

        Countdown.init();
        LOGGER.info("New Year Spirit loaded. Timezone: {}", Config.zone);
    }
}
