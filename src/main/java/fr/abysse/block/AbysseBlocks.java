package fr.abysse.block;

import fr.abysse.Abysse;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks of the mod (layer decoration and route mechanics). */
public final class AbysseBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Abysse.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Abysse.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Abysse.MOD_ID);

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

    /** Invisible source of spray and mist at the foot of the waterfalls of layer 1 (generation only, no item). */
    public static final DeferredBlock<WaterfallSprayBlock> WATERFALL_SPRAY = BLOCKS.registerBlock("waterfall_spray",
            WaterfallSprayBlock::new,
            p -> p.noCollision().noOcclusion().noLootTable().replaceable().strength(-1.0F, 3600000.0F)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.POPPED).isValidSpawn((state, level, pos, type) -> false));

    /** Plank of a bridge of layer 2 that gives way a moment after being stepped on. */
    public static final DeferredBlock<CrumblingBlock> ROTTEN_PLANKS = BLOCKS.registerBlock("rotten_planks",
            p -> new CrumblingBlock(p, 20, 1200, SoundEvents.WOOD_BREAK),
            p -> p.mapColor(MapColor.TERRACOTTA_BROWN).strength(0.6F).sound(SoundType.WOOD).ignitedByLava()
                    .noOcclusion().isValidSpawn((state, level, pos, type) -> false)
                    .isSuffocating(AbysseBlocks::solidUnlessBroken).isViewBlocking((state, level, pos, box) -> solidUnlessBroken(state, level, pos)));
    /** Cap of a giant mushroom of layer 4 that crumbles under the feet. */
    public static final DeferredBlock<CrumblingBlock> FRAGILE_CAP = BLOCKS.registerBlock("fragile_cap",
            p -> new CrumblingBlock(p, 30, 1200, SoundEvents.MUD_BREAK),
            p -> p.mapColor(MapColor.TERRACOTTA_WHITE).strength(0.2F).sound(SoundType.WOOD)
                    .noOcclusion().isValidSpawn((state, level, pos, type) -> false)
                    .isSuffocating(AbysseBlocks::solidUnlessBroken).isViewBlocking((state, level, pos, box) -> solidUnlessBroken(state, level, pos)));
    /** Springy cap of a giant mushroom of layer 4. */
    public static final DeferredBlock<BouncyCapBlock> BOUNCY_CAP = BLOCKS.registerBlock("bouncy_cap",
            BouncyCapBlock::new,
            p -> p.mapColor(MapColor.COLOR_PINK).strength(0.2F).sound(SoundType.SLIME_BLOCK));
    /** Torch burnt out long ago (Great Fault). */
    public static final DeferredBlock<BurntTorchBlock> BURNT_TORCH = BLOCKS.registerBlock("burnt_torch",
            BurntTorchBlock::new,
            p -> p.noCollision().instabreak().sound(SoundType.WOOD).pushReaction(net.minecraft.world.level.material.PushReaction.POPPED));

    /** Rope hanging down a cliff (fixed ropes of layer 1, rappel ropes of the players): climbed like a ladder. */
    public static final DeferredBlock<ClimbingRopeBlock> CLIMBING_ROPE = BLOCKS.registerBlock("climbing_rope",
            ClimbingRopeBlock::new,
            p -> p.mapColor(MapColor.WOOD).noCollision().noOcclusion().strength(0.4F).sound(SoundType.WOOL).noLootTable()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.POPPED));

    /** Silk woven by the Silkfangs (layer 1): holds like a cobweb, rots after half a minute. */
    public static final DeferredBlock<SilkBlock> SILK = BLOCKS.registerBlock("silk",
            SilkBlock::new,
            p -> p.mapColor(MapColor.WOOL).sound(SoundType.COBWEB).forceSolidOn().noCollision().strength(1.0F).noLootTable()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.POPPED));

    /** The purple beacon on the elevator house of the Ido Front (placed by the generator only, unbreakable). */
    public static final DeferredBlock<FrontBeaconBlock> FRONT_BEACON = BLOCKS.registerBlock("front_beacon",
            FrontBeaconBlock::new,
            p -> p.mapColor(MapColor.COLOR_PURPLE).strength(-1.0F, 3600000.0F).noLootTable().noOcclusion()
                    .lightLevel(state -> 15).sound(SoundType.GLASS).isValidSpawn((state, level, pos, type) -> false));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FrontBeaconBlockEntity>> FRONT_BEACON_ENTITY =
            BLOCK_ENTITIES.register("front_beacon", () -> new BlockEntityType<>(FrontBeaconBlockEntity::new, FRONT_BEACON.get()));

    public static final DeferredItem<BlockItem> ETERNAL_FLOWER_ITEM = ITEMS.registerSimpleBlockItem(ETERNAL_FLOWER);
    public static final DeferredItem<BlockItem> STEAM_VENT_ITEM = ITEMS.registerSimpleBlockItem(STEAM_VENT);
    public static final DeferredItem<BlockItem> ROTTEN_PLANKS_ITEM = ITEMS.registerSimpleBlockItem(ROTTEN_PLANKS);
    public static final DeferredItem<BlockItem> FRAGILE_CAP_ITEM = ITEMS.registerSimpleBlockItem(FRAGILE_CAP);
    public static final DeferredItem<BlockItem> BOUNCY_CAP_ITEM = ITEMS.registerSimpleBlockItem(BOUNCY_CAP);
    public static final DeferredItem<BlockItem> BURNT_TORCH_ITEM = ITEMS.registerSimpleBlockItem(BURNT_TORCH);
    public static final DeferredItem<BlockItem> CLIMBING_ROPE_ITEM = ITEMS.registerSimpleBlockItem(CLIMBING_ROPE);

    private AbysseBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
                event.accept(ETERNAL_FLOWER_ITEM);
                event.accept(STEAM_VENT_ITEM);
                event.accept(ROTTEN_PLANKS_ITEM);
                event.accept(FRAGILE_CAP_ITEM);
                event.accept(BOUNCY_CAP_ITEM);
                event.accept(BURNT_TORCH_ITEM);
                event.accept(CLIMBING_ROPE_ITEM);
            }
        });
    }

    /** A crumbling block only suffocates and hides what is behind it while it is there. */
    private static boolean solidUnlessBroken(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return !state.getValue(CrumblingBlock.BROKEN);
    }
}
