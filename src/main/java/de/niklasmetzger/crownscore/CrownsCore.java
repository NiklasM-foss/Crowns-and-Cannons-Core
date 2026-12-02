package de.niklasmetzger.crownscore;

import com.mojang.logging.LogUtils;
import de.niklasmetzger.crownscore.activity.ActivityCommand;
import de.niklasmetzger.crownscore.activity.ActivityEvents;
import de.niklasmetzger.crownscore.claims.ClaimCommand;
import de.niklasmetzger.crownscore.colony.ColonyCommand;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.contract.ContractCommand;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.discord.DiscordWebhook;
import de.niklasmetzger.crownscore.economy.Economy;
import de.niklasmetzger.crownscore.election.ElectionCommand;
import de.niklasmetzger.crownscore.help.CcCoreCommand;
import de.niklasmetzger.crownscore.evidence.EvidenceCommand;
import de.niklasmetzger.crownscore.evidence.EvidenceEvents;
import de.niklasmetzger.crownscore.mail.MailCommand;
import de.niklasmetzger.crownscore.nation.NationCommand;
import de.niklasmetzger.crownscore.treasury.LoanCommand;
import de.niklasmetzger.crownscore.treasury.TreasuryCommand;
import de.niklasmetzger.crownscore.visa.VisaCommand;
import de.niklasmetzger.crownscore.war.DuelCommand;
import de.niklasmetzger.crownscore.war.WarCommand;
import de.niklasmetzger.crownscore.war.WarEvents;
import de.niklasmetzger.crownscore.waystone.WaystoneCommand;
import de.niklasmetzger.crownscore.waystone.WaystoneModule;
import de.niklasmetzger.crownscore.log.Inspector;
import de.niklasmetzger.crownscore.log.LogDatabase;
import de.niklasmetzger.crownscore.log.LogEvents;
import de.niklasmetzger.crownscore.mode.ModeCommand;
import de.niklasmetzger.crownscore.perms.CommandGate;
import de.niklasmetzger.crownscore.perms.CommandPermissionHook;
import de.niklasmetzger.crownscore.perms.DisplayEvents;
import de.niklasmetzger.crownscore.perms.ForgePermHandler;
import de.niklasmetzger.crownscore.perms.PermissionManager;
import net.minecraftforge.common.ForgeConfig;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.NetworkConstants;
import org.slf4j.Logger;

/**
 * Crowns Core: Mod fuer das Nationen-Rollenspiel Crowns and Cannons.
 * Laeuft auf dem Server. Im Client zeigt sie die Flaggen als Umhang, Pflicht ist sie dort nicht.
 */
