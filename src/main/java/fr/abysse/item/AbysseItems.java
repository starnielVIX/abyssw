package fr.abysse.item;

import fr.abysse.Abysse;
import fr.abysse.gear.ExplorerNotebookItem;
import fr.abysse.gear.GrapplingHookItem;
import fr.abysse.gear.RelicGrade;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Items of the mod. */
public final class AbysseItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Abysse.MOD_ID);

    /** Relic (second grade): breaks instead of letting the curse strike, once. */
    public static final DeferredItem<Item> CURSE_WARDING_BOX = ITEMS.registerSimpleItem("curse_warding_box",
            properties -> properties.stacksTo(1).rarity(Rarity.RARE));

    /**
     * White whistle: the mark of a diver allowed to take the elevator of the Ido Front down to
     * layer 6. Given by {@code /abysse whistle} until the guardian of layer 5 (phase 7) drops it.
     */
    public static final DeferredItem<Item> WHITE_WHISTLE = ITEMS.registerSimpleItem("white_whistle",
            properties -> properties.stacksTo(1).rarity(Rarity.EPIC).fireResistant());

    // ------------------------------------------------------------------ explorer's gear (phase 8)

    /** Depth meter: carried, it shows the depth, the layer and the ascent (red once the curse is near). */
    public static final DeferredItem<Item> DEPTH_METER = ITEMS.registerSimpleItem("depth_meter",
            properties -> properties.stacksTo(1));

    /** Headlamp: worn on the head, it lights the way (a light that follows the head). */
    public static final DeferredItem<Item> HEADLAMP = ITEMS.registerSimpleItem("headlamp",
            properties -> properties.stacksTo(1).equippable(EquipmentSlot.HEAD));

    /** Ice pick: digs like an iron pickaxe; held against a wall, it climbs (jump), holds (crouch) or slides down. */
    public static final DeferredItem<Item> ICE_PICK = ITEMS.registerSimpleItem("ice_pick",
            properties -> properties.pickaxe(ToolMaterial.IRON, 1.0F, -2.8F));

    /** Grappling hook and 32 blocks of rope. */
    public static final DeferredItem<GrapplingHookItem> GRAPPLING_HOOK = ITEMS.registerItem("grappling_hook", GrapplingHookItem::new,
            properties -> properties.durability(160));

    /** Explorer's notebook: fills with every creature met and every relic found. */
    public static final DeferredItem<ExplorerNotebookItem> EXPLORER_NOTEBOOK = ITEMS.registerItem("explorer_notebook", ExplorerNotebookItem::new,
            properties -> properties.stacksTo(1));

    /** Rappel rope sold in Orth: unrolls 32 blocks of climbing rope, pulled back up with an empty hand. */
    public static final DeferredItem<RappelRopeItem> RAPPEL_ROPE = ITEMS.registerItem("rappel_rope", RappelRopeItem::new,
            properties -> properties.stacksTo(16));

    /** Relic probe (step 5): finds the relic caches of layer 1; wears with use, mended with iron on an anvil. */
    public static final DeferredItem<RelicProbeItem> RELIC_PROBE = ITEMS.registerItem("relic_probe", RelicProbeItem::new,
            properties -> properties.durability(96).repairable(net.minecraft.world.item.Items.IRON_INGOT));

    private AbysseItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        RelicGrade.relic(CURSE_WARDING_BOX, RelicGrade.SECOND);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(CURSE_WARDING_BOX);
                event.accept(WHITE_WHISTLE);
                event.accept(DEPTH_METER);
                event.accept(HEADLAMP);
                event.accept(ICE_PICK);
                event.accept(GRAPPLING_HOOK);
                event.accept(EXPLORER_NOTEBOOK);
                event.accept(RAPPEL_ROPE);
                event.accept(RELIC_PROBE);
            }
        });
        modEventBus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class,
                event -> event.registrar("1").playToClient(ProbePing.TYPE, ProbePing.CODEC));
    }
}
