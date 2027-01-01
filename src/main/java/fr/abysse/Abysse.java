package fr.abysse;

import com.mojang.logging.LogUtils;
import fr.abysse.block.AbysseBlocks;
import fr.abysse.command.AbysseCommands;
import fr.abysse.config.AbysseConfig;
import fr.abysse.creature.AbyssCreatures;
import fr.abysse.curse.AbyssCurse;
import fr.abysse.descent.AbyssCamps;
import fr.abysse.descent.AbyssFlight;
import fr.abysse.descent.AbyssShaft;
import fr.abysse.descent.SeaRules;
import fr.abysse.elevator.AbyssElevator;
import fr.abysse.gear.ExplorerGear;
import fr.abysse.guild.Guild;
import fr.abysse.item.AbysseItems;
import fr.abysse.item.AbysseTab;
import fr.abysse.layer.LayerSounds;
import fr.abysse.layer.LayerTitles;
import fr.abysse.relic.Relics;
import fr.abysse.town.Orth;
import fr.abysse.town.OrthTalk;
import fr.abysse.camp.SeekerTalk;
import fr.abysse.camp.Seekers;
import fr.abysse.transition.AbyssForceField;
import fr.abysse.transition.AbyssTransitions;
import fr.abysse.village.NarehateCity;
import fr.abysse.village.NarehateTalk;
import fr.abysse.worldgen.AbysseWorldgen;
import fr.abysse.worldgen.WorldIcon;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;

/** Common entry point of the Abyss mod. Every registry is wired from here. */
@Mod(Abysse.MOD_ID)
public final class Abysse {
    public static final String MOD_ID = "abysse";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Abysse(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.STARTUP, AbysseConfig.SPEC);
        AbysseWorldgen.register(modEventBus);
        WorldIcon.register();
        AbyssTransitions.register(modEventBus);
        AbyssForceField.register();
        AbyssFlight.register();
        AbyssShaft.register();
        SeaRules.register();
        fr.abysse.descent.FaultRock.register(modEventBus);
        fr.abysse.descent.FaultCrawl.register();
        fr.abysse.transition.SegmentViewDistance.register();
        AbyssCamps.register();
        AbysseBlocks.register(modEventBus);
        AbysseItems.register(modEventBus);
        ExplorerGear.register(modEventBus);
        Relics.register(modEventBus);
        Guild.register(modEventBus);
        AbyssElevator.register(modEventBus);
        AbyssCurse.register(modEventBus);
        LayerSounds.register(modEventBus);
        LayerTitles.register(modEventBus);
        fr.abysse.layer.AbyssCentre.register(modEventBus);
        NarehateCity.register(modEventBus);
        Orth.register(modEventBus);
        Seekers.register(modEventBus);
        AbyssCreatures.register(modEventBus);
        AbysseTab.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> {
            AbysseCommands.register(event.getDispatcher());
            NarehateTalk.register(event.getDispatcher());
            OrthTalk.register(event.getDispatcher());
            SeekerTalk.register(event.getDispatcher());
        });
    }
}
