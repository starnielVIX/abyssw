package fr.abysse.item;

import fr.abysse.Abysse;
import fr.abysse.creature.AbyssCreatures;
import fr.abysse.town.Orth;
import fr.abysse.town.OrthRole;
import fr.abysse.camp.SeekerRole;
import fr.abysse.camp.Seekers;
import fr.abysse.village.NarehateCity;
import fr.abysse.worldgen.shape.NarehateRole;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.TypedEntityData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.Nullable;

/**
 * The creative tab « Abysse »: every item of the mod, then a spawn egg for every creature and
 * boss, every dweller of « le Fanal », every citizen of Orth and every Seeker of the camp.
 */
public final class AbysseTab {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Abysse.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Abysse.MOD_ID);

    /** Spawn eggs, in the order of the tab. */
    public static final List<DeferredItem<SpawnEggItem>> EGGS = new ArrayList<>();

    static {
        for (AbyssCreatures.Kind<?> kind : AbyssCreatures.all()) {
            if (kind.name().equals(AbyssCreatures.ABYSS_NODE.getId().getPath())) {
                // A node lives only beside its Heart and fades at once without it.
                continue;
            }
            EGGS.add(egg(kind.name(), kind.holder()::get, null, null));
        }
        for (NarehateRole role : NarehateRole.values()) {
            EGGS.add(egg("narehate_" + role.id(), NarehateCity.DWELLER::get, role.ordinal(), "entity.abysse.narehate." + role.id()));
        }
        for (OrthRole role : OrthRole.values()) {
            EGGS.add(egg("orth_" + role.id(), Orth.CITIZEN::get, role.ordinal(), "entity.abysse.orth." + role.id()));
        }
        for (SeekerRole role : SeekerRole.values()) {
            EGGS.add(egg("seekers_" + role.id(), Seekers.SEEKER::get, role.ordinal(), "entity.abysse.seekers." + role.id()));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("abysse", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.abysse"))
            .icon(() -> new ItemStack(AbysseItems.WHITE_WHISTLE.get()))
            .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
            .displayItems((parameters, output) -> {
                List<Item> eggs = EGGS.stream().map(egg -> (Item) egg.get()).toList();
                for (Item item : BuiltInRegistries.ITEM) {
                    if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Abysse.MOD_ID) && !eggs.contains(item)) {
                        output.accept(item);
                    }
                }
                eggs.forEach(output::accept);
            })
            .build());

    private AbysseTab() {
    }

    /**
     * A spawn egg named {@code <name>_spawn_egg}. With a role, the egg writes it into the new
     * entity (and the name of that dweller or citizen), merged into its saved data.
     */
    private static DeferredItem<SpawnEggItem> egg(String name, Supplier<? extends EntityType<?>> type, @Nullable Integer role, @Nullable String nameKey) {
        return ITEMS.registerItem(name + "_spawn_egg", SpawnEggItem::new, () -> {
            Item.Properties properties = new Item.Properties().spawnEgg(type.get());
            if (role != null) {
                CompoundTag data = new CompoundTag();
                data.putInt("role", role);
                CompoundTag customName = new CompoundTag();
                customName.putString("translate", nameKey);
                data.put("CustomName", customName);
                properties.component(DataComponents.ENTITY_DATA, TypedEntityData.<EntityType<?>>of(type.get(), data));
            }
            return properties;
        });
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        TABS.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                EGGS.forEach(event::accept);
            }
        });
    }
}
