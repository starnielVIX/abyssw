package fr.abysse.block;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Block entity of the beacon of the Ido Front: one purple beam, drawn by the vanilla beacon renderer. */
public final class FrontBeaconBlockEntity extends BlockEntity implements BeaconBeamOwner {
    private static final List<Section> BEAM = List.of(new Section(DyeColor.PURPLE.getTextureDiffuseColor()));

    public FrontBeaconBlockEntity(BlockPos worldPosition, BlockState blockState) {
        super(AbysseBlocks.FRONT_BEACON_ENTITY.get(), worldPosition, blockState);
    }

    @Override
    public List<Section> getBeamSections() {
        return BEAM;
    }
}
