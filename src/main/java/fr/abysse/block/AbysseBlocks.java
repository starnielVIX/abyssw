package fr.abysse.block;

import fr.abysse.Abysse;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks of the mod (layer decoration and route mechanics). */
public final class AbysseBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Abysse.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Abysse.MOD_ID);

    /** White flower of the Goblet of Giants that never wilts; it glows faintly. */
    public static final DeferredBlock<FlowerBlock> ETERNAL_FLOWER = BLOCKS.registerBlock("eternal_flower",
            p -> new FlowerBlock(MobEffects.REGENERATION, 4.0F, p),
            p -> p.mapColor(MapColor.SNOW).noCollision().instabreak().sound(SoundType.GRASS)
                    .offsetType(BlockBehaviour.OffsetType.XZ).lightLevel(state -> 5).pushReaction(net.minecraft.world.level.material.PushReaction.POPPED));
    /** Hot rock at the bottom of a giant cup: bubbles and steam. */
    public static final DeferredBlock<SteamVentBlock> STEAM_VENT = BLOCKS.registerBlock("steam_vent",
            SteamVentBlock::new,
            p -> p.mapColor(MapColor.TERRACOTTA_ORANGE).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(1.5F, 6.0F).lightLevel(state -> 3).sound(SoundType.BASALT));

    public static final DeferredItem<BlockItem> ETERNAL_FLOWER_ITEM = ITEMS.registerSimpleBlockItem(ETERNAL_FLOWER);
    public static final DeferredItem<BlockItem> STEAM_VENT_ITEM = ITEMS.registerSimpleBlockItem(STEAM_VENT);

    private AbysseBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
                event.accept(ETERNAL_FLOWER_ITEM);
                event.accept(STEAM_VENT_ITEM);
            }
        });
    }
}
