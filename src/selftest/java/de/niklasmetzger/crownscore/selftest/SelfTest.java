package de.niklasmetzger.crownscore.selftest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.tree.CommandNode;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import de.niklasmetzger.crownscore.data.War;
import de.niklasmetzger.crownscore.data.WarType;
import de.niklasmetzger.crownscore.log.Inspector;
import de.niklasmetzger.crownscore.log.LogDatabase;
import de.niklasmetzger.crownscore.mode.ModeService;
import de.niklasmetzger.crownscore.mode.PlayerMode;
import de.niklasmetzger.crownscore.perms.PermData;
import de.niklasmetzger.crownscore.perms.PermissionManager;
import de.niklasmetzger.crownscore.war.WarService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.permission.PermissionAPI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * Selbsttest fuer Crowns Core, nur fuer den Testserver: /cctest spielt mit zwei Fake-Spielern Kampf,
 * Modi, Blockprotokoll, Rollback, Rechte und Befehlssichtbarkeit durch und schreibt PASS/FAIL ins Log.
 */
@Mod("crownscoretest")
public class SelfTest {
    private static final Logger LOG = LoggerFactory.getLogger("CCTEST");
    private static final UUID A_ID = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    private static final UUID B_ID = UUID.fromString("00000000-0000-0000-0000-00000000b002");

    private record Step(int waitAfter, String name, Runnable run) {}

    private final Deque<Step> steps = new ArrayDeque<>();
    private int wait;
    private int pass, fail;

    private MinecraftServer server;
    private ServerLevel lvl;
    private FakePlayer a, b;
    private BlockPos base;
    /** Kuehe nach dem Toeten, Reste frueherer Laeufe zaehlen mit. */
    private int cowsAfterKill;
    private Nation na, nb;