@Mod(CrownsCore.MODID)
public class CrownsCore {
    public static final String MODID = "crownscore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CrownsCore() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, CrownsConfig.SPEC);
        // Zugangsdaten getrennt: COMMON-Configs schickt Forge nicht an die Spieler (die Server-Config schon)
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, de.niklasmetzger.crownscore.config.CrownsGeheim.SPEC, "crownscore-geheim.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, de.niklasmetzger.crownscore.config.CrownsClientConfig.SPEC, "crownscore-client.toml");
        net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus().addListener(
                (net.minecraftforge.fml.event.config.ModConfigEvent.Reloading e) -> {
                    if (e.getConfig().getSpec() == CrownsConfig.SPEC) de.niklasmetzger.crownscore.config.CrownsGeheim.uebernehmen();
                });
        // Seit der Warenboerse (eigene Bloecke) brauchen Clients die Mod; die Pruefung uebernimmt Forges Registerabgleich.
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY, (remote, isServer) -> true));

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new WarEvents());
        MinecraftForge.EVENT_BUS.register(new EvidenceEvents());
        MinecraftForge.EVENT_BUS.register(new ActivityEvents());
        MinecraftForge.EVENT_BUS.register(new Scheduler());
        MinecraftForge.EVENT_BUS.register(new LogEvents());
        MinecraftForge.EVENT_BUS.register(new Inspector());
        MinecraftForge.EVENT_BUS.register(new DisplayEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.flag.CapeService.UmhangEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.world.EroberungService.EroberungEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.flag.MapFlagService.KartenflaggenEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.handel.HandelCommand.HandelEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.handel.Postfach.PostfachEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.discord.DiscordBot.BotEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.world.NaviService.NaviEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.log.InvSee.InvSeeEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.boerse.BoerseService.BoerseEvents());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.gericht.GerichtFaelle.Events());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.zeitung.ZeitungService.Events());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.startpaket.StartpaketService.Events());
        MinecraftForge.EVENT_BUS.register(new de.niklasmetzger.crownscore.rueckruf.RueckrufService.Events());
        de.niklasmetzger.crownscore.boerse.BoerseRegistry.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
        de.niklasmetzger.crownscore.net.CcNetwork.init();
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        var d = event.getDispatcher();
        NationCommand.register(d);
        WarCommand.register(d);
        DuelCommand.register(d);
        EvidenceCommand.register(d);
        ActivityCommand.register(d);
        TreasuryCommand.register(d);
        LoanCommand.register(d);
        ColonyCommand.register(d);
        WaystoneCommand.register(d);
        ElectionCommand.register(d);
        VisaCommand.register(d);
        MailCommand.register(d);
        ContractCommand.register(d);
        ClaimCommand.register(d);
        CcCoreCommand.register(d);
        ModeCommand.register(d);
        de.niklasmetzger.crownscore.world.WeltkarteCommand.register(d);
        de.niklasmetzger.crownscore.flag.FlagCommand.register(d);
        de.niklasmetzger.crownscore.world.EroberungCommand.register(d);
        de.niklasmetzger.crownscore.handel.HandelCommand.register(d);
        de.niklasmetzger.crownscore.handel.WappenCommand.register(d);
        de.niklasmetzger.crownscore.discord.DiscordCommand.register(d);
        de.niklasmetzger.crownscore.world.NaviCommand.register(d);
        de.niklasmetzger.crownscore.boerse.BoerseCommand.register(d);
        de.niklasmetzger.crownscore.gericht.GerichtCommand.register(d);
        de.niklasmetzger.crownscore.zeitung.ZeitungCommand.register(d);
        de.niklasmetzger.crownscore.startpaket.StartpaketCommand.register(d);
        de.niklasmetzger.crownscore.rueckruf.RueckrufCommand.register(d);
    }

    /** Nach allen Mods: eigene Befehle nach Rolle ausblenden, alle Befehle ueber command.<name> steuerbar machen. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRegisterCommandsLast(RegisterCommandsEvent event) {
        int gated = CommandGate.install(event.getDispatcher());
        int hooked = CommandPermissionHook.install(event.getDispatcher());
        LOGGER.info("Befehlsrechte: {} eigene Befehlsknoten nach Rolle, {} Wurzelbefehle ueber command.<name>", gated, hooked);
    }

    @SubscribeEvent
    public void onPermissionHandlers(PermissionGatherEvent.Handler event) {
        event.addPermissionHandler(ForgePermHandler.ID, ForgePermHandler::new);
    }

    @SubscribeEvent
    public void onAboutToStart(ServerAboutToStartEvent event) {
        de.niklasmetzger.crownscore.config.CrownsGeheim.uebernehmen();
        PermissionManager.load(event.getServer());
        if (CrownsConfig.RECHTE_FORGE_HANDLER.get() && "forge:default_handler".equals(ForgeConfig.SERVER.permissionHandler.get())) {
            ForgeConfig.SERVER.permissionHandler.set(ForgePermHandler.ID.toString());
            LOGGER.info("Rechte: Forge-Permission-Handler auf {} gestellt", ForgePermHandler.ID);
        }
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        de.niklasmetzger.crownscore.rueckruf.RueckrufService.cacheLeeren();
        CrownsData data = CrownsData.get(event.getServer());
        Economy.init();
        DiscordWebhook.start();
        de.niklasmetzger.crownscore.discord.DiscordBot.start(event.getServer());
        LogDatabase.open(event.getServer());
        de.niklasmetzger.crownscore.flag.CapeService.reset();
        de.niklasmetzger.crownscore.gericht.GerichtService.zuruecksetzen();
        de.niklasmetzger.crownscore.zeitung.ZeitungService.start(event.getServer());
        de.niklasmetzger.crownscore.flag.MapFlagService.reset();
        de.niklasmetzger.crownscore.handel.WappenStore.load(event.getServer());
        de.niklasmetzger.crownscore.world.EroberungService.reset();
        de.niklasmetzger.crownscore.flag.FlagStore.load(event.getServer());
        if (ModList.get().isLoaded("waystones")) {
            WaystoneModule.init();
        }
        LOGGER.info("Crowns Core bereit: {} Nationen, {} Kriege, Wirtschaft: {}, Claims: {}",
                data.nations.size(), data.wars.size(), Economy.get().name(),
                ModList.get().isLoaded("openpartiesandclaims") ? "Open Parties and Claims + intern" : "intern");
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        CrownsData.get(event.getServer()).setDirty();
        de.niklasmetzger.crownscore.discord.DiscordBot.stop();
        DiscordWebhook.shutdown();
        LogDatabase.close();
        PermissionManager.save();
    }
}
