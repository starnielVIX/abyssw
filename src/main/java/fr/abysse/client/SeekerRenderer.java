package fr.abysse.client;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.camp.Seeker;
import fr.abysse.camp.SeekerRole;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** Draws each Seeker of the camp in the clothes of its role (GeckoLib model, texture, animations). */
public final class SeekerRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<Seeker, R> {
    private static final DataTicket<SeekerRole> ROLE = DataTicket.create("abysse_seeker_role", SeekerRole.class);

    public SeekerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.shadowRadius = 0.4F;
    }

    private static Identifier id(String folder, SeekerRole role, String suffix) {
        return Identifier.fromNamespaceAndPath(Abysse.MOD_ID, folder + role.id() + suffix);
    }

    private static final class Model extends GeoModel<Seeker> {
        private static SeekerRole role(GeoRenderState state) {
            return state.getOrDefaultGeckolibData(ROLE, SeekerRole.CHIEF);
        }

        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return id("entity/seekers/", role(state), "");
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return id("textures/entity/seekers/", role(state), ".png");
        }

        @Override
        public Identifier getAnimationResource(Seeker citizen) {
            return id("entity/seekers/", citizen.role(), "");
        }

        @Override
        public void addAdditionalStateData(Seeker citizen, Object relatedObject, GeoRenderState state) {
            state.addGeckolibData(ROLE, citizen.role());
        }
    }
}
