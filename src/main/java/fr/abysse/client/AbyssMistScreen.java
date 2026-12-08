package fr.abysse.client;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;

/**
 * Replaces the "loading terrain" screen when passing from one segment of the Abyss to the
 * next: a plain screen of the colour of the surrounding mist, without text, for the fraction of
 * a second the client needs to receive the chunks.
 */
public class AbyssMistScreen extends LevelLoadingScreen {
    public AbyssMistScreen(LevelLoadTracker loadTracker, LevelLoadingScreen.Reason reason) {
        super(loadTracker, reason);
    }

    /** Registers the screen for every pair of consecutive segments, both ways. */
    public static void register(RegisterDimensionTransitionScreenEvent event) {
        for (AbyssSegment segment = AbyssSegment.OVERWORLD; segment.below() != null; segment = segment.below()) {
            AbyssSegment below = segment.below();
            event.registerConditionalEffect(AbyssDimensions.key(below), AbyssDimensions.key(segment), AbyssMistScreen::new);
            event.registerConditionalEffect(AbyssDimensions.key(segment), AbyssDimensions.key(below), AbyssMistScreen::new);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        graphics.fill(0, 0, this.width, this.height, AbyssClientEffects.mistColor());
    }

    /** Nothing over the mist: the vanilla screen would draw its text and chunk map here. */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // Intentionally draws nothing: the background painted by extractBackground is the whole screen.
    }
}
