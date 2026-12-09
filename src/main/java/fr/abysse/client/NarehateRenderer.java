package fr.abysse.client;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.village.NarehateDweller;
import fr.abysse.worldgen.shape.NarehateRole;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** Draws each dweller of the living city with the body of its role (GeckoLib model, texture, animations). */
public final class NarehateRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<NarehateDweller, R> {
    private static final DataTicket<NarehateRole> ROLE = DataTicket.create("abysse_narehate_role", NarehateRole.class);

    public NarehateRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.shadowRadius = 0.45F;
    }

    private static Identifier id(String folder, NarehateRole role, String suffix) {
        return Identifier.fromNamespaceAndPath(Abysse.MOD_ID, folder + role.id() + suffix);
    }

    private static final class Model extends GeoModel<NarehateDweller> {
        private static NarehateRole role(GeoRenderState state) {
            return state.getOrDefaultGeckolibData(ROLE, NarehateRole.PELL);
        }

        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return id("entity/narehate/", role(state), "");
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return id("textures/entity/narehate/", role(state), ".png");
        }

        @Override
        public Identifier getAnimationResource(NarehateDweller dweller) {
            return id("entity/narehate/", dweller.role(), "");
        }

        @Override
        public void addAdditionalStateData(NarehateDweller dweller, Object relatedObject, GeoRenderState state) {
            state.addGeckolibData(ROLE, dweller.role());
        }
    }
}
