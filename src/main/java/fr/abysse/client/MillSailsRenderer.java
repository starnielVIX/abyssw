package fr.abysse.client;

import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.town.MillSails;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** Draws the turning sails of a windmill; culled with the whole sweep of the arms, not the small hub. */
public final class MillSailsRenderer<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<MillSails, R> {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "entity/mill_sails");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "textures/entity/mill_sails.png");

    public MillSailsRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.shadowRadius = 0.0F;
    }

    @Override
    protected AABB getBoundingBoxForCulling(MillSails sails, float partialTicks) {
        return super.getBoundingBoxForCulling(sails, partialTicks).inflate(8.0);
    }

    private static final class Model extends GeoModel<MillSails> {
        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return MODEL;
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return TEXTURE;
        }

        @Override
        public Identifier getAnimationResource(MillSails sails) {
            return MODEL;
        }
    }
}