    public SelfTest() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Spieler.befehle(Commands.literal("cctest").requires(s -> s.hasPermission(4))));
        e.getDispatcher().register(Commands.literal("cctest").requires(s -> s.hasPermission(4)).executes(ctx -> {
            start(ctx.getSource().getServer());
            return 1;
        }).then(Commands.literal("welt").executes(ctx -> {
            // Testwelt: einige Laender bekommen einen Testbuerger, damit ihr Gebiet als gespielt gilt
            CrownsData d = CrownsData.get(ctx.getSource().getServer());
            int n = 0;
            for (String code : new String[]{"DEU", "FRA", "SAU", "USA"}) {
                for (Nation x : d.nations.values()) {
                    if (code.equals(x.land)) {
                        x.mitglieder.put(UUID.nameUUIDFromBytes(("testbuerger-" + code).getBytes()), "Testbuerger_" + code);
                        n++;
                    }
                }
            }
            d.setDirty();
            LOG.info("[CCTEST] Testwelt: {} Laender mit Testbuerger", n);
            return n;
        })).then(Commands.literal("karte").executes(ctx -> {
            karte(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("flagge").executes(ctx -> {
            flagge(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("eroberung").executes(ctx -> {
            eroberung(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("staedte").executes(ctx -> {
            staedte(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("discord").executes(ctx -> {
            discord(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("navi").executes(ctx -> {
            navi(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("inventar").executes(ctx -> {
            inventar(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("tabelle").executes(ctx -> {
            tabelle(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("boerse").executes(ctx -> {
            boerse(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("boerselager").executes(ctx -> {
            boerselager(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("gericht").executes(ctx -> {
            gericht(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("gerichtdemo").executes(ctx -> {
            gerichtDemo(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(), false);
            return 1;
        }).then(Commands.literal("oeffnen").executes(ctx -> {
            gerichtDemo(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(), true);
            return 1;
        }))).then(Commands.literal("klage").executes(ctx -> {
            klage(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("stimmen").executes(ctx -> {
            stimmen(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("zeitung").executes(ctx -> {
            zeitung(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("zeitungdemo").executes(ctx -> {
            zeitungDemo(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("lieferung").executes(ctx -> {
            lieferung(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("startpaket").executes(ctx -> {
            startpaket(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("rueckruf").executes(ctx -> {
            rueckruf(ctx.getSource().getServer());
            return 1;
        })).then(Commands.literal("boersedemo").executes(ctx -> {
            boerseDemo(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(), false);
            return 1;
        }).then(Commands.literal("oeffnen").executes(ctx -> {
            boerseDemo(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(), true);
            return 1;
        }))));
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || steps.isEmpty()) return;
        if (wait > 0) {
            wait--;
            return;
        }
        Step s = steps.poll();
        try {
            s.run().run();
        } catch (Throwable t) {
            check(s.name() + " (Ausnahme)", false, t.toString());
            LOG.error("Ausnahme in {}", s.name(), t);
        }
        wait = s.waitAfter();
        if (steps.isEmpty()) LOG.info("[CCTEST] FERTIG: {} bestanden, {} fehlgeschlagen", pass, fail);
    }

    private void check(String name, boolean ok, String detail) {
        if (ok) pass++;
        else fail++;
        LOG.info("[CCTEST] {} {}{}", ok ? "PASS" : "FAIL", name, detail == null || detail.isEmpty() ? "" : " -> " + detail);
    }

    private void step(String name, Runnable r) {
        steps.add(new Step(0, name, r));
    }

    /** Mit LuckPerms haben Fake-Spieler keine Rechte-Daten (Capability fehlt): Schritt ueberspringen statt FAIL. */
    private void stepOhneLp(String name, Runnable r) {
        if (net.minecraftforge.fml.ModList.get().isLoaded("luckperms")) {
            step(name, () -> LOG.info("[CCTEST] SKIP {} (LuckPerms geladen, Fake-Spieler haben dort keine Daten; ohne LuckPerms testen)", name));
        } else {
            step(name, r);
        }
    }

    private void stepWait(int ticks, String name, Runnable r) {
        steps.add(new Step(ticks, name, r));
    }

    private boolean blocked(FakePlayer att, FakePlayer vic) {
        LivingAttackEvent ev = new LivingAttackEvent(vic, att.damageSources().playerAttack(att), 1f);
        return MinecraftForge.EVENT_BUS.post(ev);
    }

    private long startMs;

    /** Zeitfenster seit Teststart fuer t:, damit Reste frueherer Laeufe nicht mitzaehlen. */
    private String since() {
        return "t:" + ((System.currentTimeMillis() - startMs) / 1000 + 2) + "s";
    }

    private void cmd(String c) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
    }

    private BlockPos at(int x, int y, int z) {
        return base.offset(x, y, z);
    }

    private void place(FakePlayer p, BlockPos target, ItemStack stack) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos below = target.below();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false);
        p.gameMode.useItemOn(p, lvl, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private void countLog(String name, String where, List<Object> args, long min) {
        LogDatabase.async(server, c -> LogDatabase.count(c, where, args),
                n -> check(name, n >= min, n + " Eintraege, erwartet mindestens " + min), ex -> check(name, false, ex.toString()));
    }

    private boolean canUse(CommandSourceStack src, String... path) {
        CommandNode<CommandSourceStack> n = server.getCommands().getDispatcher().getRoot();
        for (String p : path) {
            CommandNode<CommandSourceStack> c = p.equals("<arg>") ? n.getChildren().stream()
                    .filter(x -> x instanceof com.mojang.brigadier.tree.ArgumentCommandNode).findFirst().orElse(null) : n.getChild(p);
            if (c == null) throw new IllegalStateException("Knoten fehlt: " + String.join(" ", path));
            if (!c.canUse(src)) return false;
            n = c;
        }
        return true;
    }

    private int diamonds(BlockPos pos) {
        if (!(lvl.getBlockEntity(pos) instanceof ChestBlockEntity ch)) return -1;
        int n = 0;
        for (int i = 0; i < ch.getContainerSize(); i++) if (ch.getItem(i).is(Items.DIAMOND)) n += ch.getItem(i).getCount();
        return n;
    }

    private int cows() {
        return lvl.getEntitiesOfClass(Cow.class, new AABB(at(-8, -2, -8), at(8, 6, 8))).size();
    }

    /** Schritt, der wartet, bis die Bedingung erfuellt ist (hoechstens timeout Ticks). */
    private void stepUntil(String name, java.util.function.BooleanSupplier cond, int timeout) {
        final int[] left = {timeout};
        steps.add(new Step(0, name, new Runnable() {
            @Override
            public void run() {
                if (!cond.getAsBoolean() && left[0]-- > 0) {
                    steps.addFirst(new Step(0, name, this));
                    wait = 1;
                } else if (!cond.getAsBoolean()) {
                    check(name, false, "Zeitueberschreitung");
                }
            }
        }));
    }

    private UUID ownerAt(double lon, double lat) {
        double bpg = de.niklasmetzger.crownscore.world.WorldMap.blocksPerDegree();
        var c = xaero.pac.common.server.api.OpenPACServerAPI.get(server).getServerClaimsManager()
                .get(net.minecraft.world.level.Level.OVERWORLD.location(), (int) Math.floor(lon * bpg / 16), (int) Math.floor(-lat * bpg / 16));
        return c == null ? null : c.getPlayerId();
    }

    private Nation nat(String code) {
        for (Nation x : CrownsData.get(server).nations.values()) if (code.equals(x.land)) return x;
        return null;
    }

    /** Weltkarte: Staedte, Laender als Staatskonten und Parties, Annexion, Teileroberung. */
    private void karte(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Karte");
        double bpg = de.niklasmetzger.crownscore.world.WorldMap.blocksPerDegree();
        step("Staedte", () -> {
            Object[][] staedte = {
                    {"Berlin", 13.405, 52.52, "Deutschland"}, {"Riad", 46.72, 24.69, "Saudi-Arabien"},
                    {"New York", -74.0, 40.71, "Vereinigte Staaten"}, {"Paris", 2.35, 48.86, "Frankreich"},
                    {"Sydney", 151.21, -33.87, "Australien"}, {"Kairo", 31.24, 30.04, "Ägypten"}, {"Tokio", 139.69, 35.69, "Japan"}};
            for (Object[] st : staedte) {
                int x = (int) Math.floor((double) st[1] * bpg);
                int z = (int) Math.floor(-(double) st[2] * bpg);
                var land = de.niklasmetzger.crownscore.world.WorldMap.atChunk(x >> 4, z >> 4);
                String name = land == null ? "Meer" : land.name();
                check("Karte: " + st[0] + " liegt in " + st[3], st[3].equals(name), name);
            }
            check("Karte: mitten im Atlantik niemand", de.niklasmetzger.crownscore.claims.Claims.nationAt(lvl, new BlockPos((int) (-30 * bpg), 64, (int) (-30 * bpg))) == null, "");
        });
        step("Gebiet nur fuer gespielte Nationen", () -> {
            CrownsData d = CrownsData.get(server);
            BlockPos berlin = new BlockPos((int) (13.405 * bpg), 64, (int) (-52.52 * bpg));
            Nation deu = nat("DEU");
            check("Karte: Deutschland ist angelegt und haelt DEU", deu != null && deu.laender.contains("DEU"), deu == null ? "fehlt" : String.valueOf(deu.laender));
            if (deu == null) return;
            UUID dummy = UUID.fromString("00000000-0000-0000-0000-0000000000de");
            boolean hatte = deu.mitglieder.containsKey(dummy);
            deu.mitglieder.remove(dummy);
            boolean leer = !deu.gespielt();
            check("Karte: unbespieltes Deutschland ist freies Land", !leer || de.niklasmetzger.crownscore.claims.Claims.nationAt(lvl, berlin) == null, "");
            deu.mitglieder.put(dummy, "Testbuerger");
            check("Karte: mit Buerger gehoert Berlin zu Deutschland", deu.key().equals(de.niklasmetzger.crownscore.claims.Claims.nationAt(lvl, berlin)), "");
            if (!hatte) deu.mitglieder.remove(dummy);
        });
        step("Flaeche aufbauen", () -> cmd("nation weltkarte minimap flaeche"));
        stepUntil("Flaeche fertig", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Laender als Staatskonten", () -> {
            Nation deu = nat("DEU"), fra = nat("FRA");
            UUID b = ownerAt(13.405, 52.52), pa = ownerAt(2.35, 48.86);
            check("Minimap: Berlin gehoert dem Staatskonto von Deutschland", deu != null && deu.staat().equals(b), String.valueOf(b));
            check("Minimap: Paris gehoert dem Staatskonto von Frankreich", fra != null && fra.staat().equals(pa), String.valueOf(pa));
            var info = xaero.pac.common.server.api.OpenPACServerAPI.get(server).getServerClaimsManager().getPlayerInfo(deu.staat());
            check("Minimap: Besitzername ist Deutschland", info != null && "Deutschland".equals(info.getPlayerUsername()), info == null ? "null" : info.getPlayerUsername());
            var party = xaero.pac.common.server.api.OpenPACServerAPI.get(server).getPartyManager().getPartyById(deu.partei);
            check("Party: Deutschland hat eine eigene Party", party != null, "");
        });
        step("Staatschef wird Party-Besitzer", () -> {
            Nation deu = nat("DEU");
            UUID chef = UUID.fromString("00000000-0000-0000-0000-0000000c4ef0");
            deu.mitglieder.put(chef, "Kanzlerin");
            deu.chef = chef;
            de.niklasmetzger.crownscore.claims.OpacTerritory.syncNation(server, deu);
            var party = xaero.pac.common.server.api.OpenPACServerAPI.get(server).getPartyManager().getPartyById(deu.partei);
            check("Party: Staatschef ist Besitzer", party != null && chef.equals(party.getOwner().getUUID()), party == null ? "keine Party" : String.valueOf(party.getOwner().getUUID()));
            check("Party: Buerger ist Mitglied", party != null && party.getMemberInfo(UUID.fromString("00000000-0000-0000-0000-0000000000de")) != null || !deu.mitglieder.containsKey(UUID.fromString("00000000-0000-0000-0000-0000000000de")), "");
            deu.chef = null;
            deu.mitglieder.remove(chef);
            de.niklasmetzger.crownscore.claims.OpacTerritory.syncNation(server, deu);
            check("Party: ohne Staatschef wieder das Staatskonto", party != null && deu.staat().equals(party.getOwner().getUUID()), party == null ? "" : String.valueOf(party.getOwner().getUUID()));
        });
        step("Frankreich annektieren", () -> cmd("nation annektieren FRA Deutschland"));
        stepUntil("Annexion fertig", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Grenze weg", () -> {
            Nation deu = nat("DEU"), fra = nat("FRA");
            check("Annexion: Deutschland haelt FRA", deu.laender.contains("FRA") && !fra.laender.contains("FRA"), deu.laender + " / " + fra.laender);
            check("Annexion: Paris gehoert jetzt dem Staatskonto von Deutschland", deu.staat().equals(ownerAt(2.35, 48.86)), String.valueOf(ownerAt(2.35, 48.86)));
            UUID west = ownerAt(7.2, 48.58), ost = ownerAt(8.3, 48.58);
            check("Annexion: bei Strassburg beide Seiten gleicher Besitzer, keine Grenze", deu.staat().equals(west) && deu.staat().equals(ost), west + " / " + ost);
        });
        step("Frankreich zurueckgeben", () -> cmd("nation annektieren FRA Frankreich"));
        stepUntil("Rueckgabe fertig", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Grenze wieder da", () -> {
            Nation fra = nat("FRA");
            check("Rueckgabe: Paris gehoert wieder Frankreich", fra.staat().equals(ownerAt(2.35, 48.86)), String.valueOf(ownerAt(2.35, 48.86)));
        });
        step("Teileroberung", () -> {
            CrownsData d = CrownsData.get(server);
            Nation deu = nat("DEU"), fra = nat("FRA");
            int cx = (int) Math.floor(2.35 * bpg / 16), cz = (int) Math.floor(-48.86 * bpg / 16);
            var map = d.claims.computeIfAbsent(net.minecraft.world.level.Level.OVERWORLD.location().toString(), k -> new java.util.HashMap<>());
            map.put(net.minecraft.world.level.ChunkPos.asLong(cx, cz), deu.key());
            de.niklasmetzger.crownscore.claims.OpacTerritory.syncChunks(server, List.of(new net.minecraft.world.level.ChunkPos(cx, cz)));
            check("Teileroberung: ein Chunk in Paris gehoert Deutschland", deu.staat().equals(ownerAt(2.35, 48.86)), "");
            check("Teileroberung: Nachbarchunk bleibt Frankreich", fra.staat().equals(ownerAt(2.35 + 0.2, 48.86)), "");
            map.remove(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
            de.niklasmetzger.crownscore.claims.OpacTerritory.syncChunks(server, List.of(new net.minecraft.world.level.ChunkPos(cx, cz)));
            check("Teileroberung: zurueckgesetzt", fra.staat().equals(ownerAt(2.35, 48.86)), "");
        });
    }

    /** Laender einnehmen: Kauf freier Laender, Besetzung im Krieg mit Haltezeit, zerstoerter Block, Kartenflaggen. */
    private void eroberung(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Eroberung");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        double bpg = de.niklasmetzger.crownscore.world.WorldMap.blocksPerDegree();
        UUID jorBuerger = UUID.fromString("00000000-0000-0000-0000-0000000004a0");
        final boolean[] online = {de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGER_ONLINE.get()};
        final boolean[] recht = {de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.get()};
        final long[] gegruendet = {0};
        final de.niklasmetzger.crownscore.data.War[] krieg = {null};
        final FakePlayer[] verteidiger = {null};
        final double[] apos = new double[3];
        step("Vorbereitung", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU"), yem = nat("YEM"), jor = nat("JOR");
            check("Eroberung: SAU, YEM und JOR sind angelegt", sau != null && yem != null && jor != null, "");
            sau.mitglieder.put(A_ID, "TestAlpha");
            sau.chef = A_ID;
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(d, sau.key(), 1.0E7);
            d.landSperre.clear();
            d.besatzungen.clear();
            for (Nation n : d.nations.values()) {
                if (n != yem) n.laender.remove("YEM");
                if (n != jor) n.laender.remove("JOR");
            }
            yem.laender.add("YEM");
            jor.laender.add("JOR");
        });
        step("Pruefungen beim Kauf", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            var yem = de.niklasmetzger.crownscore.world.WorldMap.byCode("YEM");
            var aus = de.niklasmetzger.crownscore.world.WorldMap.byCode("AUS");
            check("Kauf: Jemen ist frei", de.niklasmetzger.crownscore.world.EroberungService.frei(d, yem), "");
            String err = de.niklasmetzger.crownscore.world.EroberungService.pruefen(d, sau, yem, true);
            check("Kauf: Saudi-Arabien darf den angrenzenden Jemen kaufen", err == null, err);
            err = de.niklasmetzger.crownscore.world.EroberungService.pruefen(d, sau, aus, true);
            check("Kauf: Australien ist zu weit weg", err != null && err.contains("zu weit"), err);
            double erwartet = de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_KAUF_GRUNDPREIS.get()
                    + de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_KAUF_PRO_CHUNK.get() * yem.fields();
            check("Kauf: Preis = Grundpreis + Chunks", Math.abs(de.niklasmetzger.crownscore.world.EroberungService.kaufpreis(yem) - erwartet) < 1e-6, "");
            check("Nachbarn: Deutschland grenzt an Frankreich", de.niklasmetzger.crownscore.world.WorldMap.nahe("FRA", List.of("DEU"), 0), "");
            check("Nachbarn: Spanien grenzt nicht an Deutschland", !de.niklasmetzger.crownscore.world.WorldMap.nahe("ESP", List.of("DEU"), 0), "");
            check("Nachbarn: Grossbritannien liegt mit 16 Chunks Abstand nahe Frankreich", de.niklasmetzger.crownscore.world.WorldMap.nahe("GBR", List.of("FRA"), 16), "");
        });
        step("Jemen kaufen", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            double vorher = de.niklasmetzger.crownscore.treasury.TreasuryService.stand(d, sau.key());
            String err = de.niklasmetzger.crownscore.world.EroberungService.kaufen(server, sau, de.niklasmetzger.crownscore.world.WorldMap.byCode("YEM"));
            check("Kauf: gekauft", err == null, err);
            check("Kauf: Saudi-Arabien haelt YEM", sau.laender.contains("YEM") && !nat("YEM").laender.contains("YEM"), String.valueOf(sau.laender));
            check("Kauf: Preis abgebucht", vorher - de.niklasmetzger.crownscore.treasury.TreasuryService.stand(d, sau.key()) > 1, "");
            check("Kauf: Jemen ist danach gesperrt", d.landSperre.containsKey("YEM")
                    || de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_SPERRE_TAGE.get() == 0, "");
        });
        stepUntil("Karte nach Kauf", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Kartenflaggen", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            var m = de.niklasmetzger.crownscore.flag.MapFlagService.current(d);
            check("Kartenflaggen: Saudi-Arabien hat eine Flagge fuer sein Staatskonto", m.containsKey(sau.staat()), m.size() + " Flaggen");
            check("Kartenflaggen: Sanaa gehoert jetzt dem Staatskonto von Saudi-Arabien", sau.staat().equals(ownerAt(44.2, 15.35)), String.valueOf(ownerAt(44.2, 15.35)));
        });
        step("Besetzen ohne Krieg", () -> {
            CrownsData d = CrownsData.get(server);
            Nation jor = nat("JOR");
            jor.mitglieder.put(jorBuerger, "Testbuerger_JOR");
            gegruendet[0] = jor.gegruendet;
            jor.gegruendet = 0;
            String err = de.niklasmetzger.crownscore.world.EroberungService.pruefen(d, nat("SAU"), de.niklasmetzger.crownscore.world.WorldMap.byCode("JOR"), false);
            check("Besetzen: ohne Krieg nicht erlaubt", err != null && err.contains("Krieg"), err);
            krieg[0] = de.niklasmetzger.crownscore.war.WarService.declare(server, nat("SAU"), jor, de.niklasmetzger.crownscore.data.WarType.KRIEG,
                    "Selbsttest der Besetzung", "TestAlpha");
            err = de.niklasmetzger.crownscore.world.EroberungService.pruefen(d, nat("SAU"), de.niklasmetzger.crownscore.world.WorldMap.byCode("JOR"), false);
            check("Besetzen: im Krieg erlaubt", err == null, err);
        });
        step("Besatzungsblock setzen", () -> {
            int x = (int) Math.floor(36.0 * bpg), z = (int) Math.floor(-31.0 * bpg);
            lvl.getChunk(x >> 4, z >> 4);
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            a.setPos(x + 0.5, y, z + 0.5);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGER_ONLINE.set(false);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(false);
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Besetzen: Block gesetzt", err == null, err);
            CrownsData d = CrownsData.get(server);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Besetzen: Besetzung laeuft", b != null && b.land.equals("JOR"), "");
            if (b != null) {
                check("Besetzen: Block steht", lvl.getBlockState(b.pos).is(de.niklasmetzger.crownscore.world.EroberungService.block()), b.pos.toShortString());
                b.rest = 3;
            }
        });
        stepWait(100, "warten", () -> {});
        step("Haltezeit vorbei", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            check("Besetzen: Jordanien gehoert jetzt Saudi-Arabien", sau.laender.contains("JOR") && !nat("JOR").laender.contains("JOR"), String.valueOf(sau.laender));
            check("Besetzen: keine Besetzung mehr offen", d.besatzungen.isEmpty(), "");
        });
        stepUntil("Karte nach Besetzung", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Jordanien zurueck", () -> {
            de.niklasmetzger.crownscore.world.WeltkarteCommand.uebertragen(server, List.of("JOR"), nat("JOR"), null, LOG::info);
        });
        stepUntil("Karte nach Rueckgabe", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Zweite Besetzung, Block wird zerstoert", () -> {
            CrownsData d = CrownsData.get(server);
            d.landSperre.clear();
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Besetzen: zweite Besetzung beginnt", err == null, err);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            if (b != null) {
                lvl.setChunkForced(b.pos.getX() >> 4, b.pos.getZ() >> 4, true);
                lvl.removeBlock(b.pos, false);
            }
        });
        stepWait(60, "warten", () -> {});
        step("Gescheitert", () -> {
            CrownsData d = CrownsData.get(server);
            check("Besetzen: zerstoerter Block beendet die Besetzung", d.besatzungen.isEmpty(), "");
            check("Besetzen: Jordanien bleibt bei Jordanien", nat("JOR").laender.contains("JOR"), "");
            int bx = (int) Math.floor(36.0 * bpg), bz = (int) Math.floor(-31.0 * bpg);
            lvl.setChunkForced(bx >> 4, bz >> 4, false);
        });
        step("Verteidigerrecht: Start", () -> {
            CrownsData d = CrownsData.get(server);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(true);
            d.landSperre.clear();
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.clear();
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.add(a);
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Verteidigerrecht: ohne Verteidiger im RP kein Start", err != null && err.contains("im RP online"), err);
            verteidiger[0] = FakePlayerFactory.get(lvl, new GameProfile(jorBuerger, "Testbuerger_JOR"));
            verteidiger[0].setPos(a.getX() + 2, a.getY(), a.getZ());
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.add(verteidiger[0]);
            err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Verteidigerrecht: Verteidiger am Banner verhindert den Start", err != null && err.contains("verteidigt hier"), err);
            verteidiger[0].setPos(a.getX() + 40, a.getY(), a.getZ());
            err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Verteidigerrecht: Verteidiger 40 Bloecke weg, Start geht", err == null, err);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            apos[0] = a.getX();
            apos[1] = a.getY();
            apos[2] = a.getZ();
            if (b != null) {
                check("Verteidigerrecht: kein Besatzungsblock", !b.block && !lvl.getBlockState(b.pos).is(de.niklasmetzger.crownscore.world.EroberungService.block()), b.pos.toShortString());
                check("Verteidigerrecht: Anreise 40 Bloecke = 36 Sekunden", b.anreise == 36, "anreise " + b.anreise);
                b.rest = 1000;
                verteidiger[0].setPos(b.pos.getX() + 3.5, b.pos.getY(), b.pos.getZ() + 3.5);
            }
        });
        stepWait(60, "warten", () -> {});
        step("Verteidigerrecht: Uhr steht am Banner", () -> {
            CrownsData d = CrownsData.get(server);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Verteidigerrecht: Besetzung laeuft noch", b != null, "");
            if (b == null) return;
            check("Verteidigerrecht: Uhr steht, solange der Verteidiger am Banner ist", b.rest == 1000, "rest " + b.rest);
            String g = de.niklasmetzger.crownscore.world.EroberungService.uhrGrund(server, d, b);
            check("Verteidigerrecht: Grund nennt den Verteidiger", g != null && g.contains("Testbuerger_JOR"), g);
            verteidiger[0].setPos(b.pos.getX() + 3.5, b.pos.getY() + 8, b.pos.getZ() + 3.5);
            check("Verteidigerrecht: 8 Bloecke hoeher zaehlt nicht", de.niklasmetzger.crownscore.world.EroberungService.uhrGrund(server, d, b) == null, "");
            verteidiger[0].setPos(b.pos.getX() + 3.5, b.pos.getY(), b.pos.getZ() + 3.5);
            de.niklasmetzger.crownscore.world.EroberungService.tod(server, verteidiger[0], a);
            check("Verteidigerrecht: gefallener Verteidiger ist vermerkt", b.gefallen.contains(jorBuerger), "");
            check("Verteidigerrecht: gefallener Verteidiger blockiert nicht mehr", de.niklasmetzger.crownscore.world.EroberungService.uhrGrund(server, d, b) == null, "");
        });
        stepWait(60, "warten", () -> {});
        step("Verteidigerrecht: Gefallener toetet Angreifer", () -> {
            CrownsData d = CrownsData.get(server);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Verteidigerrecht: Uhr laeuft nach dem Tod weiter", b != null && b.rest < 1000, b == null ? "" : "rest " + b.rest);
            de.niklasmetzger.crownscore.world.EroberungService.tod(server, a, verteidiger[0]);
            check("Verteidigerrecht: Kill des Gefallenen beendet die Besetzung", d.besatzungen.isEmpty(), "");
            check("Verteidigerrecht: Jordanien bleibt bei Jordanien", nat("JOR").laender.contains("JOR"), "");
        });
        step("Verteidigerrecht: lebender Verteidiger toetet", () -> {
            CrownsData d = CrownsData.get(server);
            d.landSperre.clear();
            verteidiger[0].setPos(a.getX() + 40, a.getY(), a.getZ());
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Verteidigerrecht: dritte Besetzung beginnt", err == null, err);
            de.niklasmetzger.crownscore.world.EroberungService.tod(server, a, verteidiger[0]);
            check("Verteidigerrecht: Kill eines lebenden Verteidigers beendet die Besetzung", d.besatzungen.isEmpty(), "");
            err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Verteidigerrecht: vierte Besetzung beginnt", err == null, err);
            a.setPos(apos[0] + 30, apos[1], apos[2]);
        });
        stepWait(40, "warten", () -> {});
        step("Verteidigerrecht: Angreifer kurz weg", () -> {
            CrownsData d = CrownsData.get(server);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Verteidigerrecht: nach 2 Sekunden weg laeuft sie noch, der Zaehler steigt", b != null && b.angreiferWeg > 0,
                    b == null ? "schon beendet" : "weg " + b.angreiferWeg);
        });
        stepWait(100, "warten", () -> {});
        step("Verteidigerrecht: Angreifer weg vom Banner", () -> {
            CrownsData d = CrownsData.get(server);
            check("Verteidigerrecht: Angreifer 7 Sekunden weg vom Banner beendet die Besetzung", d.besatzungen.isEmpty(), "");
            a.setPos(apos[0], apos[1], apos[2]);
        });
        step("Verteidigerrecht: Kick", () -> {
            CrownsData d = CrownsData.get(server);
            d.landSperre.clear();
            verteidiger[0].setPos(a.getX() + 40, a.getY(), a.getZ());
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Verteidigerrecht: neue Besetzung beginnt", err == null, err);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            if (b == null) return;
            check("Verteidigerrecht: neue Besetzung kennt keine Gefallenen", b.gefallen.isEmpty(), "");
            b.rest = 1000;
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.remove(verteidiger[0]);
            de.niklasmetzger.crownscore.world.EroberungService.gesperrt(server, jorBuerger);
        });
        stepWait(60, "warten", () -> {});
        step("Verteidigerrecht: Uhr steht nach Kick", () -> {
            CrownsData d = CrownsData.get(server);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Verteidigerrecht: Besetzung laeuft nach Kick weiter", b != null, "");
            if (b == null) return;
            check("Verteidigerrecht: Uhr steht, solange der Gekickte weg ist", b.rest == 1000, "rest " + b.rest);
            String g = de.niklasmetzger.crownscore.world.EroberungService.uhrGrund(server, d, b);
            check("Verteidigerrecht: Grund nennt den Kick", g != null && g.contains("gekickt"), g);
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.add(verteidiger[0]);
        });
        stepWait(60, "warten", () -> {});
        step("Verteidigerrecht: zurueck", () -> {
            CrownsData d = CrownsData.get(server);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Verteidigerrecht: Uhr laeuft, wenn er zurueck ist", b != null && b.rest < 1000 && b.gesperrt.isEmpty(), b == null ? "" : "rest " + b.rest);
            if (b != null) de.niklasmetzger.crownscore.world.EroberungService.abbrechen(server, b, "Selbsttest");
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.remove(verteidiger[0]);
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.add(a);
        });
        stepUntil("Karte", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Aufraeumen", () -> {
            CrownsData d = CrownsData.get(server);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGER_ONLINE.set(online[0]);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(recht[0]);
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.clear();
            if (krieg[0] != null) de.niklasmetzger.crownscore.war.WarService.end(server, krieg[0], "Selbsttest beendet", false);
            Nation sau = nat("SAU"), jor = nat("JOR");
            jor.mitglieder.remove(jorBuerger);
            jor.gegruendet = gegruendet[0];
            sau.mitglieder.remove(A_ID);
            sau.chef = null;
            de.niklasmetzger.crownscore.world.WeltkarteCommand.uebertragen(server, List.of("YEM"), nat("YEM"), null, LOG::info);
            d.landSperre.clear();
            d.setDirty();
            check("Aufraeumen: Jemen wieder beim Jemen", nat("YEM").laender.contains("YEM"), "");
        });
        stepUntil("Karte zurueck", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
    }

    /** Staedte: Antrag, Bestaetigung, Villager-Haendler mit Grenze und Preis, Eroberung einer Stadt und damit des Landes. */
    /** Discord-Bot ohne Verbindung: Befehlsliste, Verknuepfen, Speichern, Kartenbild. */
    private static final UUID OFF_ID = UUID.fromString("00000000-0000-0000-0000-0000000000f1");

    private static boolean deko(net.minecraft.world.item.ItemStack st) {
        return st.hasTag() && st.getTag().getBoolean("crownscoreDeko");
    }

    private void inventar(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Inventar");
        if (b == null) b = FakePlayerFactory.get(lvl, new GameProfile(B_ID, "TestBeta"));
        java.io.File datei = srv.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(OFF_ID + ".dat").toFile();
        boolean sb = net.minecraftforge.fml.ModList.get().isLoaded("sophisticatedbackpacks");
        step("Offline-Spieler anlegen", () -> {
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            net.minecraft.nbt.ListTag inv = new net.minecraft.nbt.ListTag();
            java.util.function.BiConsumer<Integer, net.minecraft.world.item.ItemStack> leg = (slot, st) -> {
                net.minecraft.nbt.CompoundTag c = new net.minecraft.nbt.CompoundTag();
                c.putByte("Slot", (byte) (int) slot);
                st.save(c);
                inv.add(c);
            };
            leg.accept(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
            leg.accept(103, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
            leg.accept(150, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
            if (sb) {
                var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(net.minecraft.resources.ResourceLocation.tryParse("sophisticatedbackpacks:backpack"));
                net.minecraft.world.item.ItemStack bp = new net.minecraft.world.item.ItemStack(item);
                var h = bp.getCapability(net.p3pp3rf1y.sophisticatedbackpacks.api.CapabilityBackpackWrapper.getCapabilityInstance())
                        .map(w -> w.getInventoryHandler()).orElse(null);
                check("Inventar: Backpack hat Inhalt", h != null && h.getSlots() > 0, h == null ? "kein Handler" : h.getSlots() + " Slots");
                if (h != null) h.setStackInSlot(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 9));
                leg.accept(9, bp);
            }
            tag.put("Inventory", inv);
            net.minecraft.nbt.ListTag ender = new net.minecraft.nbt.ListTag();
            net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
            e.putByte("Slot", (byte) 3);
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 7).save(e);
            ender.add(e);
            tag.put("EnderItems", ender);
            tag.putString("crownscoreTest", "bleibt");
            try {
                net.minecraft.nbt.NbtIo.writeCompressed(tag, datei);
            } catch (Exception ex) {
                check("Inventar: Datei schreiben", false, ex.toString());
            }
            CrownsData d = CrownsData.get(server);
            var r = d.activity.computeIfAbsent(OFF_ID, k -> new de.niklasmetzger.crownscore.data.ActivityRecord());
            r.name = "TestOffline";
        });
        step("invsee offline", () -> {
            try {
                de.niklasmetzger.crownscore.log.InvSee.invsee(b.createCommandSourceStack(), "TestOffline");
            } catch (Exception ex) {
                check("Inventar: invsee", false, ex.toString());
                return;
            }
            var m = b.containerMenu;
            check("Inventar: Ansicht offen (6 Reihen)", m instanceof net.minecraft.world.inventory.ChestMenu cm && cm.getRowCount() == 6, m.getClass().getSimpleName());
            check("Inventar: Schnellleiste 1 = 5 Diamanten", m.getSlot(27).getItem().is(net.minecraft.world.item.Items.DIAMOND) && m.getSlot(27).getItem().getCount() == 5, m.getSlot(27).getItem().toString());
            check("Inventar: Helm", m.getSlot(36).getItem().is(net.minecraft.world.item.Items.DIAMOND_HELMET), m.getSlot(36).getItem().toString());
            check("Inventar: Nebenhand = Schild", m.getSlot(41).getItem().is(net.minecraft.world.item.Items.SHIELD), m.getSlot(41).getItem().toString());
            check("Inventar: Feld 40 ist Deko", deko(m.getSlot(40).getItem()), m.getSlot(40).getItem().toString());
            m.clicked(40, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: Deko laesst sich nicht nehmen", m.getCarried().isEmpty(), m.getCarried().toString());
            m.clicked(40, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, b);
            check("Inventar: Deko nicht per Shift-Klick", !b.getInventory().hasAnyMatching(SelfTest::deko), "");
            m.clicked(36, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: Helm aufnehmen", m.getCarried().is(net.minecraft.world.item.Items.DIAMOND_HELMET), m.getCarried().toString());
            m.clicked(36, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            m.getSlot(27).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 3));
            b.closeContainer();
            try {
                var t = net.minecraft.nbt.NbtIo.readCompressed(datei);
                boolean gold = false, helm = false;
                for (var x : t.getList("Inventory", 10)) {
                    var c = (net.minecraft.nbt.CompoundTag) x;
                    var st = net.minecraft.world.item.ItemStack.of(c);
                    if (c.getByte("Slot") == 0 && st.is(net.minecraft.world.item.Items.GOLD_INGOT) && st.getCount() == 3) gold = true;
                    if ((c.getByte("Slot") & 255) == 103 && st.is(net.minecraft.world.item.Items.DIAMOND_HELMET)) helm = true;
                }
                check("Inventar: Aenderung offline gespeichert", gold, t.getList("Inventory", 10).toString());
                check("Inventar: Helm wieder an seinem Platz", helm, "");
                check("Inventar: andere Daten der Datei bleiben", "bleibt".equals(t.getString("crownscoreTest")), "");
            } catch (Exception ex) {
                check("Inventar: Datei lesen", false, ex.toString());
            }
        });
        step("endersee offline", () -> {
            try {
                de.niklasmetzger.crownscore.log.InvSee.endersee(b.createCommandSourceStack(), "TestOffline");
            } catch (Exception ex) {
                check("Inventar: endersee", false, ex.toString());
                return;
            }
            var m = b.containerMenu;
            check("Inventar: Endertruhe 3 Reihen", m instanceof net.minecraft.world.inventory.ChestMenu cm && cm.getRowCount() == 3, "");
            check("Inventar: Endertruhe Feld 4 = 7 Smaragde", m.getSlot(3).getItem().is(net.minecraft.world.item.Items.EMERALD) && m.getSlot(3).getItem().getCount() == 7, m.getSlot(3).getItem().toString());
            b.closeContainer();
        });
        step("Seiten", () -> {
            net.minecraft.world.item.ItemStack[] arr = new net.minecraft.world.item.ItemStack[100];
            java.util.Arrays.fill(arr, net.minecraft.world.item.ItemStack.EMPTY);
            arr[50] = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64 * 4); // wie Stapel-Upgrade
            de.niklasmetzger.crownscore.log.InvSee.Quelle q = new de.niklasmetzger.crownscore.log.InvSee.Quelle() {
                public int groesse() {
                    return arr.length;
                }

                public net.minecraft.world.item.ItemStack get(int i) {
                    return arr[i];
                }

                public void set(int i, net.minecraft.world.item.ItemStack st) {
                    arr[i] = st;
                }

                public boolean gueltig() {
                    return true;
                }
            };
            de.niklasmetzger.crownscore.log.InvSee.seiten(b, new de.niklasmetzger.crownscore.log.InvSee.Ziel(OFF_ID, "TestOffline", null), q, "Test");
            var m = b.containerMenu;
            check("Inventar: Seite 1 zeigt Feld 50 nicht", m.getSlot(5).getItem().isEmpty(), m.getSlot(5).getItem().toString());
            m.clicked(53, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: Seite 2 zeigt Feld 50 an Stelle 5", m.getSlot(5).getItem().is(net.minecraft.world.item.Items.STONE), m.getSlot(5).getItem().toString());
            m.clicked(5, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: aus Uebergroesse hoechstens 64 nehmen", m.getCarried().getCount() == 64 && arr[50].getCount() == 192,
                    m.getCarried().getCount() + " / Rest " + arr[50].getCount());
            m.clicked(5, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: kein Tausch mit uebergrossem Stapel", arr[50].getCount() == 192 && m.getCarried().getCount() == 64, arr[50].getCount() + " / Hand " + m.getCarried());
            m.clicked(6, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: in leeres Feld abgelegt", arr[51].getCount() == 64 && m.getCarried().isEmpty(), arr[51] + " / Hand " + m.getCarried());
            m.clicked(45, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
            check("Inventar: zurueck auf Seite 1", m.getSlot(5).getItem().isEmpty(), "");
            b.closeContainer();
        });
        if (sb) step("backpacksee offline", () -> {
            try {
                de.niklasmetzger.crownscore.log.InvSee.backpacksee(b.createCommandSourceStack(), "TestOffline", 1);
            } catch (Exception ex) {
                check("Inventar: backpacksee", false, ex.toString());
                return;
            }
            var m = b.containerMenu;
            check("Inventar: Backpack Feld 3 = 9 Aepfel", m.getSlot(2).getItem().is(net.minecraft.world.item.Items.APPLE) && m.getSlot(2).getItem().getCount() == 9, m.getSlot(2).getItem().toString());
            m.getSlot(2).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4));
            b.closeContainer();
            try {
                de.niklasmetzger.crownscore.log.InvSee.backpacksee(b.createCommandSourceStack(), "TestOffline", 1);
                check("Inventar: Backpack-Aenderung bleibt (Weltdaten)", b.containerMenu.getSlot(2).getItem().is(net.minecraft.world.item.Items.BREAD), b.containerMenu.getSlot(2).getItem().toString());
                b.closeContainer();
            } catch (Exception ex) {
                check("Inventar: backpacksee 2", false, ex.toString());
            }
        });
        step("Aufraeumen", () -> {
            datei.delete();
            CrownsData.get(server).activity.remove(OFF_ID);
            LOG.info("[CCTEST] Inventar fertig");
        });
    }

    private void tabelle(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Tabelle");
        final java.util.List<String> empfangen = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        final com.sun.net.httpserver.HttpServer[] http = {null};
        final String[] alt = new String[3];
        step("Nachgebautes Apps Script starten", () -> {
            try {
                // wie Google: POST auf /exec antwortet mit 302, das JSON kommt per GET von einer zweiten Adresse
                var h = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
                h.createContext("/exec", ex -> {
                    empfangen.add(new String(ex.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                    ex.getResponseHeaders().add("Location", "http://127.0.0.1:" + ex.getLocalAddress().getPort() + "/echo");
                    ex.sendResponseHeaders(302, -1);
                    ex.close();
                });
                h.createContext("/echo", ex -> {
                    byte[] out = "{\"ok\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    ex.getResponseHeaders().add("Content-Type", "application/json");
                    ex.sendResponseHeaders(200, out.length);
                    ex.getResponseBody().write(out);
                    ex.close();
                });
                h.start();
                http[0] = h;
                alt[0] = de.niklasmetzger.crownscore.config.CrownsGeheim.TABELLE_URL.get();
                alt[1] = de.niklasmetzger.crownscore.config.CrownsGeheim.TABELLE_SCHLUESSEL.get();
                alt[2] = String.valueOf(de.niklasmetzger.crownscore.config.CrownsConfig.TABELLE_AKTIV.get());
                de.niklasmetzger.crownscore.config.CrownsGeheim.TABELLE_URL.set("http://127.0.0.1:" + h.getAddress().getPort() + "/exec");
                de.niklasmetzger.crownscore.config.CrownsGeheim.TABELLE_SCHLUESSEL.set("testschluessel");
                de.niklasmetzger.crownscore.config.CrownsConfig.TABELLE_AKTIV.set(true);
                CrownsData d = CrownsData.get(server);
                var r = d.activity.computeIfAbsent(OFF_ID, k -> new de.niklasmetzger.crownscore.data.ActivityRecord());
                r.name = "TestOffline";
                r.wochen.put("2026-W01", new long[]{3600 * 10 + 60 * 5, 3600 * 2});
                r.wochen.put("2026-W02", new long[]{3600, 1800});
                String f = de.niklasmetzger.crownscore.activity.TabelleService.allesSenden(server);
                check("Tabelle: senden gestartet", f == null, f);
            } catch (Exception ex) {
                check("Tabelle: Testdienst", false, ex.toString());
            }
        });
        stepUntil("Tabelle: Antwort", () -> de.niklasmetzger.crownscore.activity.TabelleService.status().startsWith("zuletzt gesendet"), 200);
        step("Inhalt pruefen", () -> {
            check("Tabelle: genau eine Sendung", empfangen.size() == 1, String.valueOf(empfangen.size()));
            check("Tabelle: Status ohne Fehler", !de.niklasmetzger.crownscore.activity.TabelleService.status().contains("Fehler"),
                    de.niklasmetzger.crownscore.activity.TabelleService.status());
            if (empfangen.isEmpty()) return;
            var j = com.google.gson.JsonParser.parseString(empfangen.get(0)).getAsJsonObject();
            check("Tabelle: Schluessel mitgeschickt", "testschluessel".equals(j.get("schluessel").getAsString()), "");
            com.google.gson.JsonObject u = null, s = null;
            for (var x : j.getAsJsonArray("uebersicht")) if (x.getAsJsonObject().get("name").getAsString().equals("TestOffline")) u = x.getAsJsonObject();
            for (var x : j.getAsJsonArray("spieler")) if (x.getAsJsonObject().get("name").getAsString().equals("TestOffline")) s = x.getAsJsonObject();
            check("Tabelle: Spieler in der Uebersicht", u != null, "");
            check("Tabelle: Spieler mit eigenem Blatt", s != null, "");
            if (u != null) {
                check("Tabelle: Gesamtzeit 13h 35m", u.get("gesamtSek").getAsLong() == 3600 * 13 + 60 * 35, u.get("gesamtSek").toString());
                check("Tabelle: Ranglisten-Zahlen in der Uebersicht", u.has("strecke") && u.has("abgebaut") && u.has("konto") && u.has("mobKills"), u.toString());
                check("Tabelle: Wochenende gesamt 2h 30m", u.get("wochenendeSek").getAsLong() == 3600 * 2 + 1800, u.get("wochenendeSek").toString());
            }
            if (s != null) {
                var w = s.getAsJsonArray("wochen");
                check("Tabelle: zwei Wochen, neueste zuerst", w.size() == 2 && w.get(0).getAsJsonObject().get("woche").getAsString().equals("2026-W02"), w.toString());
                check("Tabelle: Woche 1 in Stunden", w.size() == 2 && Math.abs(w.get(1).getAsJsonObject().get("gesamt").getAsDouble() - 12.08) < 0.01, w.toString());
                var st = s.getAsJsonObject("statistik");
                check("Tabelle: Statistik mit Crowns-, Minecraft-Teil und 8 Listen", st != null && st.getAsJsonArray("crowns").size() >= 4
                        && st.getAsJsonArray("minecraft").size() >= 1 && st.getAsJsonArray("listen").size() == 8, String.valueOf(st));
            }
            String tok = de.niklasmetzger.crownscore.config.CrownsGeheim.BOT_TOKEN.get();
            check("Tabelle: kein Bot-Token im Inhalt", tok.isBlank() || !empfangen.get(0).contains(tok), "");
            try {
                java.nio.file.Files.writeString(server.getServerDirectory().toPath().resolve("tabelle-test.json"), empfangen.get(0));
            } catch (Exception ex) {
                LOG.warn("Tabelle: Testdatei nicht geschrieben", ex);
            }
        });
        step("Aufraeumen", () -> {
            if (http[0] != null) http[0].stop(0);
            de.niklasmetzger.crownscore.config.CrownsGeheim.TABELLE_URL.set(alt[0] == null ? "" : alt[0]);
            de.niklasmetzger.crownscore.config.CrownsGeheim.TABELLE_SCHLUESSEL.set(alt[1] == null ? "" : alt[1]);
            de.niklasmetzger.crownscore.config.CrownsConfig.TABELLE_AKTIV.set(Boolean.parseBoolean(alt[2]));
            CrownsData.get(server).activity.remove(OFF_ID);
            LOG.info("[CCTEST] Tabelle fertig");
        });
    }

    private long imKasten(BlockPos pos, net.minecraft.world.item.Item item) {
        long n = 0;
        if (lvl.getBlockEntity(pos) instanceof net.minecraft.world.Container c) {
            for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        }
        return n;
    }

    /** Ausstellung fuer Screenshots: Richterpulte, Rednerpult, laufende Verhandlung mit Beispiel-Teilnehmern (ohne echten Bot). */
    private void gerichtDemo(MinecraftServer srv, net.minecraft.server.level.ServerPlayer admin, boolean oeffnen) {
        server = srv;
        lvl = srv.overworld();
        if (oeffnen) {
            de.niklasmetzger.crownscore.gericht.GerichtService.pult(admin);
            return;
        }
        BlockPos sp = lvl.getSharedSpawnPos();
        BlockPos g = new BlockPos(sp.getX() + 260, lvl.getMaxBuildHeight() - 60, sp.getZ() + 200);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) lvl.setChunkForced((g.getX() >> 4) + dx, (g.getZ() >> 4) + dz, true);
        var luft = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int x = -5; x <= 5; x++) for (int z = -8; z <= 3; z++) {
            for (int y = 0; y <= 4; y++) lvl.setBlock(g.offset(x, y, z), luft, 2);
            lvl.setBlock(g.offset(x, -1, z), ((x + z) % 2 == 0 ? net.minecraft.world.level.block.Blocks.DARK_OAK_PLANKS
                    : net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS).defaultBlockState(), 2);
        }
        var fac = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
        // Richterbank: drei Pulte nebeneinander, Vorderseite zum Saal (Norden), dahinter eine Stufe
        for (int x = -1; x <= 1; x++) {
            lvl.setBlock(g.offset(x, 0, 0), de.niklasmetzger.crownscore.boerse.BoerseRegistry.RICHTERPULT.get().defaultBlockState()
                    .setValue(fac, net.minecraft.core.Direction.NORTH), 3);
            lvl.setBlock(g.offset(x, 0, 1), net.minecraft.world.level.block.Blocks.DARK_OAK_STAIRS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.SOUTH), 3);
        }
        lvl.setBlock(g.offset(-3, 0, 2), net.minecraft.world.level.block.Blocks.RED_BANNER.defaultBlockState(), 3);
        lvl.setBlock(g.offset(3, 0, 2), net.minecraft.world.level.block.Blocks.RED_BANNER.defaultBlockState(), 3);
        // Rednerpult im Saal, der Redner steht davor und schaut zum Richter
        lvl.setBlock(g.offset(0, 0, -3), de.niklasmetzger.crownscore.boerse.BoerseRegistry.REDNERPULT.get().defaultBlockState()
                .setValue(fac, net.minecraft.core.Direction.NORTH), 3);
        lvl.setDayTime(6000);
        admin.teleportTo(lvl, g.getX() + 2.2, g.getY() + 0.2, g.getZ() - 6.3, 20f, 18f);
        // Verhandlung mit Beispiel-Teilnehmern, Discord nur gespielt
        de.niklasmetzger.crownscore.gericht.GerichtService.zuruecksetzen();
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne = new de.niklasmetzger.crownscore.gericht.GerichtService.Buehne() {
            public boolean bereit() { return true; }
            public void starten(String t) { }
            public void beenden() { }
            public void sprecher(String id, boolean darf) { }
            public void melden(String t) { }
        };
        CrownsData d = CrownsData.get(server);
        UUID kl = UUID.nameUUIDFromBytes("demo-hansekaufmann".getBytes()), be = UUID.nameUUIDFromBytes("demo-dogenhaendler".getBytes()),
                ze = UUID.nameUUIDFromBytes("demo-zeuge".getBytes());
        server.getProfileCache().add(new GameProfile(kl, "Hansekaufmann"));
        server.getProfileCache().add(new GameProfile(be, "Dogenhaendler"));
        server.getProfileCache().add(new GameProfile(ze, "Lotsenmeister"));
        d.discord.put("900000000000000001", admin.getUUID());
        d.discord.put("900000000000000002", kl);
        d.discord.put("900000000000000003", be);
        d.discord.put("900000000000000004", ze);
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, "900000000000000001", "Niklas", false, false);
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, "900000000000000002", "hanse.kaufmann", false, false);
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, "900000000000000003", "doge_venedig", false, false);
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, "900000000000000004", "lotse", false, false);
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, "900000000000000005", "zuschauerin42", false, true);
        de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, "900000000000000006", "Kartograf", false, false);
        de.niklasmetzger.crownscore.gericht.GerichtService.eroeffnen(admin, "Hanse gegen Venedig: Raub einer Kogge vor Lübeck");
        de.niklasmetzger.crownscore.gericht.GerichtService.wort(admin, "d:900000000000000002", true);
        var redner = FakePlayerFactory.get(lvl, new GameProfile(be, "Dogenhaendler"));
        de.niklasmetzger.crownscore.gericht.GerichtService.melden(redner);
        UUID nurSpiel = UUID.nameUUIDFromBytes("demo-matrose".getBytes());
        server.getProfileCache().add(new GameProfile(nurSpiel, "Matrose_Jan"));
        de.niklasmetzger.crownscore.gericht.GerichtService.melden(FakePlayerFactory.get(lvl, new GameProfile(nurSpiel, "Matrose_Jan")));
    }

    /** Gericht mit Mitschreiber statt Discord-Bot: Richter, Verhandlung, Wort geben/entziehen, Wortmeldungen, Bloecke. */
    private void gericht(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Gericht");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        if (b == null) b = FakePlayerFactory.get(lvl, new GameProfile(B_ID, "TestBeta"));
        final String dA = "333333333333333333", dB = "444444444444444444", dGast = "555555555555555555";
        final List<String> log = new java.util.ArrayList<>();
        final var echt = de.niklasmetzger.crownscore.gericht.GerichtService.buehne;
        step("Aufbau", () -> {
            de.niklasmetzger.crownscore.gericht.GerichtService.zuruecksetzen();
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne = new de.niklasmetzger.crownscore.gericht.GerichtService.Buehne() {
                public boolean bereit() { return true; }
                public void starten(String t) { log.add("start:" + t); }
                public void beenden() { log.add("ende"); }
                public void sprecher(String id, boolean darf) { log.add((darf ? "wort:" : "stumm:") + id); }
                public void melden(String t) { log.add("melden"); }
            };
            CrownsData d = CrownsData.get(server);
            d.discord.put(dA, A_ID);
            d.discord.put(dB, B_ID);
            var gd = de.niklasmetzger.crownscore.gericht.GerichtData.get(server);
            gd.richter.remove(A_ID);
            gd.richter.remove(B_ID);
            check("Gericht: ohne Ernennung kein Richter", !de.niklasmetzger.crownscore.gericht.GerichtService.richter(a), "");
            String m = de.niklasmetzger.crownscore.gericht.GerichtService.eroeffnen(a, "Test");
            check("Gericht: Nicht-Richter darf nicht eroeffnen", m.startsWith("§c") && log.isEmpty(), m);
            gd.richter.add(A_ID);
            check("Gericht: ernannt = Richter", de.niklasmetzger.crownscore.gericht.GerichtService.richter(a), "");
            var gd2 = de.niklasmetzger.crownscore.gericht.GerichtData.load(gd.save(new net.minecraft.nbt.CompoundTag()));
            check("Gericht: Richter werden gespeichert", gd2.richter.contains(A_ID), "");
            String mel = de.niklasmetzger.crownscore.gericht.GerichtService.melden(b);
            check("Gericht: ohne Verhandlung keine Wortmeldung", mel.startsWith("§c"), mel);
        });
        step("Buehne und Eroeffnen", () -> {
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, dA, "AlphaDC", false, false);
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, dB, "BetaDC", false, false);
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne(server, dGast, "Gast", false, true);
            String m = de.niklasmetzger.crownscore.gericht.GerichtService.eroeffnen(a, "Anklage gegen Beta");
            check("Gericht: eroeffnet", m.startsWith("§a") && de.niklasmetzger.crownscore.gericht.GerichtService.offen(), m);
            check("Gericht: Buehne gestartet mit Titel", log.contains("start:Anklage gegen Beta"), log.toString());
            check("Gericht: Richter bekommt selbst das Wort", log.contains("wort:" + dA), log.toString());
            check("Gericht: Meldung in den Gerichtskanal", log.contains("melden"), log.toString());
            String zweit = de.niklasmetzger.crownscore.gericht.GerichtService.eroeffnen(a, "Noch eine");
            check("Gericht: nur eine Verhandlung gleichzeitig", zweit.startsWith("§c"), zweit);
            var e = de.niklasmetzger.crownscore.gericht.GerichtService.eintraege(server);
            check("Gericht: drei Teilnehmer", e.size() == 3, e.toString());
            check("Gericht: Sprecher zuerst, mit IGN und Discord-Name", e.get(0).sprecher() && !e.get(0).ign().isEmpty() && e.get(0).discord().equals("AlphaDC"), e.toString());
            check("Gericht: Hand gehoben = Wortmeldung, unverknuepft ohne IGN", e.get(1).meldung() && e.get(1).ign().isEmpty() && e.get(1).discord().equals("Gast"), e.toString());
        });
        step("Wort", () -> {
            log.clear();
            String mel = de.niklasmetzger.crownscore.gericht.GerichtService.melden(b);
            check("Gericht: B meldet sich", mel.startsWith("§a") && de.niklasmetzger.crownscore.gericht.GerichtService.meldungen().contains(B_ID), mel);
            String doppelt = de.niklasmetzger.crownscore.gericht.GerichtService.melden(b);
            check("Gericht: nicht doppelt melden", doppelt.startsWith("§7"), doppelt);
            String nichtRichter = de.niklasmetzger.crownscore.gericht.GerichtService.wort(b, "p:" + B_ID, true);
            check("Gericht: Nicht-Richter vergibt kein Wort", nichtRichter.startsWith("§c") && log.isEmpty(), nichtRichter);
            String w = de.niklasmetzger.crownscore.gericht.GerichtService.wort(a, "p:" + B_ID, true);
            check("Gericht: Wort an B ueber IGN", w.startsWith("§a") && log.contains("wort:" + dB), w + " " + log);
            check("Gericht: Meldung erledigt", !de.niklasmetzger.crownscore.gericht.GerichtService.meldungen().contains(B_ID), "");
            check("Gericht: B ist Sprecher", de.niklasmetzger.crownscore.gericht.GerichtService.buehnenTeilnehmer().get(dB).sprecher, "");
            String g = de.niklasmetzger.crownscore.gericht.GerichtService.wort(a, "d:" + dGast, true);
            check("Gericht: Wort an Gast ueber Discord-ID", g.startsWith("§a") && log.contains("wort:" + dGast), g);
            String ab = de.niklasmetzger.crownscore.gericht.GerichtService.zurueckziehen(b);
            check("Gericht: B gibt das Wort ab", ab.contains("abgegeben") && log.contains("stumm:" + dB), ab);
            log.clear();
            String alle = de.niklasmetzger.crownscore.gericht.GerichtService.alleEntziehen(a);
            check("Gericht: allen ausser dem Richter das Wort nehmen", log.contains("stumm:" + dGast) && !log.contains("stumm:" + dA), alle + " " + log);
        });
        step("Nicht auf der Buehne", () -> {
            log.clear();
            de.niklasmetzger.crownscore.gericht.GerichtService.buehneVerlassen(server, dB);
            de.niklasmetzger.crownscore.gericht.GerichtService.melden(b);
            var e = de.niklasmetzger.crownscore.gericht.GerichtService.eintraege(server);
            check("Gericht: Meldung im Spiel ohne Buehne steht in der Liste", e.stream().anyMatch(x -> x.schluessel().equals("p:" + B_ID) && x.discord().isEmpty() && x.meldung()), e.toString());
            String w = de.niklasmetzger.crownscore.gericht.GerichtService.wort(a, "p:" + B_ID, true);
            check("Gericht: Wort geht nur auf der Buehne", w.contains("nicht auf der Gerichts-Bühne") && log.isEmpty(), w);
            CrownsData.get(server).discord.remove(dB);
            String w2 = de.niklasmetzger.crownscore.gericht.GerichtService.wort(a, "p:" + B_ID, true);
            check("Gericht: ohne Verknuepfung Hinweis", w2.contains("nicht mit Discord verknüpft"), w2);
            String abl = de.niklasmetzger.crownscore.gericht.GerichtService.ablehnen(a, "p:" + B_ID);
            check("Gericht: Wortmeldung ablehnen", !de.niklasmetzger.crownscore.gericht.GerichtService.meldungen().contains(B_ID), abl);
        });
        step("Schliessen und Bloecke", () -> {
            log.clear();
            String m = de.niklasmetzger.crownscore.gericht.GerichtService.schliessen(a);
            check("Gericht: geschlossen", m.startsWith("§a") && !de.niklasmetzger.crownscore.gericht.GerichtService.offen() && log.contains("ende"), m + " " + log);
            String w = de.niklasmetzger.crownscore.gericht.GerichtService.wort(a, "d:" + dGast, true);
            check("Gericht: nach dem Schliessen kein Wort", w.startsWith("§c"), w);
            var rp = de.niklasmetzger.crownscore.boerse.BoerseRegistry.RICHTERPULT.get();
            var np = de.niklasmetzger.crownscore.boerse.BoerseRegistry.REDNERPULT.get();
            check("Gericht: Bloecke registriert", net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(rp).getPath().equals("richterpult")
                    && net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(np).getPath().equals("rednerpult"), "");
            check("Gericht: Bloecke haben Items", rp.asItem() != net.minecraft.world.item.Items.AIR && np.asItem() != net.minecraft.world.item.Items.AIR, "");
            var rezepte = server.getRecipeManager();
            check("Gericht: Rezepte da", rezepte.byKey(new net.minecraft.resources.ResourceLocation("crownscore", "richterpult")).isPresent()
                    && rezepte.byKey(new net.minecraft.resources.ResourceLocation("crownscore", "rednerpult")).isPresent(), "");
            // aufraeumen
            de.niklasmetzger.crownscore.gericht.GerichtService.zuruecksetzen();
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne = echt;
            CrownsData.get(server).discord.remove(dA);
            de.niklasmetzger.crownscore.gericht.GerichtData.get(server).richter.remove(A_ID);
        });
    }

    private void boerse(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Boerse");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        if (b == null) b = FakePlayerFactory.get(lvl, new GameProfile(B_ID, "TestBeta"));
        BlockPos sp = lvl.getSharedSpawnPos();
        BlockPos ankA = new BlockPos(sp.getX() + 40, lvl.getMaxBuildHeight() - 30, sp.getZ() + 40), truheA = ankA.east();
        BlockPos ankB = ankA.south(4), truheB = ankB.east();
        // Geld laeuft ueber Nationen-Anschluesse (Staatskasse), Money for Everyone kennt keine Fake-Spieler
        final String nkA = Nation.key("Boerse Alpha"), nkB = Nation.key("Boerse Beta");
        java.util.function.Function<String, Double> kasse = k -> de.niklasmetzger.crownscore.treasury.TreasuryService.stand(CrownsData.get(server), k);
        final double[] geld = new double[4];
        final long[] id = {0};
        step("Aufbau", () -> {
            lvl.setChunkForced(ankA.getX() >> 4, ankA.getZ() >> 4, true);
            for (BlockPos p : new BlockPos[]{ankA, truheA, ankB, truheB}) lvl.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            lvl.setBlock(ankA, de.niklasmetzger.crownscore.boerse.BoerseRegistry.INVENTAR.get().defaultBlockState(), 3);
            lvl.setBlock(ankB, de.niklasmetzger.crownscore.boerse.BoerseRegistry.INVENTAR.get().defaultBlockState(), 3);
            lvl.setBlock(truheA, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
            lvl.setBlock(truheB, net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState(), 3);
            for (var x : new Object[][]{{ankA, a}, {ankB, b}}) {
                var be = (de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity) lvl.getBlockEntity((BlockPos) x[0]);
                FakePlayer fp = (FakePlayer) x[1];
                be.besitzer = fp.getUUID();
                be.besitzerName = fp.getGameProfile().getName();
                be.nation = fp == a ? nkA : nkB;
            }
            CrownsData d = CrownsData.get(server);
            Nation x1 = new Nation("Boerse Alpha", "BOA");
            x1.chef = a.getUUID();
            Nation x2 = new Nation("Boerse Beta", "BOB");
            x2.chef = b.getUUID();
            d.nations.put(x1.key(), x1);
            d.nations.put(x2.key(), x2);
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(d, nkB, 100);
            var ca = (net.minecraft.world.Container) lvl.getBlockEntity(truheA);
            ca.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 64));
            ca.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 64));
            ca.setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 40));
            var cb = (net.minecraft.world.Container) lvl.getBlockEntity(truheB);
            cb.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 5));
            a.setPos(ankA.getX() + 0.5, ankA.getY() + 1, ankA.getZ() + 0.5);
            b.setPos(ankB.getX() + 0.5, ankB.getY() + 1, ankB.getZ() + 0.5);
            geld[0] = kasse.apply(nkA);
            geld[1] = kasse.apply(nkB);
            de.niklasmetzger.crownscore.boerse.BoerseService.oeffnen(a, (de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity) lvl.getBlockEntity(ankA));
            de.niklasmetzger.crownscore.boerse.BoerseService.oeffnen(b, (de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity) lvl.getBlockEntity(ankB));
            check("Boerse: Staatskasse B hat Geld", geld[1] >= 100, String.valueOf(geld[1]));
        });
        step("Angebot", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 3, 0, false, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT), 32, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(10, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 1))));
            check("Boerse: Angebot erstellt", m.contains("steht an der Börse"), m);
            check("Boerse: 96 Eisen in Treuhand (Truhe 32)", imKasten(truheA, net.minecraft.world.item.Items.IRON_INGOT) == 32, String.valueOf(imKasten(truheA, net.minecraft.world.item.Items.IRON_INGOT)));
            id[0] = bd.nextId - 1;
            String zuViel = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, false, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT), 64, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(5, net.minecraft.world.item.ItemStack.EMPTY, 0))));
            check("Boerse: mehr als im Lager geht nicht", zuViel.contains("nur 32"), zuViel);
        });
        step("Kaufen", () -> {
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b,
                    de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.annehmen(id[0], 2, 0));
            check("Boerse: gekauft", m.contains("Gekauft"), m);
            check("Boerse: B bekommt 64 Eisen", imKasten(truheB, net.minecraft.world.item.Items.IRON_INGOT) == 64, String.valueOf(imKasten(truheB, net.minecraft.world.item.Items.IRON_INGOT)));
            check("Boerse: B gibt 2 Smaragde", imKasten(truheB, net.minecraft.world.item.Items.EMERALD) == 3, String.valueOf(imKasten(truheB, net.minecraft.world.item.Items.EMERALD)));
            check("Boerse: A bekommt 2 Smaragde", imKasten(truheA, net.minecraft.world.item.Items.EMERALD) == 2, String.valueOf(imKasten(truheA, net.minecraft.world.item.Items.EMERALD)));
            check("Boerse: Staatskasse B zahlt 20", Math.abs(kasse.apply(nkB) - (geld[1] - 20)) < 0.01, kasse.apply(nkB) + " statt " + (geld[1] - 20));
            check("Boerse: Staatskasse A bekommt 20 (Gebuehr geht an sie selbst)", Math.abs(kasse.apply(nkA) - (geld[0] + 20)) < 0.01, kasse.apply(nkA) + " statt " + (geld[0] + 20));
            var au = de.niklasmetzger.crownscore.boerse.BoerseData.get(server).auftraege.get(id[0]);
            check("Boerse: 1 Los bleibt offen", au != null && au.lose == 1, au == null ? "weg" : String.valueOf(au.lose));
            String selbst = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a,
                    de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.annehmen(id[0], 1, 0));
            check("Boerse: eigenen Auftrag nicht annehmen", selbst.contains("eigener"), selbst);
        });
        step("Gebuehr pro Nation", () -> {
            Nation na = CrownsData.get(server).nations.get(nkA);
            double std = de.niklasmetzger.crownscore.config.CrownsConfig.BOERSE_GEBUEHR.get();
            double max = de.niklasmetzger.crownscore.config.CrownsConfig.BOERSE_GEBUEHR_MAX.get();
            check("Boerse: ohne eigenen Satz Server-Standard", Math.abs(de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, nkA) - Math.min(std, max)) < 1e-9, "");
            na.boersenGebuehr = 7.5;
            check("Boerse: eigener Satz der Nation", Math.abs(de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, nkA) - Math.min(7.5, max)) < 1e-9,
                    String.valueOf(de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, nkA)));
            check("Boerse: andere Nation unberuehrt", Math.abs(de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, nkB) - Math.min(std, max)) < 1e-9, "");
            na.boersenGebuehr = 1000;
            check("Boerse: Satz hoechstens gebuehrMax", de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, nkA) <= max + 1e-9, "");
            check("Boerse: ohne Nation keine Gebuehr", de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, null) == 0, "");
            var nbt = Nation.fromNbt(na.toNbt());
            check("Boerse: Satz wird gespeichert", nbt.boersenGebuehr == 1000, String.valueOf(nbt.boersenGebuehr));
            na.boersenGebuehr = -1;
            check("Boerse: alte Spielstaende ohne Satz = Standard", Nation.fromNbt(new net.minecraft.nbt.CompoundTag()).boersenGebuehr == -1, "");
        });
        step("Gesuch und liefern", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, true, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT), 16, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 3))));
            check("Boerse: Gesuch erstellt", m.contains("steht an der Börse"), m);
            check("Boerse: 3 Smaragde in Treuhand", imKasten(truheB, net.minecraft.world.item.Items.EMERALD) == 0, String.valueOf(imKasten(truheB, net.minecraft.world.item.Items.EMERALD)));
            long gid = bd.nextId - 1;
            String l = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a,
                    de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.annehmen(gid, 1, 0));
            check("Boerse: geliefert", l.contains("Geliefert"), l);
            check("Boerse: B bekommt 16 Gold", imKasten(truheB, net.minecraft.world.item.Items.GOLD_INGOT) == 16, String.valueOf(imKasten(truheB, net.minecraft.world.item.Items.GOLD_INGOT)));
            check("Boerse: A gibt 16 Gold", imKasten(truheA, net.minecraft.world.item.Items.GOLD_INGOT) == 24, String.valueOf(imKasten(truheA, net.minecraft.world.item.Items.GOLD_INGOT)));
            check("Boerse: A bekommt 3 Smaragde", imKasten(truheA, net.minecraft.world.item.Items.EMERALD) == 5, String.valueOf(imKasten(truheA, net.minecraft.world.item.Items.EMERALD)));
            check("Boerse: Gesuch erledigt", !bd.auftraege.containsKey(gid), "");
        });
        step("Preise zur Wahl", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            var ca = (net.minecraft.world.Container) lvl.getBlockEntity(truheA);
            ca.setItem(20, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64));
            var cb = (net.minecraft.world.Container) lvl.getBlockEntity(truheB);
            cb.setItem(20, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 10));
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 2, 0, false,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG), 32, java.util.List.of(
                            new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), 10),
                            new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(200, net.minecraft.world.item.ItemStack.EMPTY, 0))));
            check("Boerse: Angebot mit zwei Preisen", m.contains("steht an der Börse"), m);
            long hid = bd.nextId - 1;
            check("Boerse: zwei Preise gespeichert", bd.auftraege.get(hid) != null && bd.auftraege.get(hid).preise.size() == 2, "");
            double vorB = kasse.apply(nkB), vorA = kasse.apply(nkA);
            String k1 = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.annehmen(hid, 1, 0));
            check("Boerse: mit Diamanten gekauft", k1.contains("Gekauft") && imKasten(truheB, net.minecraft.world.item.Items.DIAMOND) == 0
                    && imKasten(truheA, net.minecraft.world.item.Items.DIAMOND) == 10 && imKasten(truheB, net.minecraft.world.item.Items.OAK_LOG) == 32, k1);
            check("Boerse: dabei kein Geld bewegt", Math.abs(kasse.apply(nkB) - vorB) < 0.01, kasse.apply(nkB) + "");
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(CrownsData.get(server), nkB, 200);
            String k2 = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.annehmen(hid, 1, 1));
            check("Boerse: mit Geld gekauft", k2.contains("Gekauft") && imKasten(truheB, net.minecraft.world.item.Items.OAK_LOG) == 64, k2);
            check("Boerse: 200 an Staatskasse A", Math.abs(kasse.apply(nkA) - (vorA + 200)) < 0.01, kasse.apply(nkA) + " statt " + (vorA + 200));
            check("Boerse: Angebot erledigt", !bd.auftraege.containsKey(hid), "");
            String g2 = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, true,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG), 1, java.util.List.of(
                            new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(1, net.minecraft.world.item.ItemStack.EMPTY, 0), new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(2, net.minecraft.world.item.ItemStack.EMPTY, 0))));
            check("Boerse: Gesuch nur mit einem Preis", g2.contains("nur eine Gegenleistung"), g2);
        });
        step("Verzauberungsbuch", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            var mending = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                    new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.MENDING, 1));
            var schaerfe = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                    new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 5));
            // Buch aus dem Amboss: gleiche Verzauberung, aber Reparaturkosten
            var ambossBuch = mending.copy();
            ambossBuch.getOrCreateTag().putInt("RepairCost", 1);
            check("Boerse: Amboss-Buch passt zum gesuchten", de.niklasmetzger.crownscore.boerse.BoerseNetz.passt(mending, ambossBuch), "");
            check("Boerse: anderes Buch passt nicht", !de.niklasmetzger.crownscore.boerse.BoerseNetz.passt(mending, schaerfe), "");
            var stufe2 = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                    new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 4));
            check("Boerse: andere Stufe passt nicht", !de.niklasmetzger.crownscore.boerse.BoerseNetz.passt(schaerfe, stufe2), "");
            check("Boerse: Name zeigt die Verzauberung", de.niklasmetzger.crownscore.boerse.BoerseNetz.anzeige(mending).getString().contains("("), de.niklasmetzger.crownscore.boerse.BoerseNetz.anzeige(mending).getString());
            var ca = (net.minecraft.world.Container) lvl.getBlockEntity(truheA);
            ca.setItem(21, ambossBuch.copy());
            ca.setItem(22, schaerfe.copy());
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(CrownsData.get(server), nkB, 50);
            double vorA = kasse.apply(nkA);
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, true,
                    mending.copy(), 1, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(30, net.minecraft.world.item.ItemStack.EMPTY, 0))));
            check("Boerse: Gesuch nach Reparatur-Buch", m.contains("steht an der Börse"), m);
            long gid = bd.nextId - 1;
            String l = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a, de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.annehmen(gid, 1, 0));
            check("Boerse: Amboss-Buch geliefert", l.contains("Geliefert"), l);
            check("Boerse: Reparatur-Buch weg, Schaerfe-Buch bleibt", ca.getItem(21).isEmpty() && ca.getItem(22).is(net.minecraft.world.item.Items.ENCHANTED_BOOK), ca.getItem(21) + " " + ca.getItem(22));
            var cb = (net.minecraft.world.Container) lvl.getBlockEntity(truheB);
            boolean angekommen = false;
            for (int i = 0; i < cb.getContainerSize(); i++) {
                if (de.niklasmetzger.crownscore.boerse.BoerseNetz.passt(mending, cb.getItem(i))) angekommen = true;
            }
            check("Boerse: B hat das Reparatur-Buch", angekommen, "");
            check("Boerse: A bekommt 30", Math.abs(kasse.apply(nkA) - (vorA + 30)) < 0.01, kasse.apply(nkA) + " statt " + (vorA + 30));
        });
        step("Zurueckziehen und Abholfach", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            // Truhe von A voll machen, damit die Rueckgabe ins Abholfach geht
            var ca = (net.minecraft.world.Container) lvl.getBlockEntity(truheA);
            for (int i = 0; i < ca.getContainerSize(); i++) if (ca.getItem(i).isEmpty()) ca.setItem(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a,
                    de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.einfach(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ZURUECKZIEHEN, id[0], 0));
            check("Boerse: zurueckgezogen", m.contains("zurückgezogen"), m);
            long eisenTruhe = imKasten(truheA, net.minecraft.world.item.Items.IRON_INGOT);
            long fach = bd.abholfach.getOrDefault("n:" + nkA, java.util.List.of()).stream().mapToLong(x -> x.anzahl).sum();
            check("Boerse: 32 Eisen zurueck (Truhe auf vorhandene Stapel, Rest Abholfach)", eisenTruhe + fach == 64, "Truhe " + eisenTruhe + ", Fach " + fach);
            for (int i = 0; i < ca.getContainerSize(); i++) if (ca.getItem(i).is(net.minecraft.world.item.Items.COBBLESTONE)) ca.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            if (fach > 0) {
                String ab = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(a,
                        de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.einfach(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ABHOLEN_LAGER, 0, 0));
                check("Boerse: Abholfach ins Lager", ab.contains("abgeholt") && imKasten(truheA, net.minecraft.world.item.Items.IRON_INGOT) == 64, ab);
            }
            check("Boerse: Auftrag weg", !bd.auftraege.containsKey(id[0]), "");
        });
        step("Ohne Lager", () -> {
            de.niklasmetzger.crownscore.boerse.BoerseService.ohneLager(b);
            String m = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, false, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT), 1, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(1, net.minecraft.world.item.ItemStack.EMPTY, 0))));
            check("Boerse: Angebot ohne Lager abgelehnt", m.contains("Anschluss"), m);
            de.niklasmetzger.crownscore.boerse.BoerseService.oeffnen(b, (de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity) lvl.getBlockEntity(ankA));
            String fremd = de.niklasmetzger.crownscore.boerse.BoerseService.ausfuehren(b, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, false, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT), 1, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(1, net.minecraft.world.item.ItemStack.EMPTY, 0))));
            check("Boerse: fremder Anschluss gibt kein Lager", fremd.contains("Anschluss"), fremd);
        });
        step("Aufraeumen", () -> {
            for (BlockPos p : new BlockPos[]{truheA, truheB}) {
                if (lvl.getBlockEntity(p) instanceof net.minecraft.world.Container c) c.clearContent();
            }
            for (BlockPos p : new BlockPos[]{ankA, truheA, ankB, truheB}) lvl.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            lvl.setChunkForced(ankA.getX() >> 4, ankA.getZ() >> 4, false);
            CrownsData.get(server).nations.remove(nkA);
            CrownsData.get(server).nations.remove(nkB);
            LOG.info("[CCTEST] Boerse fertig");
        });
    }

    private static net.minecraft.world.level.block.state.BlockState zustand(String id) {
        var b = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.tryParse(id));
        return b == null ? null : b.defaultBlockState();
    }

    private static net.minecraft.world.item.ItemStack ding(String id, int n) {
        var i = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(net.minecraft.resources.ResourceLocation.tryParse(id));
        return i == null ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(i, n);
    }

    /** Prueft ein Lager einer Mod ueber den Anschluss: Bestand, Einlagern, Entnehmen. */
    private void lagerPruefen(String was, BlockPos ank, boolean leerStart) {
        var be = lvl.getBlockEntity(ank);
        if (!(be instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity a1)) {
            check(was + ": Anschluss steht", false, String.valueOf(be));
            return;
        }
        var l = a1.lager();
        check(was + ": Lager bereit", l != null && l.bereit(), l == null ? "null" : l.beschreibung());
        if (l == null || !l.bereit()) return;
        var eisen = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
        long vorher = l.menge(eisen);
        long rest = l.einlagern(eisen, 100, false);
        check(was + ": 100 Eisen eingelagert", rest == 0, "Rest " + rest);
        check(was + ": Bestand +100", l.menge(eisen) == vorher + 100, l.menge(eisen) + " statt " + (vorher + 100));
        check(was + ": Simulation zaehlt 100", l.entnehmen(eisen, 100, true) == 100, String.valueOf(l.entnehmen(eisen, 100, true)));
        long raus = l.entnehmen(eisen, 30, false);
        check(was + ": 30 entnommen", raus == 30 && l.menge(eisen) == vorher + 70, raus + " / Bestand " + l.menge(eisen));
        check(was + ": im Bestand gelistet", l.bestand().stream().anyMatch(p -> p.proto.is(net.minecraft.world.item.Items.IRON_INGOT)), l.bestand().size() + " Posten");
        l.entnehmen(eisen, vorher + 70, false);
    }

    private void boerselager(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Boersenlager");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        BlockPos sp = lvl.getSharedSpawnPos();
        BlockPos o = new BlockPos(sp.getX() + 80, lvl.getMaxBuildHeight() - 40, sp.getZ() + 80);
        java.util.List<BlockPos> gesetzt = new java.util.ArrayList<>();
        java.util.function.BiConsumer<BlockPos, net.minecraft.world.level.block.state.BlockState> setze = (p, st) -> {
            lvl.setBlock(p, st, 3);
            gesetzt.add(p);
        };
        java.util.function.Consumer<BlockPos> besitz = p -> {
            if (lvl.getBlockEntity(p) instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity x) {
                x.besitzer = A_ID;
                x.besitzerName = "TestAlpha";
            }
        };
        step("Aufbau", () -> {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) lvl.setChunkForced((o.getX() >> 4) + dx, (o.getZ() >> 4) + dz, true);
            // ME: Anschluss, Kreativ-Energiezelle, Laufwerk mit 1k-Zelle
            if (net.minecraftforge.fml.ModList.get().isLoaded("ae2")) {
                BlockPos m = o;
                setze.accept(m, de.niklasmetzger.crownscore.boerse.BoerseMe.BLOCK.get().defaultBlockState());
                besitz.accept(m);
                setze.accept(m.east(), zustand("ae2:creative_energy_cell"));
                setze.accept(m.west(), zustand("ae2:drive"));
                if (lvl.getBlockEntity(m.west()) instanceof appeng.blockentity.storage.DriveBlockEntity dr) {
                    dr.getInternalInventory().setItemDirect(0, ding("ae2:item_storage_cell_1k", 1));
                }
            }
            // QIO: Anschluss neben einem Drive Array mit Laufwerk und privater Frequenz von TestAlpha
            if (net.minecraftforge.fml.ModList.get().isLoaded("mekanism")) {
                BlockPos q = o.south(6);
                setze.accept(q, de.niklasmetzger.crownscore.boerse.BoerseQio.BLOCK.get().defaultBlockState());
                besitz.accept(q);
                setze.accept(q.west(), zustand("mekanism:qio_drive_array"));
                if (lvl.getBlockEntity(q.west()) instanceof mekanism.common.tile.base.TileEntityMekanism t) {
                    t.getFrequencyComponent().setFrequencyFromData(mekanism.common.lib.frequency.FrequencyType.QIO,
                            new mekanism.common.lib.frequency.Frequency.FrequencyIdentity("Boersetest", false), A_ID);
                    var slots = t.getInventorySlots(null);
                    if (!slots.isEmpty()) slots.get(0).setStack(ding("mekanism:qio_drive_base", 1));
                    LOG.info("[CCTEST] QIO: {} Slots im Drive Array", slots.size());
                }
                // zweiter Anschluss, der jemand anderem gehoert: darf die private Frequenz nicht nutzen
                setze.accept(q.east().east(), zustand("mekanism:qio_drive_array"));
                if (lvl.getBlockEntity(q.east().east()) instanceof mekanism.common.tile.base.TileEntityMekanism t) {
                    t.getFrequencyComponent().setFrequencyFromData(mekanism.common.lib.frequency.FrequencyType.QIO,
                            new mekanism.common.lib.frequency.Frequency.FrequencyIdentity("Boersetest", false), A_ID);
                }
                setze.accept(q.east().east().east(), de.niklasmetzger.crownscore.boerse.BoerseQio.BLOCK.get().defaultBlockState());
                if (lvl.getBlockEntity(q.east().east().east()) instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity x) {
                    x.besitzer = B_ID;
                    x.besitzerName = "TestBeta";
                }
            }
            // Create: Truhe <- Packager (Osten) mit Stock Link oben, Anschluss daneben
            if (net.minecraftforge.fml.ModList.get().isLoaded("create")) {
                BlockPos c = o.south(12);
                setze.accept(c.west(), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
                var pk = zustand("create:packager");
                if (pk != null) {
                    pk = pk.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.EAST);
                    setze.accept(c, pk);
                }
                var sl = zustand("create:stock_link");
                if (sl != null && sl.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE)) {
                    sl = sl.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE,
                            net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
                }
                setze.accept(c.above(), sl);
                setze.accept(c.above().east(), de.niklasmetzger.crownscore.boerse.BoerseCreate.BLOCK.get().defaultBlockState());
                besitz.accept(c.above().east());
            }
        });
        stepWait(40, "Create-Netz verbinden", () -> {
            if (!net.minecraftforge.fml.ModList.get().isLoaded("create")) return;
            BlockPos c = o.south(12);
            if (lvl.getBlockEntity(c.above()) instanceof com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity link) {
                link.placedBy = A_ID;
                var b = com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(link,
                        com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.TYPE);
                if (b != null) {
                    b.freqId = UUID.nameUUIDFromBytes("boersetest".getBytes());
                    com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.keepAlive(b);
                }
                check("Create: Stock Link mit Netz", b != null, "");
            } else {
                check("Create: Stock Link steht", false, String.valueOf(lvl.getBlockEntity(c.above())));
            }
        });
        stepWait(120, "Netze hochfahren lassen", () -> LOG.info("[CCTEST] warte auf ME-Kanaele und Create-Packager"));
        if (net.minecraftforge.fml.ModList.get().isLoaded("ae2")) step("ME-Lager", () -> lagerPruefen("ME", o, true));
        if (net.minecraftforge.fml.ModList.get().isLoaded("mekanism")) step("QIO-Lager", () -> {
            lagerPruefen("QIO", o.south(6), true);
            var fremd = lvl.getBlockEntity(o.south(6).east().east().east());
            if (fremd instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity x) {
                var l = x.lager();
                check("QIO: fremde private Frequenz gesperrt", l != null && !l.bereit() && l.beschreibung().contains("jemand anderem"), l == null ? "null" : l.beschreibung());
            }
        });
        if (net.minecraftforge.fml.ModList.get().isLoaded("create")) step("Create-Lager", () -> lagerPruefen("Create", o.south(12).above().east(), true));
        step("Aufraeumen", () -> {
            java.util.Collections.reverse(gesetzt);
            for (BlockPos p : gesetzt) {
                if (lvl.getBlockEntity(p) instanceof net.minecraft.world.Container c) c.clearContent();
                lvl.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) lvl.setChunkForced((o.getX() >> 4) + dx, (o.getZ() >> 4) + dz, false);
            LOG.info("[CCTEST] Boersenlager fertig");
        });
    }

    private BlockPos demoOrt;

    /** Ausstellung fuer Screenshots: vier Anschluesse, Lager mit Ware, Beispiel-Auftraege von zwei Demo-Nationen. */
    private void boerseDemo(MinecraftServer srv, net.minecraft.server.level.ServerPlayer admin, boolean oeffnen) {
        server = srv;
        lvl = srv.overworld();
        if (oeffnen) {
            if (demoOrt != null && lvl.getBlockEntity(demoOrt) instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity be) {
                de.niklasmetzger.crownscore.boerse.BoerseService.oeffnen(admin, be);
            }
            return;
        }
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        if (b == null) b = FakePlayerFactory.get(lvl, new GameProfile(B_ID, "TestBeta"));
        BlockPos sp = lvl.getSharedSpawnPos();
        BlockPos d = new BlockPos(sp.getX() + 200, lvl.getMaxBuildHeight() - 60, sp.getZ() + 200);
        // Blick nach Sueden: +x liegt links. Von links nach rechts: allgemein (x=9), ME (6), QIO (3), Create (0)
        BlockPos allg = d.east(9);
        demoOrt = allg;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) lvl.setChunkForced((d.getX() >> 4) + dx, (d.getZ() >> 4) + dz, true);
        var luft = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        // Reste frueherer Laeufe: Behaelter leeren (sonst fallen die Sachen heraus) und herumliegende Items entfernen
        for (int x = -3; x <= 13; x++) for (int z = -9; z <= 4; z++) for (int y = -6; y <= 4; y++) {
            if (lvl.getBlockEntity(d.offset(x, y, z)) instanceof net.minecraft.world.Container c) c.clearContent();
        }
        for (int x = -3; x <= 13; x++) for (int z = -9; z <= 4; z++) {
            for (int y = -6; y <= 4; y++) lvl.setBlock(d.offset(x, y, z), luft, 2);
            lvl.setBlock(d.offset(x, -1, z), ((x + z) % 2 == 0 ? net.minecraft.world.level.block.Blocks.POLISHED_ANDESITE
                    : net.minecraft.world.level.block.Blocks.SMOOTH_STONE).defaultBlockState(), 2);
        }
        lvl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(d.offset(-5, -8, -11), d.offset(15, 8, 6)))
                .forEach(net.minecraft.world.entity.Entity::discard);
        java.util.function.BiConsumer<BlockPos, UUID> besitz = (p, id) -> {
            if (lvl.getBlockEntity(p) instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity x) {
                x.besitzer = id;
                x.besitzerName = id.equals(admin.getUUID()) ? admin.getGameProfile().getName() : "Demo";
            }
        };
        java.util.function.BiConsumer<BlockPos, net.minecraft.world.item.ItemStack[]> fuellen = (p, st) -> {
            if (lvl.getBlockEntity(p) instanceof net.minecraft.world.Container c) for (int i = 0; i < st.length; i++) c.setItem(i, st[i]);
        };
        var I = new Object() {
            net.minecraft.world.item.ItemStack s(net.minecraft.world.item.Item it, int n) {
                return new net.minecraft.world.item.ItemStack(it, n);
            }
        };
        // 1) allgemeiner Anschluss mit Truhe
        lvl.setBlock(allg, de.niklasmetzger.crownscore.boerse.BoerseRegistry.INVENTAR.get().defaultBlockState(), 3);
        besitz.accept(allg, admin.getUUID());
        lvl.setBlock(allg.south(), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        fuellen.accept(allg.south(), new net.minecraft.world.item.ItemStack[]{
                I.s(net.minecraft.world.item.Items.WHEAT, 64), I.s(net.minecraft.world.item.Items.WHEAT, 64), I.s(net.minecraft.world.item.Items.WHEAT, 64),
                I.s(net.minecraft.world.item.Items.GOLD_INGOT, 50), I.s(net.minecraft.world.item.Items.DIAMOND, 30), I.s(net.minecraft.world.item.Items.OAK_LOG, 64),
                I.s(net.minecraft.world.item.Items.SPRUCE_LOG, 64), I.s(net.minecraft.world.item.Items.IRON_INGOT, 64), I.s(net.minecraft.world.item.Items.COPPER_INGOT, 64),
                I.s(net.minecraft.world.item.Items.BREAD, 32), I.s(net.minecraft.world.item.Items.REDSTONE, 64), I.s(net.minecraft.world.item.Items.EMERALD, 12),
                I.s(net.minecraft.world.item.Items.LEATHER, 20), I.s(net.minecraft.world.item.Items.GUNPOWDER, 40), I.s(net.minecraft.world.item.Items.COAL, 64)});
        // 2) ME
        if (net.minecraftforge.fml.ModList.get().isLoaded("ae2")) {
            BlockPos m = d.east(6);
            lvl.setBlock(m, de.niklasmetzger.crownscore.boerse.BoerseMe.BLOCK.get().defaultBlockState(), 3);
            besitz.accept(m, admin.getUUID());
            lvl.setBlock(m.south(), zustand("ae2:drive"), 3);
            lvl.setBlock(m.south().south(), zustand("ae2:creative_energy_cell"), 3);
            if (lvl.getBlockEntity(m.south()) instanceof appeng.blockentity.storage.DriveBlockEntity dr) {
                dr.getInternalInventory().setItemDirect(0, ding("ae2:item_storage_cell_4k", 1));
            }
        }
        // 3) QIO
        if (net.minecraftforge.fml.ModList.get().isLoaded("mekanism")) {
            BlockPos q = d.east(3);
            lvl.setBlock(q, de.niklasmetzger.crownscore.boerse.BoerseQio.BLOCK.get().defaultBlockState(), 3);
            besitz.accept(q, admin.getUUID());
            lvl.setBlock(q.south(), zustand("mekanism:qio_drive_array"), 3);
            if (lvl.getBlockEntity(q.south()) instanceof mekanism.common.tile.base.TileEntityMekanism t) {
                t.getFrequencyComponent().setFrequencyFromData(mekanism.common.lib.frequency.FrequencyType.QIO,
                        new mekanism.common.lib.frequency.Frequency.FrequencyIdentity("Kontor", false), admin.getUUID());
                var slots = t.getInventorySlots(null);
                if (!slots.isEmpty()) slots.get(0).setStack(ding("mekanism:qio_drive_base", 1));
            }
        }
        // 4) Create: Truhe hinten, Packager schaut nach vorn, Stock Link oben, Anschluss davor auf einem Gehaeuse
        if (net.minecraftforge.fml.ModList.get().isLoaded("create")) {
            BlockPos c = d;
            lvl.setBlock(c.south(2), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
            fuellen.accept(c.south(2), new net.minecraft.world.item.ItemStack[]{I.s(net.minecraft.world.item.Items.ANDESITE, 64), I.s(net.minecraft.world.item.Items.IRON_NUGGET, 64)});
            var pk = zustand("create:packager");
            if (pk != null) lvl.setBlock(c.south(), pk.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.NORTH), 3);
            var sl = zustand("create:stock_link");
            if (sl != null) {
                sl = sl.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
                lvl.setBlock(c.south().above(), sl, 3);
            }
            lvl.setBlock(c, zustand("create:andesite_casing"), 3);
            lvl.setBlock(c.above(), de.niklasmetzger.crownscore.boerse.BoerseCreate.BLOCK.get().defaultBlockState(), 3);
            besitz.accept(c.above(), admin.getUUID());
            if (lvl.getBlockEntity(c.south().above()) instanceof com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity link) {
                link.placedBy = admin.getUUID();
                var bh = com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(link,
                        com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.TYPE);
                if (bh != null) {
                    bh.freqId = UUID.nameUUIDFromBytes(("demo" + admin.getUUID()).getBytes());
                    com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.keepAlive(bh);
                }
            }
        }
        // Demo-Nationen mit eigenem Lager unter der Plattform
        CrownsData cd = CrownsData.get(server);
        var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
        bd.auftraege.clear();
        String[][] nat = {{"Hanse", "HAN"}, {"Venedig", "VEN"}};
        // eigene Demo-Spieler, damit TestAlpha/TestBeta fuer die anderen Suiten ohne Nation bleiben
        FakePlayer[] chefs = {FakePlayerFactory.get(lvl, new GameProfile(UUID.nameUUIDFromBytes("demo-hanse".getBytes()), "Hansekaufmann")),
                FakePlayerFactory.get(lvl, new GameProfile(UUID.nameUUIDFromBytes("demo-venedig".getBytes()), "Dogenhaendler"))};
        FakePlayer da = chefs[0], db = chefs[1];
        for (int i = 0; i < 2; i++) {
            Nation n = new Nation(nat[i][0], nat[i][1]);
            n.chef = chefs[i].getUUID();
            n.mitglieder.put(chefs[i].getUUID(), chefs[i].getGameProfile().getName());
            cd.nations.put(n.key(), n);
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(cd, n.key(), 5000);
            BlockPos u = d.offset(i * 4, -5, 0);
            lvl.setBlock(u, de.niklasmetzger.crownscore.boerse.BoerseRegistry.INVENTAR.get().defaultBlockState(), 3);
            besitz.accept(u, chefs[i].getUUID());
            if (lvl.getBlockEntity(u) instanceof de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity x) x.nation = n.key();
            lvl.setBlock(u.south(), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
            fuellen.accept(u.south(), i == 0
                    ? new net.minecraft.world.item.ItemStack[]{I.s(net.minecraft.world.item.Items.OAK_LOG, 64), I.s(net.minecraft.world.item.Items.OAK_LOG, 64),
                    I.s(net.minecraft.world.item.Items.OAK_LOG, 64), I.s(net.minecraft.world.item.Items.IRON_INGOT, 64), I.s(net.minecraft.world.item.Items.DIAMOND, 4)}
                    : new net.minecraft.world.item.ItemStack[]{I.s(net.minecraft.world.item.Items.EMERALD, 64), I.s(net.minecraft.world.item.Items.GLASS, 64),
                    I.s(net.minecraft.world.item.Items.DIAMOND, 10)});
            chefs[i].setPos(u.getX() + 0.5, u.getY() + 1, u.getZ() + 0.5);
            de.niklasmetzger.crownscore.boerse.BoerseService.oeffnen(chefs[i], (de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity) lvl.getBlockEntity(u));
        }
        cd.setDirty();
        java.util.function.BiFunction<FakePlayer, de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion, String> mach = de.niklasmetzger.crownscore.boerse.BoerseService::ausfuehren;
        var E = net.minecraft.world.item.ItemStack.EMPTY;
        LOG.info("[CCTEST] Demo: {}", mach.apply(da, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 3, 0, false,
                I.s(net.minecraft.world.item.Items.OAK_LOG, 1), 64, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(0, I.s(net.minecraft.world.item.Items.DIAMOND, 1), 10),
                new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(200, E, 0)))));
        LOG.info("[CCTEST] Demo: {}", mach.apply(da, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 2, 0, false,
                I.s(net.minecraft.world.item.Items.IRON_INGOT, 1), 32, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(150, E, 0)))));
        LOG.info("[CCTEST] Demo: {}", mach.apply(db, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 4, 0, false,
                I.s(net.minecraft.world.item.Items.EMERALD, 1), 16, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(0, I.s(net.minecraft.world.item.Items.GOLD_INGOT, 1), 12)))));
        LOG.info("[CCTEST] Demo: {}", mach.apply(db, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, false,
                I.s(net.minecraft.world.item.Items.GLASS, 1), 64, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(45.5, E, 0),
                new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(0, I.s(net.minecraft.world.item.Items.COAL, 1), 32)))));
        LOG.info("[CCTEST] Demo: {}", mach.apply(db, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 5, 0, true,
                I.s(net.minecraft.world.item.Items.WHEAT, 1), 64, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(80, E, 0)))));
        LOG.info("[CCTEST] Demo: {}", mach.apply(da, new de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion(de.niklasmetzger.crownscore.boerse.BoerseNetz.Aktion.ERSTELLEN, 0, 1, 0, true,
                I.s(net.minecraft.world.item.Items.GOLD_INGOT, 1), 8, java.util.List.of(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(0, I.s(net.minecraft.world.item.Items.DIAMOND, 1), 2)))));
        // Spieler vor die Ausstellung stellen, Blick auf die Anschluesse
        admin.teleportTo(lvl, d.getX() + 5.5, d.getY() + 1.2, d.getZ() - 6.5, 0f, 22f);
        lvl.setDayTime(6000);
    }

    private void navi(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Navi");
        double bpg = de.niklasmetzger.crownscore.world.WorldMap.blocksPerDegree();
        java.util.function.BiFunction<Double, Double, double[]> ort = (lon, lat) -> new double[]{lon * bpg, -lat * bpg};
        // Strecke zwischen zwei Punkten nur ueber Meer?
        java.util.function.BiPredicate<int[], int[]> nass = (p, q) -> {
            double len = Math.hypot(q[0] - p[0], q[1] - p[1]);
            int n = Math.max(1, (int) (len / 4));
            for (int i = 0; i <= n; i++) {
                double x = p[0] + (q[0] - p[0]) * (double) i / n, z = p[1] + (q[1] - p[1]) * (double) i / n;
                if (!de.niklasmetzger.crownscore.world.SeeRoute.meer(de.niklasmetzger.crownscore.world.WorldMap.feldI(x),
                        de.niklasmetzger.crownscore.world.WorldMap.feldJ(z))) return false;
            }
            return true;
        };
        java.util.function.Function<de.niklasmetzger.crownscore.world.SeeRoute.Ergebnis, String> nurMeer = r -> {
            var pts = r.punkte();
            for (int i = 1; i + 2 < pts.size(); i++) if (!nass.test(pts.get(i), pts.get(i + 1))) return "Stueck " + i + " ueber Land";
            return "";
        };
        step("Hamburg - New York", () -> {
            double[] a1 = ort.apply(9.99, 53.55), b1 = ort.apply(-74.0, 40.7);
            long t0 = System.currentTimeMillis();
            var r = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], b1[0], b1[1]);
            long ms = System.currentTimeMillis() - t0;
            check("Navi: Route Hamburg - New York gefunden", r.fehler() == null, r.fehler());
            if (r.fehler() != null) return;
            check("Navi: Laenge plausibel (11500-14500, Luftlinie auf der Karte 11600)", r.laenge() > 11500 && r.laenge() < 14500, String.format("%.0f Bloecke, %d Punkte, %d ms", r.laenge(), r.punkte().size(), ms));
            check("Navi: Strecken nur ueber Meer", nurMeer.apply(r).isEmpty(), nurMeer.apply(r));
            check("Navi: unter 15 s", ms < 15000, ms + " ms");
            check("Navi: geglaettet (unter 80 Punkte)", r.punkte().size() < 80, String.valueOf(r.punkte().size()));
            StringBuilder sb = new StringBuilder();
            for (int[] p : r.punkte()) sb.append(String.format(java.util.Locale.ROOT, " (%.1f %.1f)", de.niklasmetzger.crownscore.world.WorldMap.lon(p[0]), de.niklasmetzger.crownscore.world.WorldMap.lat(p[1])));
            LOG.info("[CCTEST] Route HH-NY:{}", sb);
        });
        step("Hamburg - Piraeus (Gibraltar)", () -> {
            double[] a1 = ort.apply(9.99, 53.55), b1 = ort.apply(23.62, 37.94);
            long t0 = System.currentTimeMillis();
            var r = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], b1[0], b1[1]);
            long ms = System.currentTimeMillis() - t0;
            check("Navi: Route Hamburg - Piraeus gefunden", r.fehler() == null, r.fehler());
            if (r.fehler() != null) return;
            boolean gib = false;
            for (int[] p : r.punkte()) {
                double lon = de.niklasmetzger.crownscore.world.WorldMap.lon(p[0]), lat = de.niklasmetzger.crownscore.world.WorldMap.lat(p[1]);
                if (lon > -8 && lon < -3 && lat > 34.5 && lat < 37.5) gib = true;
            }
            check("Navi: durch die Strasse von Gibraltar", gib, String.format("%.0f Bloecke, %d Punkte, %d ms", r.laenge(), r.punkte().size(), ms));
            check("Navi: Strecken nur ueber Meer (Mittelmeer)", nurMeer.apply(r).isEmpty(), nurMeer.apply(r));
        });
        step("Kurz an der Kueste", () -> {
            double[] a1 = ort.apply(-1.6, 49.65), b1 = ort.apply(-1.1, 50.75); // Cherbourg - Portsmouth
            var r = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], b1[0], b1[1]);
            check("Navi: Aermelkanal", r.fehler() == null && r.laenge() < 400, r.fehler() == null ? String.format("%.0f Bloecke", r.laenge()) : r.fehler());
        });
        step("Ohne Meer", () -> {
            double[] a1 = ort.apply(37.6, 55.75), b1 = ort.apply(-74.0, 40.7);
            var r = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], b1[0], b1[1]);
            check("Navi: Moskau hat kein Meer", r.fehler() != null && r.fehler().contains("kein Meer"), r.fehler());
            var r2 = de.niklasmetzger.crownscore.world.SeeRoute.suchen(b1[0], b1[1], b1[0] + 3, b1[1]);
            check("Navi: schon am Ziel", r2.fehler() != null && r2.fehler().contains("am Ziel"), r2.fehler());
        });
        step("Ostsee und Schwarzes Meer", () -> {
            double[] a1 = ort.apply(10.13, 54.33), b1 = ort.apply(24.75, 59.45), c1 = ort.apply(30.73, 46.48); // Kiel, Tallinn, Odessa
            var r = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], b1[0], b1[1]);
            check("Navi: Kiel - Tallinn", r.fehler() == null, r.fehler() == null ? String.format("%.0f Bloecke", r.laenge()) : r.fehler());
            var r2 = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], c1[0], c1[1]);
            check("Navi: Kiel - Odessa (Oeresund, Gibraltar, Bosporus)", r2.fehler() == null,
                    r2.fehler() == null ? String.format("%.0f Bloecke, %d Punkte", r2.laenge(), r2.punkte().size()) : r2.fehler());
            if (r2.fehler() == null) check("Navi: Kiel - Odessa nur ueber Meer", nurMeer.apply(r2).isEmpty(), nurMeer.apply(r2));
            var r3 = de.niklasmetzger.crownscore.world.SeeRoute.suchen(a1[0], a1[1], ort.apply(51.0, 41.0)[0], ort.apply(51.0, 41.0)[1]);
            check("Navi: Kaspisches Meer nicht erreichbar", r3.fehler() != null, r3.fehler());
        });
        step("Ende", () -> LOG.info("[CCTEST] Navi fertig"));
    }

    private void discord(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Discord");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        step("Befehlsliste", () -> {
            var defs = de.niklasmetzger.crownscore.discord.DiscordBot.befehlsListe();
            check("Discord: 22 Befehle", defs.size() == 22, String.valueOf(defs.size()));
            java.util.Set<String> namen = new java.util.HashSet<>();
            for (var e : defs) {
                var o = e.getAsJsonObject();
                String n = o.get("name").getAsString();
                namen.add(n);
                check("Discord: Name " + n + " gueltig", n.matches("[a-z]{1,32}"), n);
                check("Discord: Beschreibung " + n + " hoechstens 100 Zeichen", o.get("description").getAsString().length() <= 100, "");
                if (o.has("options")) {
                    boolean optional = false, ok = true;
                    for (var x : o.getAsJsonArray("options")) {
                        boolean pflicht = x.getAsJsonObject().get("required").getAsBoolean();
                        if (pflicht && optional) ok = false;
                        if (!pflicht) optional = true;
                    }
                    check("Discord: " + n + " Pflichtoptionen zuerst", ok, "");
                }
            }
            check("Discord: Namen eindeutig", namen.size() == defs.size(), "");
        });
        step("Verknuepfen", () -> {
            CrownsData d = CrownsData.get(server);
            d.discord.remove("111111111111111111");
            String err = de.niklasmetzger.crownscore.discord.DiscordBot.verknuepfen(server, a, "FALSCH");
            check("Discord: falscher Code abgelehnt", err != null, err);
            String code = de.niklasmetzger.crownscore.discord.DiscordBot.neuerCode("111111111111111111");
            check("Discord: Code hat 6 Zeichen", code.length() == 6, code);
            err = de.niklasmetzger.crownscore.discord.DiscordBot.verknuepfen(server, a, code.toLowerCase(java.util.Locale.ROOT));
            check("Discord: Code verknuepft (auch klein geschrieben)", err == null && A_ID.equals(d.discord.get("111111111111111111")), err);
            err = de.niklasmetzger.crownscore.discord.DiscordBot.verknuepfen(server, a, code);
            check("Discord: Code nur einmal gueltig", err != null, err);
            String zweiter = de.niklasmetzger.crownscore.discord.DiscordBot.neuerCode("222222222222222222");
            de.niklasmetzger.crownscore.discord.DiscordBot.verknuepfen(server, a, zweiter);
            check("Discord: Kontowechsel loest die alte Verknuepfung", !d.discord.containsKey("111111111111111111")
                    && A_ID.equals(d.discord.get("222222222222222222")), String.valueOf(d.discord));
        });
        step("Speichern", () -> {
            CrownsData d = CrownsData.get(server);
            d.kontoStand.put(A_ID, new double[]{123.5, 42});
            d.offeneZahlungen.put(A_ID, 7.0);
            d.discordRollen.put("testnation", "333");
            var neu = CrownsData.load(d.save(new net.minecraft.nbt.CompoundTag()));
            check("Discord: Verknuepfung wird gespeichert", A_ID.equals(neu.discord.get("222222222222222222")), "");
            check("Discord: Kontostand wird gespeichert", neu.kontoStand.containsKey(A_ID) && neu.kontoStand.get(A_ID)[0] == 123.5, "");
            check("Discord: offene Zahlung wird gespeichert", Double.valueOf(7.0).equals(neu.offeneZahlungen.get(A_ID)), "");
            check("Discord: Rolle wird gespeichert", "333".equals(neu.discordRollen.get("testnation")), "");
            d.kontoStand.remove(A_ID);
            d.offeneZahlungen.remove(A_ID);
            d.discordRollen.remove("testnation");
            check("Discord: trennen", de.niklasmetzger.crownscore.discord.DiscordBot.trennen(server, A_ID) && !d.discord.containsValue(A_ID), "");
            d.setDirty();
        });
        step("Kartenbild", () -> {
            try {
                byte[] png = de.niklasmetzger.crownscore.discord.DiscordBot.kartenPng(server);
                var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
                check("Discord: Karte ist ein PNG mit 1600 Pixeln Breite", img != null && img.getWidth() == 1600, img == null ? "kein Bild" : img.getWidth() + "x" + img.getHeight());
                check("Discord: Karte unter 8 MB", png.length < 8_000_000, png.length + " Bytes");
            } catch (Exception e) {
                check("Discord: Karte gezeichnet", false, e.toString());
            }
        });
    }

    private void staedte(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Staedte");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        double bpg = de.niklasmetzger.crownscore.world.WorldMap.blocksPerDegree();
        UUID jorBuerger = UUID.fromString("00000000-0000-0000-0000-0000000004a0");
        final boolean[] online = {de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGER_ONLINE.get()};
        final boolean[] recht = {de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.get()};
        final long[] gegruendet = {0};
        final de.niklasmetzger.crownscore.data.War[] krieg = {null};
        final List<BlockPos> gesetzt = new java.util.ArrayList<>();
        final net.minecraft.world.entity.Entity[] gekauft = {null};
        // Betten und Glocke an einer Stelle aufbauen, Spieler in die Mitte stellen
        java.util.function.BiFunction<Double, Double, BlockPos> dorf = (lon, lat) -> {
            int x = (int) Math.floor(lon * bpg), z = (int) Math.floor(-lat * bpg);
            lvl.getChunk(x >> 4, z >> 4);
            lvl.setChunkForced(x >> 4, z >> 4, true);
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 3;
            for (int i = 0; i < 10; i++) {
                BlockPos foot = new BlockPos(x - 10 + i * 2, y, z + 4), head = foot.south();
                var bed = net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.SOUTH);
                lvl.setBlock(foot, bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 2);
                lvl.setBlock(head, bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2);
                gesetzt.add(foot);
                gesetzt.add(head);
            }
            BlockPos glocke = new BlockPos(x + 2, y, z);
            lvl.setBlock(glocke, net.minecraft.world.level.block.Blocks.BELL.defaultBlockState(), 2);
            gesetzt.add(glocke);
            a.setPos(x + 0.5, y, z + 0.5);
            return new BlockPos(x, y, z);
        };
        step("Vorbereitung", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU"), jor = nat("JOR");
            // Testspieler aus allen Nationen loesen (Reste abgebrochener Laeufe)
            for (Nation x : d.nations.values()) {
                x.mitglieder.remove(A_ID);
                x.beamte.remove(A_ID);
                if (A_ID.equals(x.chef)) x.chef = null;
            }
            sau.mitglieder.put(A_ID, "TestAlpha");
            sau.chef = A_ID;
            jor.mitglieder.put(jorBuerger, "Testbuerger_JOR");
            gegruendet[0] = jor.gegruendet;
            jor.gegruendet = 0;
            d.staedte.removeIf(s -> s.name.startsWith("Test"));
            d.besatzungen.clear();
            d.landSperre.clear();
            d.villagerGekauft.remove(sau.key());
            d.villagerNachfrage.remove(sau.key());
            for (Nation n : d.nations.values()) if (n != jor) n.laender.remove("JOR");
            jor.laender.add("JOR");
            check("Staedte: Saudi-Arabien hat am Anfang keine Stadt", de.niklasmetzger.crownscore.handel.StadtService.anzahl(d, sau.key()) == 0, "");
        });
        step("Antrag Riad", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            dorf.apply(46.72, 24.69);
            var pr = de.niklasmetzger.crownscore.handel.StadtService.pruefen(a, sau);
            check("Stadt: 10 Betten gezaehlt", pr.betten() == 10, String.valueOf(pr.betten()));
            check("Stadt: Glocke gefunden", pr.glocke(), "");
            String err = de.niklasmetzger.crownscore.handel.StadtService.gruenden(a, sau, "Testriad");
            check("Stadt: Antrag gestellt", err == null, err);
            check("Stadt: Antrag wartet auf Admin", de.niklasmetzger.crownscore.handel.StadtService.offen(d).stream().anyMatch(s -> s.name.equals("Testriad")), "");
            check("Stadt: wartender Antrag zaehlt nicht", de.niklasmetzger.crownscore.handel.StadtService.anzahl(d, sau.key()) == 0, "");
            err = de.niklasmetzger.crownscore.handel.StadtService.gruenden(a, sau, "Testriad2");
            check("Stadt: zweiter Antrag waehrend der erste offen ist abgelehnt", err != null, err);
            check("Postfach: Antragsteller hat eine Nachricht", de.niklasmetzger.crownscore.handel.Postfach.von(d, A_ID).stream().anyMatch(n -> n.titel.contains("Testriad")), "");
            check("Haendler: ohne Stadt Grenze 0", de.niklasmetzger.crownscore.handel.VillagerHandel.grenze(d, sau.key()) == 0, "");
        });
        step("Annehmen", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            String err = de.niklasmetzger.crownscore.handel.StadtService.annehmen(server, "Testriad", "Selbsttest", true);
            check("Stadt: angenommen", err == null, err);
            check("Stadt: zaehlt jetzt", de.niklasmetzger.crownscore.handel.StadtService.anzahl(d, sau.key()) == 1, "");
            check("Haendler: mit einer Stadt Grenze 5", de.niklasmetzger.crownscore.handel.VillagerHandel.grenze(d, sau.key()) == 5, "");
        });
        step("Villager kaufen", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            var angebot = de.niklasmetzger.crownscore.handel.VillagerHandel.angebot("villager");
            check("Haendler: Angebot Dorfbewohner da", angebot != null, "");
            if (angebot == null) return;
            double vorher = de.niklasmetzger.crownscore.handel.VillagerHandel.geldpreis(d, sau.key(), angebot);
            a.getInventory().clearContent();
            angebot.rohstoffe().forEach((item, n) -> a.getInventory().add(new net.minecraft.world.item.ItemStack(item, n)));
            String err = de.niklasmetzger.crownscore.handel.VillagerHandel.kaufen(a, angebot, true);
            check("Haendler: mit Rohstoffen gekauft", err == null, err);
            check("Haendler: Rohstoffe weg", a.getInventory().isEmpty(), "");
            var v = lvl.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new net.minecraft.world.phys.AABB(a.blockPosition()).inflate(3));
            check("Haendler: Villager steht neben dem Kaeufer", !v.isEmpty(), "");
            if (!v.isEmpty()) gekauft[0] = v.get(0);
            check("Haendler: zaehlt fuer die Grenze", de.niklasmetzger.crownscore.handel.VillagerHandel.gekauft(d, sau.key()) == 1, "");
            double nachher = de.niklasmetzger.crownscore.handel.VillagerHandel.geldpreis(d, sau.key(), angebot);
            check("Haendler: naechster Kauf ist teurer", nachher > vorher, vorher + " -> " + nachher);
            err = de.niklasmetzger.crownscore.handel.VillagerHandel.kaufen(a, angebot, true);
            check("Haendler: ohne Rohstoffe kein Kauf", err != null, err);
            d.villagerGekauft.put(sau.key(), 5);
            err = de.niklasmetzger.crownscore.handel.VillagerHandel.kaufen(a, angebot, false);
            check("Haendler: Grenze erreicht", err != null && err.contains("Grenze"), err);
        });
        step("Stadt in Jordanien", () -> {
            CrownsData d = CrownsData.get(server);
            Nation jor = nat("JOR");
            dorf.apply(35.93, 31.95);
            String err = de.niklasmetzger.crownscore.handel.StadtService.gruenden(a, jor, "Testamman");
            check("Stadt: Amman beantragt", err == null, err);
            de.niklasmetzger.crownscore.handel.StadtService.annehmen(server, "Testamman", "Selbsttest", true);
            check("Stadt: Amman liegt in Jordanien", de.niklasmetzger.crownscore.handel.StadtService.imLand(d, "JOR").stream().anyMatch(s -> s.name.equals("Testamman")), "");
            krieg[0] = de.niklasmetzger.crownscore.war.WarService.declare(server, nat("SAU"), jor, de.niklasmetzger.crownscore.data.WarType.KRIEG, "Selbsttest der Staedte", "TestAlpha");
        });
        step("Stadtgroesse", () -> {
            CrownsData d = CrownsData.get(server);
            var s = de.niklasmetzger.crownscore.handel.StadtService.byName(d, "Testamman");
            int standard = de.niklasmetzger.crownscore.config.CrownsConfig.STADT_GEBIET.get();
            check("Stadtgroesse: ohne eigenen Wert gilt die Config", s.radius() == standard, String.valueOf(s.radius()));
            String err = de.niklasmetzger.crownscore.handel.StadtService.groesse(server, "Testamman", 2);
            check("Stadtgroesse: auf 2 Chunks gesetzt", err == null && s.radius() == 2, err);
            check("Stadtgroesse: 5 x 5 Chunks", de.niklasmetzger.crownscore.handel.StadtService.chunks(s).size() == 25, "");
            int cx = s.pos.getX() >> 4, cz = s.pos.getZ() >> 4;
            check("Stadtgroesse: 3 Chunks neben der Mitte gehoert nicht mehr dazu", !de.niklasmetzger.crownscore.handel.StadtService.imGebiet(s, s.dim, cx + 3, cz), "");
            check("Stadtgroesse: 2 Chunks neben der Mitte gehoert dazu", de.niklasmetzger.crownscore.handel.StadtService.imGebiet(s, s.dim, cx + 2, cz), "");
            var neu = de.niklasmetzger.crownscore.data.Stadt.fromNbt(s.toNbt());
            check("Stadtgroesse: wird gespeichert", neu.gebiet == 2, String.valueOf(neu.gebiet));
            err = de.niklasmetzger.crownscore.handel.StadtService.groesse(server, "Testamman", -1);
            check("Stadtgroesse: standard setzt zurueck", err == null && s.gebiet == -1 && s.radius() == standard, err);
            check("Stadtgroesse: unbekannte Stadt abgelehnt", de.niklasmetzger.crownscore.handel.StadtService.groesse(server, "Gibtsnicht", 3) != null, "");
        });
        step("Ausserhalb der Stadt besetzen geht nicht", () -> {
            int x = (int) Math.floor(37.5 * bpg), z = (int) Math.floor(-30.5 * bpg);
            lvl.getChunk(x >> 4, z >> 4);
            a.setPos(x + 0.5, lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Besetzen: Land mit Staedten nur ueber die Staedte", err != null && err.contains("Testamman"), err);
        });
        step("Hauptbanner", () -> {
            CrownsData d = CrownsData.get(server);
            var s = de.niklasmetzger.crownscore.handel.StadtService.byName(d, "Testamman");
            FakePlayer v = FakePlayerFactory.get(lvl, new GameProfile(jorBuerger, "Testbuerger_JOR"));
            BlockPos bp = s.pos.offset(6, 0, 6);
            v.setPos(bp.getX() + 1.5, bp.getY(), bp.getZ() + 0.5);
            String err = de.niklasmetzger.crownscore.handel.StadtService.bannerSetzen(v, nat("JOR"), s);
            check("Hauptbanner: ohne Banner in der Naehe abgelehnt", err != null && err.contains("Kein Banner"), err);
            lvl.setBlock(bp, net.minecraft.world.level.block.Blocks.RED_BANNER.defaultBlockState(), 2);
            gesetzt.add(bp);
            err = de.niklasmetzger.crownscore.handel.StadtService.bannerSetzen(v, nat("SAU"), s);
            check("Hauptbanner: fremde Nation darf ihn nicht setzen", err != null, err);
            err = de.niklasmetzger.crownscore.handel.StadtService.bannerSetzen(v, nat("JOR"), s);
            check("Hauptbanner: gesetzt", err == null && bp.equals(s.banner), err);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(true);
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.clear();
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.add(a);
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.add(v);
            v.setPos(bp.getX() + 160.5, bp.getY(), bp.getZ() + 0.5);
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(d, nat("SAU").key(), 1.0E6);
            a.setPos(s.pos.getX() - 11.5, bp.getY(), s.pos.getZ() - 11.5);
            err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Hauptbanner: Start nur am Hauptbanner", err != null && err.contains("am Hauptbanner"), err);
            a.setPos(bp.getX() - 2.5, bp.getY(), bp.getZ() + 0.5);
            err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Hauptbanner: Start am Hauptbanner", err == null, err);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Hauptbanner: gekaempft wird am Banner", b != null && !b.block && bp.equals(b.pos), b == null ? "" : b.pos.toShortString());
            if (b != null) {
                check("Hauptbanner: Anreise 160 Bloecke = 2:24", b.anreise == 144, "anreise " + b.anreise);
                err = de.niklasmetzger.crownscore.handel.StadtService.bannerSetzen(v, nat("JOR"), s);
                check("Hauptbanner: waehrend der Besetzung nicht versetzbar", err != null && err.contains("Besetzung"), err);
                de.niklasmetzger.crownscore.world.EroberungService.abbrechen(server, b, "Selbsttest");
            }
            check("Hauptbanner: bleibt nach dem Ende stehen", lvl.getBlockState(bp).is(net.minecraft.world.level.block.Blocks.RED_BANNER), "");
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.clear();
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(false);
        });
        step("Stadt besetzen", () -> {
            CrownsData d = CrownsData.get(server);
            var s = de.niklasmetzger.crownscore.handel.StadtService.byName(d, "Testamman");
            int bx = s.pos.getX() + 3, bz = s.pos.getZ() - 3;
            a.setPos(bx + 0.5, lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz), bz + 0.5);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGER_ONLINE.set(false);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(false);
            // eigenes Startgeld, die Suite darf nicht vom Stand frueherer Laeufe abhaengen
            de.niklasmetzger.crownscore.treasury.TreasuryService.credit(d, nat("SAU").key(), 1.0E6);
            String err = de.niklasmetzger.crownscore.world.EroberungService.besetzen(a, nat("SAU"));
            check("Besetzen: Block in Amman gesetzt", err == null, err);
            var b = d.besatzungen.isEmpty() ? null : d.besatzungen.get(0);
            check("Besetzen: Ziel ist die Stadt", b != null && "Testamman".equals(b.stadt), b == null ? "" : b.stadt);
            if (b != null) b.rest = 3;
        });
        stepWait(100, "warten", () -> {});
        stepUntil("Karte", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
        step("Ganzes Land", () -> {
            CrownsData d = CrownsData.get(server);
            Nation sau = nat("SAU");
            var s = de.niklasmetzger.crownscore.handel.StadtService.byName(d, "Testamman");
            check("Eroberung: Amman gehoert Saudi-Arabien", s != null && s.nation.equals(sau.key()), s == null ? "" : s.nation);
            check("Eroberung: einzige Stadt erobert, ganz Jordanien gehoert Saudi-Arabien", sau.laender.contains("JOR"), String.valueOf(sau.laender));
            check("Postfach: Jordanien hat die Meldung", de.niklasmetzger.crownscore.handel.Postfach.von(d, jorBuerger).stream().anyMatch(n -> n.titel.contains("Stadt verloren")), "");
        });
        step("Aufraeumen", () -> {
            CrownsData d = CrownsData.get(server);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGER_ONLINE.set(online[0]);
            de.niklasmetzger.crownscore.config.CrownsConfig.EROBERUNG_VERTEIDIGERRECHT.set(recht[0]);
            de.niklasmetzger.crownscore.world.EroberungService.TEST_SPIELER.clear();
            if (krieg[0] != null) de.niklasmetzger.crownscore.war.WarService.end(server, krieg[0], "Selbsttest beendet", false);
            Nation sau = nat("SAU"), jor = nat("JOR");
            de.niklasmetzger.crownscore.world.WeltkarteCommand.uebertragen(server, List.of("JOR"), jor, null, LOG::info);
            d.staedte.removeIf(s -> s.name.startsWith("Test"));
            d.landSperre.clear();
            d.villagerGekauft.remove(sau.key());
            d.villagerNachfrage.remove(sau.key());
            d.nachrichten.removeIf(n -> A_ID.equals(n.an) || jorBuerger.equals(n.an));
            jor.mitglieder.remove(jorBuerger);
            jor.gegruendet = gegruendet[0];
            sau.mitglieder.remove(A_ID);
            sau.chef = null;
            if (gekauft[0] != null) gekauft[0].discard();
            for (BlockPos p : gesetzt) {
                lvl.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                lvl.setChunkForced(p.getX() >> 4, p.getZ() >> 4, false);
            }
            d.setDirty();
            check("Aufraeumen: Jordanien wieder bei Jordanien", jor.laender.contains("JOR"), "");
        });
        stepUntil("Karte zurueck", () -> !de.niklasmetzger.crownscore.claims.OpacTerritory.running(), 4000);
    }

    private static int[] rgb(java.awt.image.BufferedImage img, int x, int y) {
        int c = img.getRGB(x, y);
        return new int[]{(c >> 16) & 0xff, (c >> 8) & 0xff, c & 0xff};
    }

    /** Flaggen und Umhaenge: Landesflaggen, Umhang-Bild, Zuordnung, Upload ueber den Datenaustausch, Freigabe. */
    private void flagge(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Flagge");
        if (a == null) a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
        final String[] code = {null};
        final String[] alt = {null, null, null};
        final UUID buerger = UUID.fromString("00000000-0000-0000-0000-00000000f1a6");
        step("Landesflaggen", () -> {
            int n = de.niklasmetzger.crownscore.flag.FlagStore.landesflaggen();
            check("Flagge: mindestens 235 Landesflaggen (alle Laender mit Flaeche ausser Siachen, Somaliland, Nordzypern)", n >= 235, String.valueOf(n));
            check("Flagge: Saudi-Arabien hat eine Landesflagge", de.niklasmetzger.crownscore.flag.FlagStore.land("SAU") != null, "");
        });
        step("Umhang-Bild", () -> {
            String h = de.niklasmetzger.crownscore.flag.CapeService.texture(de.niklasmetzger.crownscore.flag.FlagStore.land("DEU"));
            byte[] png = de.niklasmetzger.crownscore.flag.CapeService.texturePng(h);
            check("Umhang: Textur fuer Deutschland erzeugt", png != null, h);
            if (png == null) return;
            try {
                var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
                int s = de.niklasmetzger.crownscore.flag.FlagImages.SCALE, fw = de.niklasmetzger.crownscore.flag.FlagImages.FACE_W;
                check("Umhang: Textur ist 512 x 256", img.getWidth() == 64 * s && img.getHeight() == 32 * s, img.getWidth() + "x" + img.getHeight());
                int[] links = rgb(img, s + 4, s + 64), mitte = rgb(img, s + fw / 2, s + 64), rechts = rgb(img, s + fw - 5, s + 64);
                check("Umhang: gedreht, links Gold", links[0] > 200 && links[1] > 150 && links[2] < 80, java.util.Arrays.toString(links));
                check("Umhang: Mitte Rot", mitte[0] > 180 && mitte[1] < 60, java.util.Arrays.toString(mitte));
                check("Umhang: rechts Schwarz (Mastseite oben)", rechts[0] < 40 && rechts[1] < 40 && rechts[2] < 40, java.util.Arrays.toString(rechts));
            } catch (Exception e) {
                check("Umhang: Textur lesbar", false, e.toString());
            }
        });
        step("Zuordnung", () -> {
            CrownsData d = CrownsData.get(server);
            Nation deu = nat("DEU");
            deu.mitglieder.put(buerger, "Flaggenbuerger");
            String erwartet = de.niklasmetzger.crownscore.flag.CapeService.texture(de.niklasmetzger.crownscore.flag.FlagStore.land("DEU"));
            check("Umhang: Buerger traegt die Landesflagge", erwartet.equals(de.niklasmetzger.crownscore.flag.CapeService.hashFor(d, buerger)), "");
            check("Umhang: Staatenlose tragen keinen", de.niklasmetzger.crownscore.flag.CapeService.hashFor(d, UUID.randomUUID()).isEmpty(), "");
            de.niklasmetzger.crownscore.flag.FlagStore.setAus(buerger, true);
            check("Umhang: /umhang aus schaltet ihn ab", de.niklasmetzger.crownscore.flag.CapeService.hashFor(d, buerger).isEmpty(), "");
            de.niklasmetzger.crownscore.flag.FlagStore.setAus(buerger, false);
        });
        step("Upload", () -> {
            alt[0] = de.niklasmetzger.crownscore.config.CrownsConfig.RECHTE_EDITOR_URL.get();
            alt[1] = de.niklasmetzger.crownscore.config.CrownsConfig.UMHANG_FREIGABE.get().toString();
            de.niklasmetzger.crownscore.config.CrownsConfig.RECHTE_EDITOR_URL.set("http://127.0.0.1:8096/editor/");
            de.niklasmetzger.crownscore.config.CrownsConfig.UMHANG_FREIGABE.set(true);
            try {
                // eigene Flagge: blau mit weissem Kreuz, wie sie die Upload-Seite schicken wuerde
                var img = new java.awt.image.BufferedImage(300, 200, java.awt.image.BufferedImage.TYPE_INT_RGB);
                var g = img.createGraphics();
                g.setColor(new java.awt.Color(20, 60, 200));
                g.fillRect(0, 0, 300, 200);
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(130, 0, 40, 200);
                g.fillRect(0, 80, 300, 40);
                g.dispose();
                byte[] body = de.niklasmetzger.crownscore.flag.FlagImages.png(img);
                var res = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
                                java.net.URI.create("http://127.0.0.1:8096/data/post")).header("Content-Type", "image/png")
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(body)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
                code[0] = com.google.gson.JsonParser.parseString(res.body()).getAsJsonObject().get("key").getAsString();
                check("Upload: Datenaustausch gibt einen Code", code[0] != null && !code[0].isEmpty(), code[0]);
                check("Upload: Server kann das Bild abholen", de.niklasmetzger.crownscore.flag.FlagCommand.download(code[0]).length == body.length, "");
            } catch (Exception e) {
                check("Upload: Datenaustausch erreichbar (Testserver auf 8096)", false, e.toString());
                return;
            }
            Nation deu = nat("DEU");
            alt[2] = deu.chef == null ? "" : deu.chef.toString();
            deu.chef = a.getUUID();
            deu.mitglieder.put(a.getUUID(), "TestAlpha");
            server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "nation flagge anwenden " + code[0]);
        });
        stepUntil("Eingereicht", () -> de.niklasmetzger.crownscore.flag.FlagStore.wartend(nat("DEU")) != null, 200);
        step("Freigabe", () -> {
            CrownsData d = CrownsData.get(server);
            Nation deu = nat("DEU");
            String land = de.niklasmetzger.crownscore.flag.CapeService.texture(de.niklasmetzger.crownscore.flag.FlagStore.land("DEU"));
            check("Freigabe: Flagge wartet, Buerger tragen noch die Landesflagge", de.niklasmetzger.crownscore.flag.FlagStore.wartend(deu) != null
                    && land.equals(de.niklasmetzger.crownscore.flag.CapeService.hashFor(d, buerger)), "");
            cmd("cccore flaggen annehmen Deutschland");
            String neu = de.niklasmetzger.crownscore.flag.CapeService.hashFor(d, buerger);
            check("Freigabe: nach /cccore flaggen annehmen traegt der Buerger die neue Flagge", !neu.isEmpty() && !neu.equals(land)
                    && de.niklasmetzger.crownscore.flag.FlagStore.eigene(deu) != null, neu);
            server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "nation flagge entfernen");
            check("Entfernen: wieder die Landesflagge", land.equals(de.niklasmetzger.crownscore.flag.CapeService.hashFor(d, buerger)), "");
            // aufraeumen
            deu.chef = alt[2] == null || alt[2].isEmpty() ? null : UUID.fromString(alt[2]);
            deu.mitglieder.remove(a.getUUID());
            deu.mitglieder.remove(buerger);
            de.niklasmetzger.crownscore.config.CrownsConfig.RECHTE_EDITOR_URL.set(alt[0]);
            de.niklasmetzger.crownscore.config.CrownsConfig.UMHANG_FREIGABE.set(Boolean.parseBoolean(alt[1]));
        });
    }

    private void start(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        base = new BlockPos(3000, 120, 3000);
        pass = fail = 0;
        startMs = System.currentTimeMillis();
        steps.clear();
        LOG.info("[CCTEST] START");

        // ---- Aufbau ------------------------------------------------------
        stepWait(5, "Aufbau", () -> {
            // Chunks festhalten: ohne Spieler in der Naehe wuerden sie zwischen den Schritten entladen
            for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) lvl.setChunkForced((base.getX() >> 4) + cx, (base.getZ() >> 4) + cz, true);
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    lvl.setBlock(at(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                    for (int y = 0; y <= 6; y++) lvl.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                }
            }
            a = FakePlayerFactory.get(lvl, new GameProfile(A_ID, "TestAlpha"));
            b = FakePlayerFactory.get(lvl, new GameProfile(B_ID, "TestBeta"));
            a.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
            b.setPos(base.getX() + 2.5, base.getY(), base.getZ() + 0.5);
            CrownsData d = CrownsData.get(server);
            for (War w : d.wars) {
                if (w.aktiv && (w.beteiligt(Nation.key("Testland Alpha")) || w.beteiligt(Nation.key("Testland Beta")))) w.aktiv = false;
            }
            d.nations.remove(Nation.key("Testland Alpha"));
            d.nations.remove(Nation.key("Testland Beta"));
            // Reste anderer Suiten (z.B. Demo-Nationen): Testspieler aus allen Nationen nehmen
            for (Nation x : d.nations.values()) {
                x.mitglieder.remove(A_ID);
                x.mitglieder.remove(B_ID);
                x.beamte.remove(A_ID);
                x.beamte.remove(B_ID);
                if (A_ID.equals(x.chef) || B_ID.equals(x.chef)) x.chef = null;
            }
            na = new Nation("Testland Alpha", "TSA");
            na.chef = a.getUUID();
            na.mitglieder.put(a.getUUID(), "TestAlpha");
            nb = new Nation("Testland Beta", "TSB");
            nb.mitglieder.put(b.getUUID(), "TestBeta");
            d.nations.put(na.key(), na);
            d.nations.put(nb.key(), nb);
            d.setDirty();
            ModeService.reset(a);
            ModeService.reset(b);
            check("Aufbau", true, "");
        });

        step("Nation vor dem Namen im Chat", () -> {
            ModeService.refresh(a);
            ModeService.refresh(b);
            String na = a.getDisplayName().getString().replaceAll("§.", "");
            String nbn = b.getDisplayName().getString().replaceAll("§.", "");
            check("Nation vor dem Namen im Chat", na.startsWith("[Testland Alpha]") && nbn.startsWith("[Testland Beta]"), "\"" + na + "\", \"" + nbn + "\"");
        });

        // ---- PvP und Modi ------------------------------------------------
        step("Ohne Krieg kein PvP", () -> check("Ohne Krieg kein PvP", blocked(a, b), ""));
        step("Krieg erklaeren", () -> {
            WarService.declare(server, na, nb, WarType.KRIEG, "Selbsttest der PvP-Regeln", "TestAlpha");
            check("Krieg erklaeren", CrownsData.get(server).activeWar(na.key(), nb.key()) != null, "");
        });
        step("Krieg + beide RP: Angriff erlaubt", () -> check("Krieg + beide RP: Angriff erlaubt", !blocked(a, b), ""));
        step("Ziel im Farm-Modus: Angriff gesperrt", () -> {
            ModeService.gruendeVergessen(a.getUUID()); // Reste eines frueheren Laufs
            ModeService.set(b, PlayerMode.FARM, 0);
            check("Ziel im Farm-Modus: Angriff gesperrt", blocked(a, b), "");
        });
        step("Ziel im AFK-Modus: Angriff gesperrt", () -> {
            ModeService.set(b, PlayerMode.AFK, System.currentTimeMillis() + 3_600_000L);
            check("Ziel im AFK-Modus: Angriff gesperrt", blocked(a, b), "");
        });
        step("Mit Grund: Angriff erlaubt", () -> {
            ModeService.grund(a.getUUID(), b.getUUID());
            check("Mit Grund: Angriff erlaubt", !blocked(a, b), "");
        });
        step("Grund gilt nur fuer dieses Ziel", () -> {
            ModeService.set(a, PlayerMode.FARM, 0);
            check("Grund gilt nur fuer dieses Ziel", blocked(b, a), "Beta greift Alpha (Farm) ohne Grund an");
        });
        step("Angreifer im Farm-Modus landet im RP", () -> {
            ModeService.set(b, PlayerMode.RP, 0);
            boolean allowed = !blocked(a, b);
            check("Angreifer im Farm-Modus landet im RP", allowed && ModeService.mode(a.getUUID()) == PlayerMode.RP, "Modus jetzt " + ModeService.mode(a.getUUID()));
        });
        step("Kampfsperre nach Angriff", () -> check("Kampfsperre nach Angriff", ModeService.kampfSperre(a.getUUID()) > 0,
                ModeService.kampfSperre(a.getUUID()) + " s"));
        stepWait(100, "AFK-Parkscheibe setzen", () -> ModeService.set(b, PlayerMode.AFK, System.currentTimeMillis() + 500));
        step("AFK laeuft ab und faellt auf RP", () -> check("AFK laeuft ab und faellt auf RP", ModeService.mode(b.getUUID()) == PlayerMode.RP,
                "Modus " + ModeService.mode(b.getUUID())));
        step("Tabliste zeigt Modus", () -> {
            String tab = a.getTabListDisplayName() == null ? "" : a.getTabListDisplayName().getString();
            check("Tabliste zeigt Modus", tab.contains("RP"), "\"" + tab + "\"");
        });

        // ---- Blockprotokoll ----------------------------------------------
        step("Bloecke setzen und abbauen", () -> {
            place(a, at(1, 0, -2), new ItemStack(Items.OAK_PLANKS, 16));
            place(a, at(2, 0, -2), new ItemStack(Items.OAK_PLANKS, 16));
            place(a, at(3, 0, -2), new ItemStack(Items.OAK_PLANKS, 16));
            a.gameMode.destroyBlock(at(0, -1, 3));
            check("Bloecke setzen und abbauen", lvl.getBlockState(at(1, 0, -2)).is(Blocks.OAK_PLANKS) && lvl.getBlockState(at(0, -1, 3)).isAir(),
                    "Planke=" + lvl.getBlockState(at(1, 0, -2)) + ", Boden=" + lvl.getBlockState(at(0, -1, 3)));
        });
        step("Kiste: Diamanten herausnehmen", () -> {
            BlockPos cp = at(-3, 0, 0);
            lvl.setBlock(cp, Blocks.CHEST.defaultBlockState(), 3);
            ChestBlockEntity ch = (ChestBlockEntity) lvl.getBlockEntity(cp);
            ch.setItem(0, new ItemStack(Items.DIAMOND, 5));
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(cp), Direction.UP, cp, false);
            ForgeHooks.onRightClickBlock(a, InteractionHand.MAIN_HAND, cp, hit);
            a.openMenu(ch);
            a.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND, 2));
            a.closeContainer();
            check("Kiste: Diamanten herausnehmen", diamonds(cp) == 2, diamonds(cp) + " Diamanten");
        });
        step("Kuh toeten", () -> {
            Cow cow = EntityType.COW.create(lvl);
            cow.setPos(base.getX() + 0.5, base.getY(), base.getZ() - 4.5);
            lvl.addFreshEntity(cow);
            int before = cows();
            cow.hurt(a.damageSources().playerAttack(a), 1000f);
            cow.discard(); // Leiche sofort weg, sonst zaehlt sie noch
            cowsAfterKill = cows();
            check("Kuh toeten", cowsAfterKill == before - 1, before + " -> " + cowsAfterKill);
        });
        stepWait(40, "Explosion", () -> {
            for (int x = 4; x <= 6; x++) lvl.setBlock(at(x, 0, 5), Blocks.DIRT.defaultBlockState(), 3);
            lvl.explode(null, base.getX() + 5.5, base.getY() + 0.5, base.getZ() + 5.5, 2.5f, Level.ExplosionInteraction.TNT);
            check("Explosion", lvl.getBlockState(at(5, 0, 5)).isAir(), "");
        });
        step("Protokoll: gesetzte Bloecke", () -> countLog("Protokoll: gesetzte Bloecke", "u = ? AND a = 1 AND t >= ?", List.of("TestAlpha", startMs), 3));
        step("Protokoll: abgebauter Block", () -> countLog("Protokoll: abgebauter Block", "u = ? AND a = 0", List.of("TestAlpha"), 1));
        step("Protokoll: Kiste", () -> countLog("Protokoll: Kiste", "u = ? AND a = 10 AND amount = 3", List.of("TestAlpha"), 1));
        step("Protokoll: Toetung", () -> countLog("Protokoll: Toetung", "u = ? AND a = 20 AND blk = 'minecraft:cow'", List.of("TestAlpha"), 1));
        stepWait(20, "Protokoll: Explosion", () -> countLog("Protokoll: Explosion", "u = ? AND a = 0", List.of("#explosion"), 3));

        // ---- Rollback, Restore, Undo -------------------------------------
        stepWait(60, "Rollback starten", () -> cmd("cccore admin rollback u:TestAlpha r:#global " + since()));
        step("Rollback: Bloecke, Kiste, Kuh", () -> {
            boolean planks = lvl.getBlockState(at(1, 0, -2)).isAir() && lvl.getBlockState(at(3, 0, -2)).isAir();
            boolean floor = lvl.getBlockState(at(0, -1, 3)).is(Blocks.STONE);
            int dia = diamonds(at(-3, 0, 0));
            int cows = cows();
            check("Rollback: gesetzte Planken weg", planks, "");
            check("Rollback: abgebauter Boden zurueck", floor, lvl.getBlockState(at(0, -1, 3)).toString());
            check("Rollback: Diamanten zurueck in der Kiste", dia == 5, dia + " Diamanten");
            check("Rollback: Kuh wieder da", cows == cowsAfterKill + 1, cowsAfterKill + " -> " + cows + " Kuehe");
        });
        stepWait(60, "Restore starten", () -> cmd("cccore admin restore u:TestAlpha r:#global " + since()));
        step("Restore", () -> {
            check("Restore: Planken wieder da", lvl.getBlockState(at(1, 0, -2)).is(Blocks.OAK_PLANKS), "");
            check("Restore: Boden wieder abgebaut", lvl.getBlockState(at(0, -1, 3)).isAir(), "");
            check("Restore: Diamanten wieder heraus", diamonds(at(-3, 0, 0)) == 2, diamonds(at(-3, 0, 0)) + " Diamanten");
            check("Restore: Kuh wieder weg", cows() == cowsAfterKill, cows() + " Kuehe, erwartet " + cowsAfterKill);
        });
        stepWait(60, "Undo starten", () -> cmd("cccore admin undo"));
        step("Undo macht Restore rueckgaengig", () -> check("Undo macht Restore rueckgaengig",
                lvl.getBlockState(at(1, 0, -2)).isAir() && lvl.getBlockState(at(0, -1, 3)).is(Blocks.STONE), ""));
        stepWait(60, "Explosion zuruecksetzen", () -> cmd("cccore admin rollback u:#explosion r:#global " + since()));
        step("Explosion zurueckgesetzt", () -> check("Explosion zurueckgesetzt", lvl.getBlockState(at(5, 0, 5)).is(Blocks.DIRT),
                lvl.getBlockState(at(5, 0, 5)).toString()));
        step("Lookup-Ausgabe", () -> cmd("cccore admin lookup u:TestAlpha " + since()));

        // ---- Inspektor ---------------------------------------------------
        step("Inspektor faengt Klick ab", () -> {
            Inspector.toggle(a.getUUID());
            PlayerInteractEvent.LeftClickBlock ev = new PlayerInteractEvent.LeftClickBlock(a, at(0, -1, 3), Direction.UP,
                    PlayerInteractEvent.LeftClickBlock.Action.START);
            boolean canceled = MinecraftForge.EVENT_BUS.post(ev);
            Inspector.toggle(a.getUUID());
            check("Inspektor faengt Klick ab", canceled, "");
        });

        // ---- Befehlssichtbarkeit und Rechte ------------------------------
        stepOhneLp("Sichtbarkeit nach Rolle", () -> {
            CommandSourceStack sa = a.createCommandSourceStack();
            CommandSourceStack sb = b.createCommandSourceStack();
            CommandSourceStack console = server.createCommandSourceStack();
            check("Admin-Befehle fuer Spieler unsichtbar", !canUse(sb, "cccore", "admin") && !canUse(sb, "cccore", "perms"), "");
            check("Admin-Befehle fuer Konsole sichtbar", canUse(console, "cccore", "admin"), "");
            check("Staatschef sieht /krieg erklaeren", canUse(sa, "krieg", "erklaeren"), "");
            check("Buerger sieht /krieg erklaeren nicht", !canUse(sb, "krieg", "erklaeren"), "");
            check("Buerger sieht /krieg liste", canUse(sb, "krieg", "liste"), "");
            check("/aktivitaet ja, /aktivitaet <Spieler> nein", canUse(sb, "aktivitaet") && !canUse(sb, "aktivitaet", "<arg>"), "");
            check("/pause fuer Spieler unsichtbar", !canUse(sb, "pause"), "");
            check("/gamemode ohne OP unsichtbar", !canUse(sb, "gamemode"), "");
            long sichtbar = server.getCommands().getDispatcher().getRoot().getChildren().stream().filter(n -> n.canUse(sb)).count();
            long alle = server.getCommands().getDispatcher().getRoot().getChildren().size();
            check("Befehlsbaum fuer Buerger gefiltert", sichtbar < alle, sichtbar + " von " + alle + " Wurzelbefehlen sichtbar");
        });
        stepOhneLp("Recht schaltet Befehl frei", () -> {
            CommandSourceStack sb = b.createCommandSourceStack();
            PermData.User u = PermissionManager.userOrCreate(B_ID, "TestBeta");
            u.permissions.add(new PermData.Node("crownscore.krieg.erklaeren", true, 0, ""));
            u.permissions.add(new PermData.Node("command.gamemode", true, 0, ""));
            u.permissions.add(new PermData.Node("crownscore.krieg.liste", false, 0, ""));
            PermissionManager.changed();
            check("Recht crownscore.krieg.erklaeren schaltet frei", canUse(sb, "krieg", "erklaeren"), "");
            check("Recht command.gamemode schaltet Vanilla-Befehl frei", canUse(sb, "gamemode"), "");
            check("Recht = false sperrt /krieg liste", !canUse(sb, "krieg", "liste"), "");
        });
        stepOhneLp("Gruppen, Vererbung, Platzhalter, Praefix", () -> {
            PermData d = PermissionManager.data();
            PermData.Group g = new PermData.Group();
            g.weight = 10;
            g.prefix = "&c[Test]";
            g.permissions.add(new PermData.Node("crownscore.cccore.admin.*", true, 0, ""));
            d.groups.put("cctest", g);
            PermData.User ua = PermissionManager.userOrCreate(A_ID, "TestAlpha");
            ua.parents.add(new PermData.Parent("cctest", 0));
            PermissionManager.changed();
            CommandSourceStack sa = a.createCommandSourceStack();
            ModeService.refresh(a);
            check("Platzhalter crownscore.cccore.admin.* gibt KEINEN Admin-Befehl frei", !canUse(sa, "cccore", "admin", "lookup"), "");
            // Gruppe mit hoeherem Gewicht verbietet per Platzhalter, niedrigere erlaubt genau: das Verbot gewinnt
            PermData.Group sperre = new PermData.Group();
            sperre.weight = 50;
            sperre.permissions.add(new PermData.Node("crownscore.cccore.admin.*", false, 0, ""));
            d.groups.put("cctest_sperre", sperre);
            g.permissions.add(new PermData.Node("crownscore.cccore.admin.lookup", true, 0, ""));
            ua.parents.add(new PermData.Parent("cctest_sperre", 0));
            PermissionManager.changed();
            check("Platzhalter-Verbot der hoeheren Gruppe schlaegt genaues Recht der niedrigeren", !canUse(sa, "cccore", "admin", "lookup"), "");
            ua.parents.removeIf(x -> "cctest_sperre".equals(x.group));
            d.groups.remove("cctest_sperre");
            PermissionManager.changed();
            check("Genauer Knoten crownscore.cccore.admin.lookup gibt Zugriff", canUse(sa, "cccore", "admin", "lookup"), "");
            // *=false in einer Gruppe entscheidet nie, ob jemand Admin ist (sonst waeren alle Admins ausgesperrt)
            PermData.Node allesAus = new PermData.Node("*", false, 0, "");
            g.permissions.add(allesAus);
            PermissionManager.changed();
            String dimA = a.level().dimension().location().toString();
            check("*=false laesst crownscore.admin offen", PermissionManager.check(A_ID, de.niklasmetzger.crownscore.util.Perms.ADMIN_NODE, dimA) == PermissionManager.Tri.UNDEFINED, "");
            check("*=false sperrt fremde Befehle (command.msg)", PermissionManager.check(A_ID, "command.msg", dimA) == PermissionManager.Tri.FALSE, "");
            // Ein Admin kommt trotz *=false weiter an /cccore perms (sonst nur noch ueber die Konsole zuruecknehmbar)
            PermData.Node adminAn = new PermData.Node(de.niklasmetzger.crownscore.util.Perms.ADMIN_NODE, true, 0, "");
            PermData.Node msgAus = new PermData.Node("command.msg", false, 0, "");
            ua.permissions.add(adminAn);
            PermissionManager.changed();
            check("*=false sperrt Admin nicht aus /cccore perms aus", canUse(sa, "cccore", "perms", "listgroups"), "");
            check("*=false: ohne genauen Eintrag UNDEFINED fuer Admin", PermissionManager.nurGenau(A_ID, "command.msg", dimA) == PermissionManager.Tri.UNDEFINED, "");
            ua.permissions.add(msgAus);
            PermissionManager.changed();
            check("Genaues Verbot command.msg gilt auch fuer Admin", PermissionManager.nurGenau(A_ID, "command.msg", dimA) == PermissionManager.Tri.FALSE, "");
            ua.permissions.remove(adminAn);
            ua.permissions.remove(msgAus);
            g.permissions.remove(allesAus);
            PermissionManager.changed();
            check("Nation und Praefix im Anzeigenamen", a.getDisplayName().getString().replaceAll("§.", "").equals("[Testland Alpha] [Test] TestAlpha"), "\"" + a.getDisplayName().getString() + "\"");
            check("Forge-PermissionAPI nutzt crownscore:permissions",
                    "crownscore:permissions".equals(String.valueOf(PermissionAPI.getActivePermissionHandler())), String.valueOf(PermissionAPI.getActivePermissionHandler()));
            // Pausenmeldung der Besetzung: Staatskonto-Claim nennt die Nation, kein UUID-Fragment
            CrownsData dn = CrownsData.get(server);
            de.niklasmetzger.crownscore.data.Nation nat = dn.nations.get(na.key());
            String cn = de.niklasmetzger.crownscore.world.EroberungService.claimName(server, dn, nat.staat());
            check("Besetzungspause nennt beim Staatskonto die Nation", cn.equals(dn.anzeige(na.key())), cn);
            // Unbekannter Spieler: Name wie eingetippt, nicht kleingeschrieben
            String eing = "aktivitaet Nichtexistent123";
            var pr = server.getCommands().getDispatcher().parse(eing, server.createCommandSourceStack());
            String en = de.niklasmetzger.crownscore.activity.ActivityCommand.eingabe(pr.getContext().build(eing), "spieler", "?");
            check("Unbekannter Spieler: Name wie eingetippt", "Nichtexistent123".equals(en), en);
        });

        // ---- Aufraeumen --------------------------------------------------
        step("Aufraeumen", () -> {
            CrownsData d = CrownsData.get(server);
            for (War w : d.wars) {
                if (w.aktiv && w.beteiligt(na.key())) WarService.end(server, w, "Selbsttest beendet", false);
            }
            d.nations.remove(na.key());
            d.nations.remove(nb.key());
            d.setDirty();
            PermissionManager.data().groups.remove("cctest");
            PermissionManager.data().users.remove(A_ID.toString());
            PermissionManager.data().users.remove(B_ID.toString());
            PermissionManager.changed();
            ModeService.forget(A_ID);
            ModeService.forget(B_ID);
            for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) lvl.setChunkForced((base.getX() >> 4) + cx, (base.getZ() >> 4) + cz, false);
            check("Aufraeumen", true, "");
        });
    }

    // ================================================================ 1.13.0: Klagen, Abstimmungen, Zeitung, Lieferauftraege

    private static final UUID C_ID = UUID.fromString("00000000-0000-0000-0000-00000000c003");
    private static final UUID D_ID = UUID.fromString("00000000-0000-0000-0000-00000000d004");

    private FakePlayer fake(UUID id, String name) {
        return FakePlayerFactory.get(lvl, new GameProfile(id, name));
    }

    /** Klage, Geschworene (Pool, Auslosen, Abstimmung inkl. Discord-Umfrage), Urteile, Gefaengnis, Speichern. */
    private void klage(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Klage");
        if (a == null) a = fake(A_ID, "TestAlpha");
        if (b == null) b = fake(B_ID, "TestBeta");
        final FakePlayer c = fake(C_ID, "TestGamma"), dd = fake(D_ID, "TestDelta");
        final var G = de.niklasmetzger.crownscore.gericht.GerichtService.class;
        final int[] fall = {0}, wahl = {0};
        final String dDelta = "666666666666666666";
        step("Klage einreichen", () -> {
            de.niklasmetzger.crownscore.gericht.GerichtService.zuruecksetzen();
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne = new de.niklasmetzger.crownscore.gericht.GerichtService.Buehne() {
                public boolean bereit() { return false; }
                public void starten(String t) {}
                public void beenden() {}
                public void sprecher(String id, boolean darf) {}
                public void melden(String t) {}
            };
            var gd = de.niklasmetzger.crownscore.gericht.GerichtData.get(server);
            gd.richter.add(A_ID);
            gd.pool.remove(D_ID);
            String selbst = de.niklasmetzger.crownscore.gericht.GerichtFaelle.klage(c, c.getGameProfile(), "gegen mich selbst");
            check("Klage: nicht gegen sich selbst", selbst.startsWith("§c"), selbst);
            String kurz = de.niklasmetzger.crownscore.gericht.GerichtFaelle.klage(c, b.getGameProfile(), "x");
            check("Klage: Grund noetig", kurz.startsWith("§c"), kurz);
            String m = de.niklasmetzger.crownscore.gericht.GerichtFaelle.klage(c, b.getGameProfile(), "Hat meine Truhe am Hafen ausgeraeumt");
            fall[0] = gd.naechsterFall - 1;
            var f = gd.fall(fall[0]);
            check("Klage: eingereicht", m.startsWith("§a") && f != null && f.status == de.niklasmetzger.crownscore.gericht.GerichtData.Status.OFFEN
                    && f.klaeger.equals(C_ID) && f.beklagter.equals(B_ID), m);
            CrownsData d = CrownsData.get(server);
            check("Klage: Beklagter bekommt Post", de.niklasmetzger.crownscore.handel.Postfach.von(d, B_ID).stream().anyMatch(n -> n.titel.contains("Fall " + fall[0])), "");
            check("Klage: in der Liste", de.niklasmetzger.crownscore.gericht.GerichtFaelle.liste(server, false).stream().anyMatch(s -> s.contains("Fall " + fall[0])), "");
        });
        step("Verhandeln", () -> {
            String nicht = de.niklasmetzger.crownscore.gericht.GerichtFaelle.verhandeln(c, fall[0]);
            check("Klage: nur Richter verhandeln", nicht.startsWith("§c"), nicht);
            String m = de.niklasmetzger.crownscore.gericht.GerichtFaelle.verhandeln(a, fall[0]);
            var f = de.niklasmetzger.crownscore.gericht.GerichtData.get(server).fall(fall[0]);
            check("Klage: Verhandlung eroeffnet", m.startsWith("§a") && de.niklasmetzger.crownscore.gericht.GerichtService.offen()
                    && f.status == de.niklasmetzger.crownscore.gericht.GerichtData.Status.VERHANDLUNG, m);
            var st = de.niklasmetzger.crownscore.gericht.GerichtNetz.Stand.read(puffer(buf -> {
                try {
                    var meth = G.getDeclaredMethod("stand", net.minecraft.server.level.ServerPlayer.class, boolean.class, String.class);
                    meth.setAccessible(true);
                    ((de.niklasmetzger.crownscore.gericht.GerichtNetz.Stand) meth.invoke(null, a, false, "")).write(buf);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
            check("Klage: Pult kennt den Fall", st.fall() == fall[0] && st.faelle().stream().anyMatch(x -> x.id() == fall[0]), "fall " + st.fall());
        });
        step("Geschworene", () -> {
            String an = de.niklasmetzger.crownscore.gericht.GerichtFaelle.anmelden(dd, true);
            check("Geschworene: anmelden", an.startsWith("§a") && de.niklasmetzger.crownscore.gericht.GerichtData.get(server).pool.contains(D_ID), an);
            de.niklasmetzger.crownscore.gericht.GerichtData.get(server).pool.add(B_ID);
            de.niklasmetzger.crownscore.gericht.GerichtData.get(server).pool.add(C_ID);
            String los = de.niklasmetzger.crownscore.gericht.GerichtFaelle.auslosen(a, 3);
            var f = de.niklasmetzger.crownscore.gericht.GerichtData.get(server).fall(fall[0]);
            check("Geschworene: ausgelost ohne Klaeger und Beklagten", f.geschworene.contains(D_ID) && !f.geschworene.contains(B_ID) && !f.geschworene.contains(C_ID), los);
            String bekl = de.niklasmetzger.crownscore.gericht.GerichtFaelle.ernennen(a, B_ID, true);
            check("Geschworene: Beklagter nicht ernennbar", bekl.startsWith("§c"), bekl);
            de.niklasmetzger.crownscore.gericht.GerichtData.get(server).pool.remove(B_ID);
            de.niklasmetzger.crownscore.gericht.GerichtData.get(server).pool.remove(C_ID);
        });
        step("Abstimmung der Geschworenen", () -> {
            String m = de.niklasmetzger.crownscore.gericht.GerichtFaelle.abstimmen(a, 5);
            var f = de.niklasmetzger.crownscore.gericht.GerichtData.get(server).fall(fall[0]);
            wahl[0] = f.wahl;
            CrownsData d = CrownsData.get(server);
            var e = de.niklasmetzger.crownscore.election.AbstimmungService.finden(d, wahl[0]);
            check("Geschworene: Abstimmung laeuft", m.startsWith("§a") && e != null && e.fall == fall[0] && e.waehler.contains(D_ID.toString()), m);
            String fremd = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, B_ID, e, "Schuldig", null);
            check("Geschworene: Beklagter darf nicht abstimmen", fremd.startsWith("§c"), fremd);
            String ja = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, D_ID, e, "schuldig", null);
            check("Geschworene: Stimme im Spiel", ja.startsWith("§a") && "Schuldig".equals(e.stimmen.get(D_ID.toString())), ja);
            d.discord.put(dDelta, D_ID);
            e.dcNachricht = "999000";
            de.niklasmetzger.crownscore.election.AbstimmungService.discordStimme(server, dDelta, "999000", 2, true);
            check("Geschworene: Stimme aus der Discord-Umfrage", "Nicht schuldig".equals(e.stimmen.get(D_ID.toString())), String.valueOf(e.stimmen));
            de.niklasmetzger.crownscore.election.AbstimmungService.discordStimme(server, "123", "999000", 1, true);
            check("Geschworene: unverknuepftes Discord-Konto zaehlt nicht", e.stimmen.size() == 1, String.valueOf(e.stimmen));
            de.niklasmetzger.crownscore.election.AbstimmungService.discordStimme(server, dDelta, "999000", 2, false);
            check("Geschworene: Discord-Stimme zurueckgenommen", e.stimmen.isEmpty(), String.valueOf(e.stimmen));
            de.niklasmetzger.crownscore.election.AbstimmungService.discordStimme(server, dDelta, "999000", 1, true);
            e.dcNachricht = "";
            String aus = de.niklasmetzger.crownscore.gericht.GerichtFaelle.auszaehlen(a);
            check("Geschworene: ausgezaehlt", e.beendet && e.ergebnis.startsWith("Schuldig gewinnt") && f.geschworenenErgebnis.equals(e.ergebnis), aus);
            d.discord.remove(dDelta);
        });
        step("Urteile", () -> {
            var gd = de.niklasmetzger.crownscore.gericht.GerichtData.get(server);
            gd.gefaengnis = "";
            String haft0 = de.niklasmetzger.crownscore.gericht.GerichtFaelle.urteil(a, de.niklasmetzger.crownscore.gericht.GerichtFaelle.Strafe.HAFT, 5, false, "");
            check("Urteil: Haft ohne Gefaengnis geht nicht", haft0.startsWith("§c"), haft0);
            String g = de.niklasmetzger.crownscore.gericht.GerichtFaelle.urteil(a, de.niklasmetzger.crownscore.gericht.GerichtFaelle.Strafe.GELDSTRAFE, 150, true, "Schadenersatz");
            check("Urteil: Geldstrafe an den Klaeger", g.startsWith("§a") && gd.forderungen.stream().anyMatch(x -> x.schuldner.equals(B_ID) && C_ID.equals(x.an) && Math.abs(x.betrag - 150) < 0.01), g);
            String zuviel = de.niklasmetzger.crownscore.gericht.GerichtFaelle.urteil(a, de.niklasmetzger.crownscore.gericht.GerichtFaelle.Strafe.GELDSTRAFE, 1e13, true, "");
            check("Urteil: Hoechstgrenze", zuviel.startsWith("§c"), zuviel);
            a.setPos(lvl.getSharedSpawnPos().getX() + 0.5, lvl.getSharedSpawnPos().getY() + 1, lvl.getSharedSpawnPos().getZ() + 0.5);
            de.niklasmetzger.crownscore.gericht.GerichtFaelle.gefaengnisSetzen(a);
            String h = de.niklasmetzger.crownscore.gericht.GerichtFaelle.urteil(a, de.niklasmetzger.crownscore.gericht.GerichtFaelle.Strafe.HAFT, 5, false, "");
            check("Urteil: Haft", h.startsWith("§a") && gd.haft.getOrDefault(B_ID, 0L) == 300_000L, h);
            String bann = de.niklasmetzger.crownscore.gericht.GerichtFaelle.urteil(a, de.niklasmetzger.crownscore.gericht.GerichtFaelle.Strafe.BANN, 1, false, "Test");
            var ban = server.getPlayerList().getBans().get(b.getGameProfile());
            check("Urteil: befristeter Bann", bann.startsWith("§a") && ban != null && ban.getExpires() != null
                    && ban.getExpires().getTime() > System.currentTimeMillis() + 3_000_000L, bann);
            server.getPlayerList().getBans().remove(b.getGameProfile());
            var f = gd.fall(fall[0]);
            check("Urteil: Fall entschieden, alle Strafen im Urteil", f.status == de.niklasmetzger.crownscore.gericht.GerichtData.Status.ENTSCHIEDEN
                    && f.urteil.contains("Geldstrafe") && f.urteil.contains("Haft") && f.urteil.contains("Bann"), f.urteil);
            var gd2 = de.niklasmetzger.crownscore.gericht.GerichtData.load(gd.save(new net.minecraft.nbt.CompoundTag()));
            var f2 = gd2.fall(fall[0]);
            check("Urteil: alles gespeichert", f2 != null && f2.urteil.equals(f.urteil) && f2.geschworene.contains(D_ID) && gd2.haft.containsKey(B_ID)
                    && gd2.forderungen.size() == gd.forderungen.size() && gd2.pool.contains(D_ID) && gd2.gefaengnis.equals(gd.gefaengnis), "");
            String frei = de.niklasmetzger.crownscore.gericht.GerichtFaelle.freilassen(a, B_ID);
            check("Urteil: freilassen", frei.startsWith("§a") && !gd.haft.containsKey(B_ID), frei);
        });
        step("Abweisen und Aufraeumen", () -> {
            de.niklasmetzger.crownscore.gericht.GerichtService.schliessen(a);
            var gd = de.niklasmetzger.crownscore.gericht.GerichtData.get(server);
            de.niklasmetzger.crownscore.gericht.GerichtFaelle.klage(c, b.getGameProfile(), "Zweite Klage zum Abweisen");
            int zweit = gd.naechsterFall - 1;
            String ab = de.niklasmetzger.crownscore.gericht.GerichtFaelle.abweisen(a, zweit, "unbegruendet");
            check("Klage: abgewiesen", ab.startsWith("§a") && gd.fall(zweit).status == de.niklasmetzger.crownscore.gericht.GerichtData.Status.ABGEWIESEN, ab);
            gd.faelle.removeIf(x -> x.id == fall[0] || x.id == zweit);
            gd.forderungen.removeIf(x -> x.schuldner.equals(B_ID));
            gd.pool.remove(D_ID);
            gd.richter.remove(A_ID);
            gd.gefaengnis = "";
            gd.setDirty();
            CrownsData d = CrownsData.get(server);
            d.elections.removeIf(x -> x.id == wahl[0]);
            d.nachrichten.removeIf(n -> n.an != null && (n.an.equals(B_ID) || n.an.equals(C_ID) || n.an.equals(D_ID)));
            d.setDirty();
            de.niklasmetzger.crownscore.gericht.GerichtService.buehne = de.niklasmetzger.crownscore.discord.DiscordBot.gerichtsBuehne();
            check("Klage: aufgeraeumt", true, "");
        });
    }

    private static net.minecraft.network.FriendlyByteBuf puffer(java.util.function.Consumer<net.minecraft.network.FriendlyByteBuf> schreiben) {
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        schreiben.accept(buf);
        return buf;
    }

    /** Wahlen und Parlament ueber den gemeinsamen Stimmzettel, Discord-Umfrage, Netzwerk, Auszaehlung. */
    private void stimmen(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Stimmen");
        if (a == null) a = fake(A_ID, "TestAlpha");
        if (b == null) b = fake(B_ID, "TestBeta");
        final FakePlayer c = fake(C_ID, "TestGamma");
        final Nation[] n = new Nation[1];
        final de.niklasmetzger.crownscore.data.Election[] w = new de.niklasmetzger.crownscore.data.Election[2];
        final String dB = "777777777777777777";
        step("Aufbau", () -> {
            CrownsData d = CrownsData.get(server);
            n[0] = new Nation("Stimmland", "STL");
            n[0].chef = A_ID;
            n[0].mitglieder.put(A_ID, "TestAlpha");
            n[0].mitglieder.put(B_ID, "TestBeta");
            n[0].wahlmodus = "DIREKT";
            d.nations.put(n[0].key(), n[0]);
            var e = new de.niklasmetzger.crownscore.data.Election();
            e.id = d.nextElectionId++;
            e.nation = n[0].key();
            e.titel = "Abstimmung";
            e.optionen.addAll(List.of("Hafen", "Burg"));
            e.start = de.niklasmetzger.crownscore.util.TimeUtil.now();
            e.ende = e.start + 600_000;
            d.elections.add(e);
            w[0] = e;
            var p = new de.niklasmetzger.crownscore.data.Election();
            p.id = d.nextElectionId++;
            p.parlament = true;
            p.titel = "Testresolution";
            p.optionen.addAll(List.of("Ja", "Nein", "Enthaltung"));
            p.start = e.start;
            p.ende = e.ende;
            d.elections.add(p);
            w[1] = p;
            de.niklasmetzger.crownscore.election.AbstimmungService.gestartet(server, e);
            de.niklasmetzger.crownscore.election.AbstimmungService.gestartet(server, p);
            check("Stimmen: aufgebaut", true, "");
        });
        step("Wahl in der Nation", () -> {
            String m = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, A_ID, w[0], "hafen", null);
            check("Stimmen: Buerger stimmt (Gross/Klein egal)", m.startsWith("§a") && "Hafen".equals(w[0].stimmen.get(A_ID.toString())), m);
            String fremd = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, C_ID, w[0], "Burg", null);
            check("Stimmen: Fremder darf nicht", fremd.startsWith("§c"), fremd);
            String falsch = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, B_ID, w[0], "Kirche", null);
            check("Stimmen: unbekannte Option", falsch.startsWith("§c"), falsch);
            n[0].wahlmodus = "PARLAMENT";
            String parl = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, B_ID, w[0], "Burg", null);
            check("Stimmen: Wahlmodus Parlament, nur Beamte", parl.startsWith("§c"), parl);
            n[0].wahlmodus = "DIREKT";
            CrownsData.get(server).discord.put(dB, B_ID);
            w[0].dcNachricht = "888000";
            de.niklasmetzger.crownscore.election.AbstimmungService.discordStimme(server, dB, "888000", 2, true);
            check("Stimmen: Discord-Umfrage zaehlt fuer verknuepfte Buerger", "Burg".equals(w[0].stimmen.get(B_ID.toString())), String.valueOf(w[0].stimmen));
            String imSpiel = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, B_ID, w[0], "Hafen", null);
            check("Stimmen: im Spiel geaendert", imSpiel.contains("geändert") && !w[0].dcStimmen.containsKey(dB), imSpiel);
            de.niklasmetzger.crownscore.election.AbstimmungService.discordStimme(server, dB, "888000", 2, false);
            check("Stimmen: alte Discord-Stimme zuruecknehmen loescht die neue nicht", "Hafen".equals(w[0].stimmen.get(B_ID.toString())), String.valueOf(w[0].stimmen));
        });
        step("Parlament", () -> {
            String nicht = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, B_ID, w[1], "Ja", null);
            check("Stimmen: im Parlament nur Chef und Beamte", nicht.startsWith("§c"), nicht);
            String ja = de.niklasmetzger.crownscore.election.AbstimmungService.stimmen(server, A_ID, w[1], "Ja", null);
            check("Stimmen: Chef stimmt fuer die Nation", ja.startsWith("§a") && "Ja".equals(w[1].stimmen.get(n[0].key())), ja);
        });
        step("Stimmzettel und Netz", () -> {
            try {
                var m = de.niklasmetzger.crownscore.election.AbstimmungService.class.getDeclaredMethod("eintraege", net.minecraft.server.level.ServerPlayer.class);
                m.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<de.niklasmetzger.crownscore.election.AbstimmungNetz.Eintrag> l = (List<de.niklasmetzger.crownscore.election.AbstimmungNetz.Eintrag>) m.invoke(null, a);
                check("Stimmzettel: Wahl und Parlament sichtbar", l.stream().anyMatch(x -> x.id() == w[0].id && x.darf() && x.eigene().equals("Hafen"))
                        && l.stream().anyMatch(x -> x.id() == w[1].id && x.eigene().equals("Ja")), l.toString());
                var st = new de.niklasmetzger.crownscore.election.AbstimmungNetz.Stand(true, l, "ok");
                var zurueck = de.niklasmetzger.crownscore.election.AbstimmungNetz.Stand.read(puffer(st::write));
                check("Stimmzettel: Netzwerk hin und zurueck", zurueck.eintraege().size() == l.size() && zurueck.eintraege().get(0).optionen().equals(l.get(0).optionen()), "");
                @SuppressWarnings("unchecked")
                List<de.niklasmetzger.crownscore.election.AbstimmungNetz.Eintrag> lc = (List<de.niklasmetzger.crownscore.election.AbstimmungNetz.Eintrag>) m.invoke(null, c);
                check("Stimmzettel: Fremder sieht die Nationswahl nicht", lc.stream().noneMatch(x -> x.id() == w[0].id), lc.toString());
            } catch (Exception ex) {
                check("Stimmzettel", false, ex.toString());
            }
            var e2 = de.niklasmetzger.crownscore.data.Election.fromNbt(w[0].toNbt());
            check("Stimmen: Felder gespeichert", e2.dcNachricht.equals("888000") && e2.stimmen.equals(w[0].stimmen), "");
        });
        step("Auszaehlen und Aufraeumen", () -> {
            CrownsData d = CrownsData.get(server);
            w[0].dcNachricht = "";
            de.niklasmetzger.crownscore.election.ElectionService.finish(server, d, w[0]);
            check("Stimmen: Ergebnis", w[0].beendet && w[0].ergebnis.startsWith("Hafen gewinnt"), w[0].ergebnis);
            de.niklasmetzger.crownscore.election.ElectionService.finish(server, d, w[1]);
            check("Stimmen: Parlament ausgezaehlt", w[1].ergebnis.startsWith("Ja gewinnt"), w[1].ergebnis);
            d.elections.remove(w[0]);
            d.elections.remove(w[1]);
            d.nations.remove(n[0].key());
            d.discord.remove(dB);
            d.setDirty();
            check("Stimmen: aufgeraeumt", true, "");
        });
    }

    /** Zeitung: Meldungen, Fakten aus Unterschieden, Modellantwort pruefen, Ausgabe ohne Modell, Postfach, Fotos. */
    private void zeitung(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Zeitung");
        if (a == null) a = fake(A_ID, "TestAlpha");
        final int[] vorher = {0};
        final String[] foto = {""};
        step("Meldungen und Fakten", () -> {
            de.niklasmetzger.crownscore.zeitung.ZeitungService.merken(null, "Die Nation Hanse erklärt Venedig den Krieg");
            de.niklasmetzger.crownscore.zeitung.ZeitungService.merken(null, "Urteil im Fall 3: Geldstrafe");
            de.niklasmetzger.crownscore.zeitung.ZeitungService.merken(null, "Neue Aufträge an der Börse");
            de.niklasmetzger.crownscore.zeitung.ZeitungService.everyMinute(server);
            var z = de.niklasmetzger.crownscore.zeitung.ZeitungData.get(server);
            List<String> r = new java.util.ArrayList<>();
            for (var m : z.meldungen) r.add(m.rubrik());
            check("Zeitung: Meldungen mit Rubrik", r.contains("Krieg") && r.contains("Gericht") && r.contains("Wirtschaft"), r.toString());
            // Neue Nation und ein Boersengeschaeft seit dem letzten Schnappschuss
            try {
                var sammeln = Class.forName("de.niklasmetzger.crownscore.zeitung.ZeitungFakten").getDeclaredMethod("schnappschuss", MinecraftServer.class, CrownsData.class);
                sammeln.setAccessible(true);
                z.schnappschuss = sammeln.invoke(null, server, CrownsData.get(server)).toString();
            } catch (Exception ex) {
                check("Zeitung: Schnappschuss", false, ex.toString());
            }
            Nation x = new Nation("Zeitungsland", "ZTL");
            x.chef = A_ID;
            CrownsData.get(server).nations.put(x.key(), x);
            de.niklasmetzger.crownscore.boerse.BoerseData.get(server).handel(new de.niklasmetzger.crownscore.boerse.BoerseData.Handel(
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), 25, 4, de.niklasmetzger.crownscore.util.TimeUtil.now(), "TestAlpha", "TestBeta"));
            z.letzteAusgabe = de.niklasmetzger.crownscore.util.TimeUtil.now() - 1000;
            vorher[0] = z.ausgaben.size();
        });
        step("Modellantwort", () -> {
            try {
                Class<?> nim = Class.forName("de.niklasmetzger.crownscore.zeitung.ZeitungNim");
                var json = nim.getDeclaredMethod("json", String.class);
                json.setAccessible(true);
                var o = (com.google.gson.JsonObject) json.invoke(null, "<think>ueberlegen</think> Hier: ```json\n{\"schlagzeile\":\"Krieg!\",\"artikel\":[{\"rubrik\":\"Krieg\",\"titel\":\"T\",\"text\":\"Text — mit Strich\",\"foto\":\"f999\"}],\"kurz\":[\"a\"]}\n```");
                check("Zeitung: JSON aus Modellantwort", o != null && o.get("schlagzeile").getAsString().equals("Krieg!"), String.valueOf(o));
                Class<?> fotoKl = Class.forName("de.niklasmetzger.crownscore.zeitung.ZeitungNim$Foto");
                var pruefen = nim.getDeclaredMethod("pruefen", com.google.gson.JsonObject.class, List.class);
                pruefen.setAccessible(true);
                var k = fotoKl.getDeclaredConstructors()[0];
                k.setAccessible(true);
                Object f1 = k.newInstance("f1", "Gericht", "", "TestAlpha", "Hafen", true);
                var p = (com.google.gson.JsonObject) pruefen.invoke(null, o, List.of(f1));
                var art = p.getAsJsonArray("artikel").get(0).getAsJsonObject();
                check("Zeitung: unbekanntes Foto entfernt, Foto in die Galerie", art.get("foto").getAsString().isEmpty()
                        && p.getAsJsonArray("galerie").size() == 1, p.toString());
                check("Zeitung: Gedankenstriche entfernt", !art.get("text").getAsString().contains("—"), art.get("text").getAsString());
            } catch (Exception ex) {
                check("Zeitung: Modellantwort", false, ex.toString());
            }
        });
        step("Foto einreichen", () -> {
            try {
                var img = new java.awt.image.BufferedImage(320, 180, java.awt.image.BufferedImage.TYPE_INT_RGB);
                var g = img.createGraphics();
                g.setColor(new java.awt.Color(80, 140, 200));
                g.fillRect(0, 0, 320, 180);
                g.dispose();
                var out = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(img, "jpg", out);
                byte[] jpg = out.toByteArray();
                var teil = Class.forName("de.niklasmetzger.crownscore.zeitung.ZeitungFotos").getDeclaredMethod("teil", net.minecraft.server.level.ServerPlayer.class,
                        de.niklasmetzger.crownscore.zeitung.ZeitungNetz.FotoTeil.class);
                teil.setAccessible(true);
                var z = de.niklasmetzger.crownscore.zeitung.ZeitungData.get(server);
                int vor = z.fotos.size();
                int stueck = 2, laenge = (jpg.length + 1) / 2;
                for (int i = 0; i < stueck; i++) {
                    byte[] d = java.util.Arrays.copyOfRange(jpg, i * laenge, Math.min(jpg.length, (i + 1) * laenge));
                    teil.invoke(null, a, new de.niklasmetzger.crownscore.zeitung.ZeitungNetz.FotoTeil(0, i, stueck, d, i == 0 ? "Testbild" : ""));
                }
                check("Zeitung: Foto aus zwei Stuecken gespeichert", z.fotos.size() == vor + 1 && z.fotos.get(z.fotos.size() - 1).unterschrift().equals("Testbild"), "");
                foto[0] = z.fotos.get(z.fotos.size() - 1).id();
                check("Zeitung: Foto lesbar", de.niklasmetzger.crownscore.zeitung.ZeitungFotos.lesen(server, foto[0]) != null, foto[0]);
                teil.invoke(null, a, new de.niklasmetzger.crownscore.zeitung.ZeitungNetz.FotoTeil(0, 0, 1, new byte[]{1, 2, 3}, "kaputt"));
                check("Zeitung: kaputtes Bild verworfen", z.fotos.size() == vor + 1, "");
                teil.invoke(null, a, new de.niklasmetzger.crownscore.zeitung.ZeitungNetz.FotoTeil(12345, 0, 1, jpg, "ohne Anfrage"));
                check("Zeitung: Foto ohne Anfrage verworfen", z.fotos.size() == vor + 1, "");
            } catch (Exception ex) {
                check("Zeitung: Foto", false, ex.toString());
            }
            // A soll die Zeitung bekommen
            var r = CrownsData.get(server).activity.computeIfAbsent(A_ID, k -> new de.niklasmetzger.crownscore.data.ActivityRecord());
            r.name = "TestAlpha";
            r.zuletztOnline = de.niklasmetzger.crownscore.util.TimeUtil.now();
            String m = de.niklasmetzger.crownscore.zeitung.ZeitungService.erstellen(server, null);
            check("Zeitung: Redaktion schreibt", m.startsWith("§a"), m);
        });
        stepUntil("Zeitung: Ausgabe erschienen", () -> de.niklasmetzger.crownscore.zeitung.ZeitungData.get(server).ausgaben.size() > vorher[0], 1200);
        step("Ausgabe pruefen", () -> {
            var z = de.niklasmetzger.crownscore.zeitung.ZeitungData.get(server);
            int nr = z.ausgaben.get(z.ausgaben.size() - 1).nr();
            try {
                var laden = de.niklasmetzger.crownscore.zeitung.ZeitungService.class.getDeclaredMethod("laden", MinecraftServer.class, int.class);
                laden.setAccessible(true);
                var o = (com.google.gson.JsonObject) laden.invoke(null, server, nr);
                String alles = o == null ? "" : o.toString();
                LOG.info("[CCTEST] Ausgabe {}: {}", nr, alles.length() > 1500 ? alles.substring(0, 1500) : alles);
                check("Zeitung: Ausgabe gespeichert mit Artikeln", o != null && o.getAsJsonArray("artikel").size() > 0 && o.get("nr").getAsInt() == nr, "");
                check("Zeitung: neue Nation steht drin", alles.contains("Zeitungsland"), "");
                check("Zeitung: Boersengeschaeft steht drin", alles.contains("Diamant") || alles.contains("Diamond"), "");
                check("Zeitung: Foto in der Ausgabe", alles.contains(foto[0]), "");
            } catch (Exception ex) {
                check("Zeitung: Ausgabe", false, ex.toString());
            }
            var post = de.niklasmetzger.crownscore.handel.Postfach.von(CrownsData.get(server), A_ID);
            var mitZeitung = post.stream().filter(x -> !x.anhang.isEmpty() && de.niklasmetzger.crownscore.zeitung.ZeitungItem.nr(x.anhang) == nr).findFirst();
            check("Zeitung: liegt im Postfach als Gegenstand", mitZeitung.isPresent(), post.size() + " Nachrichten");
            mitZeitung.ifPresent(x -> check("Zeitung: Gegenstand traegt Name und Nummer", x.anhang.getHoverName().getString().contains("Nr. " + nr), x.anhang.getHoverName().getString()));
            check("Zeitung: Meldungen abgearbeitet, Orte geleert", z.orte.isEmpty() && z.meldungen.stream().noneMatch(m -> m.text().contains("Hanse erklärt")), z.meldungen.size() + " Meldungen");
            var nachricht = mitZeitung.orElse(null);
            if (nachricht != null) {
                var n2 = de.niklasmetzger.crownscore.data.Nachricht.fromNbt(nachricht.toNbt());
                check("Zeitung: Anhang gespeichert", !n2.anhang.isEmpty() && de.niklasmetzger.crownscore.zeitung.ZeitungItem.nr(n2.anhang) == nr, "");
            }
            var k = de.niklasmetzger.crownscore.boerse.BoerseRegistry.KAMERA.get();
            check("Zeitung: Reporter-Kamera mit Rezept", server.getRecipeManager().getRecipes().stream().anyMatch(rz -> rz.getResultItem(server.registryAccess()).is(k)), "");
        });
        step("Aufraeumen", () -> {
            CrownsData d = CrownsData.get(server);
            d.nations.remove(new Nation("Zeitungsland", "ZTL").key());
            d.nachrichten.removeIf(n -> A_ID.equals(n.an) && !n.anhang.isEmpty());
            d.setDirty();
            de.niklasmetzger.crownscore.zeitung.ZeitungFotos.loeschen(server, foto[0]);
            check("Zeitung: aufgeraeumt", true, "");
        });
    }

    /**
     * Beispielausgabe: liest zeitung/demo.json (Inhalt wie vom Sprachmodell, Fotos schon in zeitung/fotos) und
     * veroeffentlicht sie wie eine echte Ausgabe (Datei, Postfach, Discord).
     */
    private void zeitungDemo(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Zeitungdemo");
        step("Veroeffentlichen", () -> {
            try {
                var dir = de.niklasmetzger.crownscore.zeitung.ZeitungService.ordner(server);
                var json = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(dir.resolve("demo.json"))).getAsJsonObject();
                var z = de.niklasmetzger.crownscore.zeitung.ZeitungData.get(server);
                int nr = z.naechsteNr();
                String datum = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", java.util.Locale.GERMAN));
                String name = de.niklasmetzger.crownscore.config.CrownsConfig.ZEITUNG_NAME.get();
                json.addProperty("nr", nr);
                json.addProperty("datum", datum);
                json.addProperty("name", name);
                java.nio.file.Files.writeString(dir.resolve("ausgaben").resolve(nr + ".json"), json.toString());
                z.ausgaben.add(new de.niklasmetzger.crownscore.zeitung.ZeitungData.Ausgabe(nr, de.niklasmetzger.crownscore.util.TimeUtil.now(), datum,
                        json.get("schlagzeile").getAsString()));
                z.setDirty();
                var verteilen = de.niklasmetzger.crownscore.zeitung.ZeitungService.class.getDeclaredMethod("verteilen", MinecraftServer.class, int.class,
                        String.class, String.class, String.class);
                verteilen.setAccessible(true);
                verteilen.invoke(null, server, nr, datum, name, json.get("schlagzeile").getAsString());
                var discord = de.niklasmetzger.crownscore.zeitung.ZeitungService.class.getDeclaredMethod("discord", MinecraftServer.class, com.google.gson.JsonObject.class);
                discord.setAccessible(true);
                discord.invoke(null, server, json);
                check("Zeitungdemo: Ausgabe " + nr + " veroeffentlicht", true, "");
            } catch (Exception ex) {
                check("Zeitungdemo", false, ex.toString());
            }
        });
    }

    /** Lieferauftraege mit Frist und Preisverlauf der Boerse. */
    private void lieferung(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Lieferung");
        step("Frist", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            var x = new de.niklasmetzger.crownscore.boerse.Auftrag();
            x.id = bd.nextId++;
            x.typ = de.niklasmetzger.crownscore.boerse.Auftrag.Typ.GESUCH;
            x.konto = "p:" + C_ID;
            x.name = "TestGamma";
            x.ersteller = C_ID;
            x.ware = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
            x.menge = 1;
            x.preise.add(new de.niklasmetzger.crownscore.boerse.BoerseNetz.Preis(4, net.minecraft.world.item.ItemStack.EMPTY, 0));
            x.lose = 500;
            x.loseGesamt = 500;
            x.erstellt = de.niklasmetzger.crownscore.util.TimeUtil.now();
            x.frist = x.erstellt + 3_600_000;
            var x2 = de.niklasmetzger.crownscore.boerse.Auftrag.fromNbt(x.toNbt());
            check("Lieferauftrag: Frist gespeichert", x2.frist == x.frist, "");
            bd.auftraege.put(x.id, x);
            double vor = bd.guthaben.getOrDefault(C_ID, 0.0);
            de.niklasmetzger.crownscore.boerse.BoerseService.everyMinute(server);
            check("Lieferauftrag: vor der Frist offen", bd.auftraege.containsKey(x.id), "");
            x.lose = 200;
            x.frist = de.niklasmetzger.crownscore.util.TimeUtil.now() - 1;
            de.niklasmetzger.crownscore.boerse.BoerseService.everyMinute(server);
            double nach = bd.guthaben.getOrDefault(C_ID, 0.0);
            check("Lieferauftrag: nach der Frist geschlossen", !bd.auftraege.containsKey(x.id), "");
            check("Lieferauftrag: Rest der Treuhand zurueck (200 x 4)", Math.abs(nach - vor - 800) < 0.01, vor + " -> " + nach);
            bd.guthaben.remove(C_ID);
            CrownsData.get(server).nachrichten.removeIf(n -> C_ID.equals(n.an));
        });
        step("Preisverlauf", () -> {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            long jetzt = de.niklasmetzger.crownscore.util.TimeUtil.now();
            var smaragd = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD);
            var buch = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(
                    net.minecraft.world.item.enchantment.Enchantments.MENDING, 1));
            int vor = bd.handel.size();
            bd.handel(new de.niklasmetzger.crownscore.boerse.BoerseData.Handel(smaragd, 10, 5, jetzt - 2 * 86_400_000L, "A", "B"));
            bd.handel(new de.niklasmetzger.crownscore.boerse.BoerseData.Handel(smaragd, 14, 5, jetzt, "A", "B"));
            bd.handel(new de.niklasmetzger.crownscore.boerse.BoerseData.Handel(smaragd, 16, 15, jetzt, "A", "B"));
            bd.handel(new de.niklasmetzger.crownscore.boerse.BoerseData.Handel(buch, 300, 1, jetzt, "A", "B"));
            var p = de.niklasmetzger.crownscore.boerse.BoerseService.preise(server);
            var sm = p.liste().stream().filter(i -> i.item().is(net.minecraft.world.item.Items.EMERALD)).findFirst().orElse(null);
            check("Preise: Smaragd im Verlauf", sm != null, "");
            if (sm != null) {
                check("Preise: Tagesschnitt heute gewichtet (14x5 + 16x15) / 20 = 15.5", Math.abs(sm.tage()[29] - 15.5) < 0.01, String.valueOf(sm.tage()[29]));
                check("Preise: vorgestern 10", Math.abs(sm.tage()[27] - 10) < 0.01 && Double.isNaN(sm.tage()[28]), sm.tage()[27] + " / " + sm.tage()[28]);
                check("Preise: letzter Preis und Menge 30 Tage", Math.abs(sm.letzter() - 16) < 0.01 && sm.menge30() >= 25, sm.letzter() + " / " + sm.menge30());
            }
            check("Preise: Verzauberungsbuch eigener Eintrag", p.liste().stream().anyMatch(i -> i.item().is(net.minecraft.world.item.Items.ENCHANTED_BOOK)), "");
            var zurueck = de.niklasmetzger.crownscore.boerse.BoerseNetz.Preise.read(puffer(p::write));
            check("Preise: Netzwerk hin und zurueck", zurueck.liste().size() == p.liste().size(), "");
            var bd2 = de.niklasmetzger.crownscore.boerse.BoerseData.load(bd.save(new net.minecraft.nbt.CompoundTag()));
            check("Preise: Geschaefte gespeichert", bd2.handel.size() == bd.handel.size(), "");
            while (bd.handel.size() > vor) bd.handel.remove(bd.handel.size() - 1);
            bd.setDirty();
        });
        step("Discord-Karte nur mit entdeckten Staedten", () -> {
            CrownsData d = CrownsData.get(server);
            var s = new de.niklasmetzger.crownscore.data.Stadt();
            s.name = "Kartentest";
            s.nation = "niemand_kartentest";
            s.dim = "minecraft:overworld";
            s.pos = new BlockPos(1000, 64, 1000);
            s.bestaetigt = true;
            d.staedte.add(s);
            try {
                var kl = Class.forName("de.niklasmetzger.crownscore.discord.KartenBild");
                var m = kl.getDeclaredMethod("stand", CrownsData.class, UUID.class, boolean.class);
                m.setAccessible(true);
                java.util.function.Function<Object, Integer> anzahl = st -> {
                    try {
                        var f = st.getClass().getDeclaredMethod("staedte");
                        f.setAccessible(true);
                        return ((List<?>) f.invoke(st)).size();
                    } catch (Exception ex) {
                        return -1;
                    }
                };
                int ohne = anzahl.apply(m.invoke(null, d, C_ID, false));
                int admin = anzahl.apply(m.invoke(null, d, null, true));
                int niemand = anzahl.apply(m.invoke(null, d, null, false));
                s.entdeckt.add(C_ID);
                int mit = anzahl.apply(m.invoke(null, d, C_ID, false));
                check("Karte: unentdeckte Stadt fehlt, entdeckte erscheint", mit == ohne + 1, ohne + " -> " + mit);
                check("Karte: Admin sieht alle, ohne Verknuepfung keine", admin >= mit && niemand == 0, admin + " / " + niemand);
            } catch (Exception ex) {
                check("Karte", false, ex.toString());
            }
            d.staedte.remove(s);
        });
    }

    /** Startpaket: Speichern, Erkennung neuer Spieler, Plaetze, Ueberlauf, Truhenlayout. */
    private void startpaket(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Startpaket");
        step("Startpaket", () -> {
            var sp = de.niklasmetzger.crownscore.startpaket.StartpaketData.get(server);
            ItemStack[] alt = new ItemStack[sp.items.length];
            for (int i = 0; i < alt.length; i++) alt[i] = sp.items[i].copy();
            double altGeld = sp.geld;
            boolean altAktiv = sp.aktiv;
            try {
                java.util.Arrays.fill(sp.items, ItemStack.EMPTY);
                sp.items[0] = new ItemStack(net.minecraft.world.item.Items.BREAD, 3);
                sp.items[39] = new ItemStack(net.minecraft.world.item.Items.IRON_HELMET);
                sp.items[40] = new ItemStack(net.minecraft.world.item.Items.SHIELD);
                sp.geld = 0;
                var kopie = de.niklasmetzger.crownscore.startpaket.StartpaketData.load(sp.save(new net.minecraft.nbt.CompoundTag()));
                check("Startpaket: Speichern und Laden", kopie.anzahl() == 3 && kopie.items[39].is(net.minecraft.world.item.Items.IRON_HELMET)
                        && kopie.items[0].getCount() == 3 && kopie.aktiv == sp.aktiv, kopie.anzahl() + "");
                check("Startpaket: Truhenlayout (Inventar, Leiste, Helm, Schuhe, Zweithand)",
                        de.niklasmetzger.crownscore.startpaket.StartpaketMenu.inventarPlatz(0) == 9
                                && de.niklasmetzger.crownscore.startpaket.StartpaketMenu.inventarPlatz(27) == 0
                                && de.niklasmetzger.crownscore.startpaket.StartpaketMenu.inventarPlatz(36) == 39
                                && de.niklasmetzger.crownscore.startpaket.StartpaketMenu.inventarPlatz(39) == 36
                                && de.niklasmetzger.crownscore.startpaket.StartpaketMenu.inventarPlatz(40) == 40, "");
                FakePlayer e = fake(D_ID, "TestDelta");
                e.getInventory().clearContent();
                sp.erhalten.remove(D_ID);
                var leave = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.LEAVE_GAME);
                e.getStats().setValue(e, leave, 0);
                check("Startpaket: nie online gewesen = neu", de.niklasmetzger.crownscore.startpaket.StartpaketService.neu(e), "");
                int n = de.niklasmetzger.crownscore.startpaket.StartpaketService.ausgeben(e);
                var inv = e.getInventory();
                check("Startpaket: alles auf seinem Platz", n == 3 && inv.getItem(0).is(net.minecraft.world.item.Items.BREAD) && inv.getItem(0).getCount() == 3
                        && inv.getItem(39).is(net.minecraft.world.item.Items.IRON_HELMET) && inv.getItem(40).is(net.minecraft.world.item.Items.SHIELD), n + "");
                check("Startpaket: danach nicht mehr neu", !de.niklasmetzger.crownscore.startpaket.StartpaketService.neu(e), "");
                inv.clearContent();
                inv.setItem(0, new ItemStack(net.minecraft.world.item.Items.DIRT));
                de.niklasmetzger.crownscore.startpaket.StartpaketService.ausgeben(e);
                check("Startpaket: belegter Platz, Gegenstand landet woanders", inv.getItem(0).is(net.minecraft.world.item.Items.DIRT)
                        && inv.countItem(net.minecraft.world.item.Items.BREAD) == 3, inv.countItem(net.minecraft.world.item.Items.BREAD) + "");
                sp.erhalten.remove(D_ID);
                e.getStats().setValue(e, leave, 1);
                check("Startpaket: wer schon online war, ist nicht neu", !de.niklasmetzger.crownscore.startpaket.StartpaketService.neu(e), "");
                e.getStats().setValue(e, leave, 0);
                inv.clearContent();
                java.util.Arrays.fill(sp.items, ItemStack.EMPTY);
                check("Startpaket: leer erkannt", sp.leer(), "");
            } finally {
                for (int i = 0; i < alt.length; i++) sp.items[i] = alt[i];
                sp.geld = altGeld;
                sp.aktiv = altAktiv;
                sp.erhalten.remove(D_ID);
                sp.setDirty();
            }
        });
    }

    /** Rueckruf: Rezept (geladen und aus Mod-Dateien), Module, Einziehen aus Inventar/Endertruhe/Rucksack/Shulker, Erstattung. */
    private void rueckruf(MinecraftServer srv) {
        server = srv;
        lvl = srv.overworld();
        pass = fail = 0;
        steps.clear();
        LOG.info("[CCTEST] START Rueckruf");
        step("Rueckruf", () -> {
            var rd = de.niklasmetzger.crownscore.rueckruf.RueckrufData.get(server);
            var helm = de.niklasmetzger.crownscore.rueckruf.RueckrufService.item("mekanism:mekasuit_helmet");
            var schuhe = de.niklasmetzger.crownscore.rueckruf.RueckrufService.item("mekanism:mekasuit_boots");
            var hose = de.niklasmetzger.crownscore.rueckruf.RueckrufService.item("mekanism:mekasuit_pants");
            var brust = de.niklasmetzger.crownscore.rueckruf.RueckrufService.item("mekanism:mekasuit_bodyarmor");
            var rucksackItem = de.niklasmetzger.crownscore.rueckruf.RueckrufService.item("sophisticatedbackpacks:backpack");
            if (helm == null || schuhe == null || hose == null || brust == null || rucksackItem == null) {
                check("Rueckruf: Mekanism und Sophisticated Backpacks geladen", false, "fehlen auf dem Testserver");
                return;
            }
            FakePlayer e = fake(D_ID, "TestDelta");
            var alt = new java.util.LinkedHashSet<>(rd.items);
            int altProt = rd.protokoll.size();
            java.util.function.Function<java.util.List<ItemStack>, String> txt = l -> {
                StringBuilder b = new StringBuilder();
                for (ItemStack x : l) b.append(x.getCount()).append("x").append(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(x.getItem())).append(" ");
                return b.toString();
            };
            java.util.function.BiFunction<java.util.List<ItemStack>, String, Integer> zahl = (l, id) -> {
                int n = 0;
                for (ItemStack x : l) if (id.equals(String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(x.getItem())))) n += x.getCount();
                return n;
            };
            try {
                de.niklasmetzger.crownscore.rueckruf.RueckrufService.cacheLeeren();
                var er = de.niklasmetzger.crownscore.rueckruf.RueckrufService.erstattung(server, helm);
                check("Rueckruf: Rezept MekaSuit-Helm gefunden (4 HDPE, Netheritehelm)", er.isPresent()
                        && zahl.apply(er.get().zutaten(), "mekanism:hdpe_sheet") == 4 && zahl.apply(er.get().zutaten(), "minecraft:netherite_helmet") == 1,
                        er.map(x -> txt.apply(x.zutaten())).orElse("leer"));
                var datei = de.niklasmetzger.crownscore.rueckruf.RueckrufService.ausDateien(server, helm);
                check("Rueckruf: Rezept auch aus der Mod-Datei (wenn KubeJS es entfernt)", datei != null
                        && zahl.apply(datei.zutaten(), "mekanism:hdpe_sheet") == 4, datei == null ? "null" : txt.apply(datei.zutaten()) + datei.quelle());
                ItemStack mitModul = new ItemStack(helm);
                net.minecraft.nbt.CompoundTag mods = new net.minecraft.nbt.CompoundTag();
                net.minecraft.nbt.CompoundTag eu = new net.minecraft.nbt.CompoundTag();
                eu.putInt("amount", 4);
                eu.putBoolean("enabled", true);
                mods.put("mekanism:energy_unit", eu);
                mitModul.getOrCreateTagElement("mekData").put("modules", mods);
                var zurueck = de.niklasmetzger.crownscore.rueckruf.RueckrufService.erstattungFuer(server, mitModul);
                check("Rueckruf: eingebaute Module kommen mit zurueck", zahl.apply(zurueck, "mekanism:module_energy_unit") == 4
                        && zahl.apply(zurueck, "mekanism:hdpe_sheet") == 4, txt.apply(zurueck));

                var inv = e.getInventory();
                inv.clearContent();
                e.getEnderChestInventory().clearContent();
                CrownsData.get(server).nachrichten.removeIf(n -> D_ID.equals(n.an));
                rd.items.clear();
                rd.items.add("mekanism:mekasuit_helmet");
                rd.items.add("mekanism:mekasuit_boots");
                rd.items.add("mekanism:mekasuit_pants");
                rd.items.add("mekanism:mekasuit_bodyarmor");
                inv.setItem(39, mitModul.copy());
                ItemStack beutel = new ItemStack(rucksackItem);
                var h = beutel.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).orElse(null);
                check("Rueckruf: Rucksack hat einen Item-Handler", h != null, "");
                if (h != null) h.insertItem(0, new ItemStack(schuhe), false);
                inv.setItem(5, beutel);
                e.getEnderChestInventory().setItem(3, new ItemStack(hose));
                ItemStack kiste = new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX);
                net.minecraft.nbt.ListTag kl = new net.minecraft.nbt.ListTag();
                net.minecraft.nbt.CompoundTag kt = new ItemStack(schuhe).save(new net.minecraft.nbt.CompoundTag());
                kt.putByte("Slot", (byte) 0);
                kl.add(kt);
                kiste.getOrCreateTagElement("BlockEntityTag").put("Items", kl);
                inv.setItem(6, kiste);
                inv.setItem(7, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
                var weg = de.niklasmetzger.crownscore.rueckruf.RueckrufService.einziehen(e);
                check("Rueckruf: Ruestung, Endertruhe, Rucksack und Shulker durchsucht (4 Stueck)", weg.size() == 4, txt.apply(weg));
                boolean nochDa = false;
                for (int i = 0; i < inv.getContainerSize(); i++) if (rd.items.contains(String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(inv.getItem(i).getItem())))) nochDa = true;
                check("Rueckruf: nichts Gesperrtes mehr im Inventar, Endertruhe leer, Rest bleibt", !nochDa && e.getEnderChestInventory().getItem(3).isEmpty()
                        && inv.getItem(7).getCount() == 5, "");
                var hNach = inv.getItem(5).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).orElse(null);
                check("Rueckruf: eigener Rucksack ist leer, nicht weg", hNach != null && hNach.getStackInSlot(0).isEmpty(), "");
                check("Rueckruf: Shulker ist leer", inv.getItem(6).getTagElement("BlockEntityTag").getList("Items", 10).isEmpty(), "");
                ItemStack paket = ItemStack.EMPTY;
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack x = inv.getItem(i);
                    if (x.getHoverName().getString().startsWith("Rückruf")) paket = x;
                }
                java.util.List<ItemStack> inhalt = new java.util.ArrayList<>();
                if (!paket.isEmpty()) {
                    var hp = paket.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).orElse(null);
                    if (hp != null) for (int i = 0; i < hp.getSlots(); i++) if (!hp.getStackInSlot(i).isEmpty()) inhalt.add(hp.getStackInSlot(i));
                }
                check("Rueckruf: Erstattung als Sophisticated-Rucksack im Inventar",
                        String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(paket.getItem())).startsWith("sophisticatedbackpacks:"),
                        String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(paket.getItem())));
                check("Rueckruf: Rucksack enthaelt Zutaten aller 4 Stuecke plus Module", zahl.apply(inhalt, "mekanism:module_energy_unit") == 4
                        && zahl.apply(inhalt, "minecraft:netherite_helmet") == 1 && zahl.apply(inhalt, "minecraft:netherite_boots") == 2
                        && zahl.apply(inhalt, "minecraft:netherite_leggings") == 1, txt.apply(inhalt));
                check("Rueckruf: protokolliert", rd.protokoll.size() == altProt + 4, rd.protokoll.size() - altProt + "");

                inv.clearContent();
                for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(net.minecraft.world.item.Items.DIRT, 64));
                inv.setItem(38, new ItemStack(brust));
                de.niklasmetzger.crownscore.rueckruf.RueckrufService.einziehen(e);
                boolean post = CrownsData.get(server).nachrichten.stream().anyMatch(n -> D_ID.equals(n.an) && !n.anhang.isEmpty());
                check("Rueckruf: Inventar voll, Rucksack kommt ins Postfach", post && inv.getItem(38).isEmpty(), "");
                e.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                inv.setItem(38, new ItemStack(brust));
                de.niklasmetzger.crownscore.rueckruf.RueckrufService.einziehen(e);
                check("Rueckruf: Kreativmodus wird nicht durchsucht", !inv.getItem(38).isEmpty(), "");
                e.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                inv.clearContent();
                CrownsData.get(server).nachrichten.removeIf(n -> D_ID.equals(n.an));
                var ev = new de.niklasmetzger.crownscore.rueckruf.RueckrufService.Events();
                ev.onTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END, e));
                check("Rueckruf: sauberes Inventar bleibt unberuehrt", inv.isEmpty(), "");
                inv.setItem(12, new ItemStack(brust));
                ev.onTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END, e));
                boolean erstattet = false;
                for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).getHoverName().getString().startsWith("Rückruf")) erstattet = true;
                check("Rueckruf: sofort im naechsten Tick eingezogen und erstattet", inv.getItem(12).isEmpty() && erstattet, "");
                e.containerMenu.setCarried(new ItemStack(brust));
                ev.onTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END, e));
                check("Rueckruf: auch am Mauszeiger", e.containerMenu.getCarried().isEmpty(), "");
                e.containerMenu.setCarried(ItemStack.EMPTY);
            } finally {
                rd.items.clear();
                rd.items.addAll(alt);
                while (rd.protokoll.size() > altProt) rd.protokoll.remove(rd.protokoll.size() - 1);
                rd.setDirty();
                e.getInventory().clearContent();
                e.getEnderChestInventory().clearContent();
                CrownsData.get(server).nachrichten.removeIf(n -> D_ID.equals(n.an));
            }
        });
    }
}
