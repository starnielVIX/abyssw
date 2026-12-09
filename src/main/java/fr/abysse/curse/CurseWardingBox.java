package fr.abysse.curse;

import fr.abysse.item.AbysseItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The Curse-Warding Box protects its bearer from one ascent, then breaks. */
public final class CurseWardingBox {
    private CurseWardingBox() {
    }

    /** Breaks one box from the player's inventory; false if they carry none. */
    public static boolean consume(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(AbysseItems.CURSE_WARDING_BOX.get())) {
                stack.shrink(1);
                inventory.setChanged();
                return true;
            }
        }
        return false;
    }
}
