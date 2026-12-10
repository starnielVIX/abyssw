package fr.abysse.client;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.town.Townsfolk;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** Draws an inhabitant of the decorative quarters in the clothes of its quarter. */
public final class TownsfolkRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<Townsfolk, R> {
    private static final DataTicket<String> LOOK = DataTicket.create("abysse_townsfolk_look", String.class);

    public TownsfolkRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.shadowRadius = 0.4F;
    }

    private static Identifier id(String folder, String look, String suffix) {
        return Identifier.fromNamespaceAndPath(Abysse.MOD_ID, folder + look + suffix);
    }

    private static final class Model extends GeoModel<Townsfolk> {
        private static String look(GeoRenderState state) {
            return state.getOrDefaultGeckolibData(LOOK, "faubourg_0");
        }

        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return id("entity/townsfolk/", look(state), "");
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return id("textures/entity/townsfolk/", look(state), ".png");
        }

        @Override
        public Identifier getAnimationResource(Townsfolk folk) {
            return id("entity/townsfolk/", folk.name(), "");
        }

        @Override
        public void addAdditionalStateData(Townsfolk folk, Object relatedObject, GeoRenderState state) {
            state.addGeckolibData(LOOK, folk.name());
        }
    }
}
