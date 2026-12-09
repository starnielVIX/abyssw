package fr.abysse.item;

import fr.abysse.Abysse;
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

    /** Relic: breaks instead of letting the curse strike, once. */
    public static final DeferredItem<Item> CURSE_WARDING_BOX = ITEMS.registerSimpleItem("curse_warding_box",
            properties -> properties.stacksTo(1).rarity(Rarity.RARE));

    private AbysseItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(CURSE_WARDING_BOX);
            }
        });
    }
}
