package fr.abysse.client;

import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.creature.AbyssCreature;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** Draws a creature of the Abyss with its own GeckoLib model, texture and animations (named after its id). */
public final class CreatureRenderer<T extends AbyssCreature, R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<T, R> {
    /** How far the model reaches beyond the hitbox (blocks), so a giant is not culled while part of it is in view. */
    private final double reach;

    public CreatureRenderer(EntityRendererProvider.Context context, String creature, float shadow, float scale) {
        super(context, new Model<>(creature));
        this.shadowRadius = shadow;
        this.reach = scale > 1.0F ? 20.0 * scale / 6.0 : 0.0;
        if (scale != 1.0F) {
            withScale(scale);
        }
    }

    @Override
    protected AABB getBoundingBoxForCulling(T entity, float partialTicks) {
        AABB box = super.getBoundingBoxForCulling(entity, partialTicks);
        return reach > 0.0 ? box.inflate(reach, reach / 2.0, reach) : box;
    }

    private static final class Model<T extends AbyssCreature> extends GeoModel<T> {
        private final Identifier model;
        private final Identifier texture;

        Model(String creature) {
            this.model = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "entity/creature/" + creature);
            this.texture = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "textures/entity/creature/" + creature + ".png");
        }

        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return model;
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return texture;
        }

        @Override
        public Identifier getAnimationResource(T creature) {
            return model;
        }
    }
}
