package fr.abysse.client;

import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import fr.abysse.Abysse;
import fr.abysse.creature.AbyssCreature;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** Draws a creature of the Abyss with its own GeckoLib model, texture and animations (named after its id). */
public final class CreatureRenderer<T extends AbyssCreature, R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<T, R> {
    public CreatureRenderer(EntityRendererProvider.Context context, String creature, float shadow) {
        super(context, new Model<>(creature));
        this.shadowRadius = shadow;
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
