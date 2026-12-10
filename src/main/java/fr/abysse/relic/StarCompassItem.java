package fr.abysse.relic;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import org.jspecify.annotations.Nullable;

/**
 * Star Compass (second grade): its needle always points to the bottom of the Abyss, that is to the
 * axis of the shaft, wherever the bearer stands in the overworld or the segments. Elsewhere (nether,
 * end, a world without the Abyss) it spins. The target is a lodestone target the server keeps on the
 * stack (not tracked, so no lodestone is needed); the model turns the needle like a compass.
 */
public class StarCompassItem extends Item {
    public StarCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (level.getGameTime() % 20 != 0) {
            return;
        }
        AbyssWorld world = AbyssZone.world(level.getServer());
        boolean abyss = world != null && AbyssDimensions.segmentOf(level.dimension()) != null;
        LodestoneTracker current = stack.get(DataComponents.LODESTONE_TRACKER);
        if (!abyss) {
            if (current != null) {
                stack.remove(DataComponents.LODESTONE_TRACKER);
            }
            return;
        }
        GlobalPos bottom = GlobalPos.of(level.dimension(),
                new BlockPos(world.location().centerX(), level.getMinY(), world.location().centerZ()));
        if (current == null || !current.target().equals(Optional.of(bottom))) {
            stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(bottom), false));
        }
    }
}
