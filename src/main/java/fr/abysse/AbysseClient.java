package fr.abysse;

import fr.abysse.client.AbyssClientEffects;
import fr.abysse.client.AbyssCurseClient;
import fr.abysse.client.NarehateRenderer;
import fr.abysse.client.MillSailsRenderer;
import fr.abysse.client.OrthCitizenRenderer;
import fr.abysse.client.SeekerRenderer;
import fr.abysse.camp.Seekers;
import fr.abysse.client.TownsfolkRenderer;
import fr.abysse.town.Orth;
import fr.abysse.client.CreatureRenderer;
import fr.abysse.client.GearClient;
import fr.abysse.creature.AbyssCreatures;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import fr.abysse.village.NarehateCity;
import fr.abysse.config.AbysseClientConfig;
import fr.abysse.block.AbysseBlocks;
import fr.abysse.elevator.AbyssElevator;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.fml.config.ModConfig;
import fr.abysse.client.AbyssMistScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client-only entry point: never loaded on a dedicated server. */
@Mod(value = Abysse.MOD_ID, dist = Dist.CLIENT)
public final class AbysseClient {
    public AbysseClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(RegisterDimensionTransitionScreenEvent.class, AbyssMistScreen::register);
        AbyssClientEffects.register();
        container.registerConfig(ModConfig.Type.CLIENT, AbysseClientConfig.SPEC);
        AbyssCurseClient.register(modEventBus);
        GearClient.register(modEventBus);
        fr.abysse.client.ProbeClient.register(modEventBus);
        fr.abysse.client.AbyssClouds.register();
        fr.abysse.client.ForestSoundsClient.register();
        fr.abysse.client.FaultSoundsClient.register();
        fr.abysse.client.compat.DistantHorizonsCompat.register();
        // The cabin itself is invisible: its floor and glass are block displays riding it.
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerEntityRenderer(AbyssElevator.CABIN.get(), NoopRenderer::new));
        // The beacon of the Ido Front draws its beam like a vanilla beacon.
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerBlockEntityRenderer(AbysseBlocks.FRONT_BEACON_ENTITY.get(), context -> new BeaconRenderer<>()));
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerEntityRenderer(NarehateCity.DWELLER.get(), NarehateRenderer::new));
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> {
                    event.registerEntityRenderer(Orth.CITIZEN.get(), OrthCitizenRenderer::new);
                    event.registerEntityRenderer(Seekers.SEEKER.get(), SeekerRenderer::new);
                    event.registerEntityRenderer(Orth.TOWNSFOLK.get(), TownsfolkRenderer::new);
                    event.registerEntityRenderer(Orth.SAILS.get(), MillSailsRenderer::new);
                });
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
            event.registerEntityRenderer(AbyssCreatures.PROJECTILE.get(), ThrownItemRenderer::new);
            for (AbyssCreatures.Kind<?> kind : AbyssCreatures.all()) {
                registerCreature(event, kind);
            }
        });
    }

    private static <T extends fr.abysse.creature.AbyssCreature> void registerCreature(EntityRenderersEvent.RegisterRenderers event, AbyssCreatures.Kind<T> kind) {
        event.registerEntityRenderer(kind.holder().get(), context -> new CreatureRenderer<>(context, kind.name(), kind.shadow(), kind.scale()));
    }
}
