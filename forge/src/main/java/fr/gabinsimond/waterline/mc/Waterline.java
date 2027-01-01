package fr.gabinsimond.waterline.mc;

import com.mojang.logging.LogUtils;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.client.ClientSettings;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.guide.WelcomeSettings;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.hands.HandsRegistry;
import fr.gabinsimond.waterline.mc.hands.HandsSettings;
import fr.gabinsimond.waterline.mc.isle.ConquestSettings;
import fr.gabinsimond.waterline.mc.isle.IsleRegistry;
import fr.gabinsimond.waterline.mc.isle.IsleReport;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.lookout.LightKit;
import fr.gabinsimond.waterline.mc.lookout.LightSettings;
import fr.gabinsimond.waterline.mc.market.MarketKit;
import fr.gabinsimond.waterline.mc.market.MarketSettings;
import fr.gabinsimond.waterline.mc.mooring.EbbAttachment;
import fr.gabinsimond.waterline.mc.mooring.MooringRegistry;
import fr.gabinsimond.waterline.mc.mooring.MooringSettings;
import fr.gabinsimond.waterline.mc.nature.NatureRegistry;
import fr.gabinsimond.waterline.mc.nature.NatureSettings;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.pet.PetRegistry;
import fr.gabinsimond.waterline.mc.pet.PetReport;
import fr.gabinsimond.waterline.mc.pet.PetSettings;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.quest.QuestRegistry;
import fr.gabinsimond.waterline.mc.repute.ReputeReport;
import fr.gabinsimond.waterline.mc.repute.ReputeSettings;
import fr.gabinsimond.waterline.mc.rig.KeelAttachment;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import fr.gabinsimond.waterline.mc.sea.SeaSettings;
import fr.gabinsimond.waterline.mc.sea.TrafficSettings;
import fr.gabinsimond.waterline.mc.season.RankReport;
import fr.gabinsimond.waterline.mc.season.SeasonRegistry;
import fr.gabinsimond.waterline.mc.season.SeasonSettings;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import fr.gabinsimond.waterline.mc.ship.ShipSettings;
import fr.gabinsimond.waterline.mc.shipyard.ShipyardSettings;
import fr.gabinsimond.waterline.mc.stow.StowRegistry;
import fr.gabinsimond.waterline.mc.stow.StowSettings;
import fr.gabinsimond.waterline.mc.tally.Tallies;
import fr.gabinsimond.waterline.mc.tavern.TavernSettings;
import fr.gabinsimond.waterline.mc.trade.TradeSettings;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;

/** Point d'entrée du mod. Tout le branchement réel arrive aux tâches suivantes. */
@Mod(Waterline.MOD_ID)
public final class Waterline {

    public static final String MOD_ID = "waterline";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Waterline() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        WaterlineFluids.register(bus);
        PortRegistry.register(bus);
        GunneryRegistry.register(bus);
        IsleRegistry.register();
        MarketKit.register();
        LightKit.register();
        SeaRegistry.register(bus);
        FolkRegistry.register(bus);
        QuestRegistry.register(bus);
        HandsRegistry.register(bus);
        MooringRegistry.register(bus);
        SeasonRegistry.register(bus);
        NatureRegistry.register(bus);
        TrinketRegistry.register(bus);
        StowRegistry.register(bus);
        PetRegistry.register(bus);
        WaterlineBlocks.register(bus);
        ArchipelWorld.register(bus);
        WaterlineNetwork.register();
        // COMMON et non SERVER : Forge envoie la configuration SERVER à chaque joueur, clé comprise.
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, HarbourLink.CONFIG);
        CrewReport.register();
        IsleReport.register();
        RankReport.register();
        Tallies.register();
        ReputeReport.register();
        PetReport.register();
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ConquestSettings.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SeaSettings.SPEC, "waterline-mer.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, TrafficSettings.SPEC, "waterline-trafic.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, TradeSettings.SPEC, "waterline-commerce.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, WelcomeSettings.SPEC, "waterline-accueil.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SeasonSettings.SPEC, "waterline-rang.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ReputeSettings.SPEC, "waterline-reputation.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, MooringSettings.SPEC, "waterline-mouillage.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, TavernSettings.SPEC, "waterline-taverne.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ShipyardSettings.SPEC, "waterline-chantier.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, HandsSettings.SPEC, "waterline-marins.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ShipSettings.SPEC, "waterline-navires.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, NatureSettings.SPEC, "waterline-nature.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, MarketSettings.SPEC, "waterline-marches.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, LightSettings.SPEC, "waterline-phares.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, StowSettings.SPEC, "waterline-coffres.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, PetSettings.SPEC, "waterline-familiers.toml");
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
            ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientSettings.SPEC));
        bus.addListener(Waterline::setup);
        LOGGER.info("Waterline : cœur naval chargé");
    }

    /**
     * Déclare notre attachment auprès de Valkyrien Skies.
     *
     * <p>Sans cet enregistrement, VS2 refuse de le poser sur un navire — {@code setAttachment}
     * lève « attempted to set an attachment with unregistered class » et le serveur plante à
     * chaque tick où un navire est chargé. L'oubli ne se voit ni à la compilation, ni au
     * démarrage : seulement quand un premier navire existe.
     *
     * <p>C'est aussi ce qui donne la persistance : l'état sérialisé par Jackson —
     * {@code storedWater} et rien d'autre — voyage alors dans la sauvegarde du monde.
     */
    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CalmWatcher.install();
            ValkyrienSkiesMod.getVsCore().registerAttachment(NavalDamageAttachment.class);
            ValkyrienSkiesMod.getVsCore().registerAttachment(RigAttachment.class);
            ValkyrienSkiesMod.getVsCore().registerAttachment(KeelAttachment.class);
            ValkyrienSkiesMod.getVsCore().registerAttachment(EbbAttachment.class);
            LOGGER.info("Waterline : attachments naval et gréement enregistrés auprès de VS2");
        });
    }
}
