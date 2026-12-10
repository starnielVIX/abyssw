package fr.abysse.client;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.town.OrthCitizen;
import fr.abysse.town.OrthRole;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** Draws each citizen of Orth in the clothes of its trade (GeckoLib model, texture, animations). */
public final class OrthCitizenRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<OrthCitizen, R> {
    private static final DataTicket<OrthRole> ROLE = DataTicket.create("abysse_orth_role", OrthRole.class);

    public OrthCitizenRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.shadowRadius = 0.4F;
    }

    private static Identifier id(String folder, OrthRole role, String suffix) {
        return Identifier.fromNamespaceAndPath(Abysse.MOD_ID, folder + role.id() + suffix);
    }

    private static final class Model extends GeoModel<OrthCitizen> {
        private static OrthRole role(GeoRenderState state) {
            return state.getOrDefaultGeckolibData(ROLE, OrthRole.GUILD_MASTER);
        }

        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return id("entity/orth/", role(state), "");
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return id("textures/entity/orth/", role(state), ".png");
        }

        @Override
        public Identifier getAnimationResource(OrthCitizen citizen) {
            return id("entity/orth/", citizen.role(), "");
        }

        @Override
        public void addAdditionalStateData(OrthCitizen citizen, Object relatedObject, GeoRenderState state) {
            state.addGeckolibData(ROLE, citizen.role());
        }
    }
}
