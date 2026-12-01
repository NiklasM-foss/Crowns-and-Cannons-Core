package de.niklasmetzger.crownscore.boerse;

import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import de.niklasmetzger.crownscore.economy.Economy;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.treasury.TreasuryService;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.Perms;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Warenboerse: Angebote und Gesuche mit Treuhand, Lieferung von Lager zu Lager und Gebuehr an die Staatskasse.
 * Die Lieferung laeuft ueber {@link #liefern}, damit spaeter ein Zugsystem sie uebernehmen kann.
 */
public final class BoerseService {
    /** Offene Oberflaeche je Spieler: an welchem Anschluss (null = ohne Lager, z.B. /boerse). */
    private record Sitzung(ResourceKey<Level> dim, BlockPos pos) {}

    private static final Map<UUID, Sitzung> SITZUNGEN = new HashMap<>();

    private BoerseService() {}

    // ---- Oeffnen und Stand ------------------------------------------------

    /** Darf der Spieler mit diesem Anschluss handeln (Besitzer, bei einer Nation Staatschef oder Beamte)? */
    static boolean darf(ServerPlayer p, AnschlussBlockEntity be) {
        if (!be.nation.isEmpty()) {
            Nation n = CrownsData.get(p.server).nations.get(be.nation);
            return n != null && n.isBeamter(p.getUUID());
        }
        return p.getUUID().equals(be.besitzer);
    }

    public static void oeffnen(ServerPlayer p, AnschlussBlockEntity be) {
        if (!CrownsConfig.BOERSE_AKTIV.get()) {
            Msg.player(p, "§cDie Warenbörse ist ausgeschaltet.");
            return;
        }
        if (!darf(p, be)) {
            Msg.player(p, "§eDieser Anschluss gehört " + (be.nation.isEmpty() ? be.besitzerName : "der Nation " + nationName(p.server, be.nation))
                    + ". Du siehst die Börse ohne Lager.");
            ohneLager(p);
            return;
        }
        SITZUNGEN.put(p.getUUID(), new Sitzung(be.getLevel().dimension(), be.getBlockPos()));
        senden(p, true, "");
    }

    public static void ohneLager(ServerPlayer p) {
        if (!CrownsConfig.BOERSE_AKTIV.get()) {
            Msg.player(p, "§cDie Warenbörse ist ausgeschaltet.");
            return;
        }
        SITZUNGEN.remove(p.getUUID());
        senden(p, true, "");
    }

    /** Anschluss der offenen Sitzung, wenn er noch steht, nah genug ist und der Spieler ihn nutzen darf. */
    static AnschlussBlockEntity anschluss(ServerPlayer p) {
        Sitzung s = SITZUNGEN.get(p.getUUID());
        if (s == null || p.level().dimension() != s.dim() || p.blockPosition().distSqr(s.pos()) > 12 * 12) return null;
        if (!(p.level().getBlockEntity(s.pos()) instanceof AnschlussBlockEntity be) || !darf(p, be)) return null;
        return be;
    }

    static String spielerKonto(ServerPlayer p) {
        return "p:" + p.getUUID();
    }

    static void senden(ServerPlayer p, boolean oeffnen, String meldung) {
        if (!CcNetwork.present(p)) {
            Msg.player(p, "§cFür die Warenbörse brauchst du Crowns Core im Spiel (Modpack).");
            return;
        }
        BoerseData d = BoerseData.get(p.server);
        AnschlussBlockEntity be = anschluss(p);
        Lager lager = be == null ? null : be.lager();
        String konto = be != null ? be.konto() : spielerKonto(p);
        List<BoerseNetz.Posten> bestand = new ArrayList<>();
        if (lager != null && lager.bereit()) {
            List<BoerseData.Posten> l = lager.bestand();
            l.sort((x, y) -> Long.compare(y.anzahl, x.anzahl));
            for (BoerseData.Posten x : l) {
                if (bestand.size() >= 1500) break;
                bestand.add(new BoerseNetz.Posten(x.proto, x.anzahl));
            }
        }
        List<BoerseNetz.Eintrag> auftraege = new ArrayList<>();
        for (Auftrag a : d.auftraege.values()) {
            auftraege.add(new BoerseNetz.Eintrag(a.id, a.typ == Auftrag.Typ.GESUCH, a.name, a.ware, a.menge, List.copyOf(a.preise),
                    a.lose, a.loseGesamt, eigen(p, a), a.frist > 0 ? Math.max(1, a.frist - TimeUtil.now()) : 0));
        }
        List<BoerseNetz.Posten> fach = new ArrayList<>();
        for (BoerseData.Posten x : d.abholfach.getOrDefault(konto, List.of())) fach.add(new BoerseNetz.Posten(x.proto, x.anzahl));
        String an = be == null ? "" : (be.nation.isEmpty() ? "Anschluss von " + be.besitzerName : "Anschluss der Nation " + nationName(p.server, be.nation))
                + ": " + (lager == null ? "?" : lager.beschreibung());
        CcNetwork.send(p, new BoerseNetz.Stand(oeffnen, an, lager != null && lager.bereit(), kontoName(p.server, konto), kontostand(p, konto),
                gebuehrSatz(p.server, nationVon(p.server, konto)), bestand, auftraege, fach, meldung));
    }

    /** Gehoert der Auftrag dem Spieler (eigenes Konto oder Nation, fuer die er handeln darf)? */
    static boolean eigen(ServerPlayer p, Auftrag a) {
        if (a.konto.equals(spielerKonto(p))) return true;
        if (a.nation()) {
            Nation n = CrownsData.get(p.server).nations.get(a.konto.substring(2));
            return n != null && n.isBeamter(p.getUUID());
        }
        return false;
    }

    // ---- Handlungen aus der Oberflaeche -------------------------------------

    public static void aktion(ServerPlayer p, BoerseNetz.Aktion a) {
        if (!CrownsConfig.BOERSE_AKTIV.get()) return;
        senden(p, false, ausfuehren(p, a));
    }

    /** Fuehrt eine Handlung aus und gibt die Meldung zurueck (auch fuer den Selbsttest). */
    public static String ausfuehren(ServerPlayer p, BoerseNetz.Aktion a) {
        String meldung;
        try {
            meldung = switch (a.art()) {
                case BoerseNetz.Aktion.ERSTELLEN -> erstellen(p, a);
                case BoerseNetz.Aktion.ANNEHMEN -> annehmen(p, a.id(), a.lose(), a.option());
                case BoerseNetz.Aktion.ZURUECKZIEHEN -> zurueckziehen(p, a.id());
                case BoerseNetz.Aktion.ABHOLEN_LAGER -> abholen(p, true);
                case BoerseNetz.Aktion.ABHOLEN_INVENTAR -> abholen(p, false);
                case BoerseNetz.Aktion.PREISE -> {
                    if (CcNetwork.present(p)) CcNetwork.send(p, preise(p.server));
                    yield "";
                }
                default -> "";
            };
        } catch (Exception e) {
            CrownsCore.LOGGER.error("Warenbörse: Fehler bei Aktion {} von {}", a.art(), p.getGameProfile().getName(), e);
            meldung = "§cInterner Fehler, nichts wurde gebucht.";
        }
        return meldung;
    }

    static String erstellen(ServerPlayer p, BoerseNetz.Aktion x) {
        BoerseData d = BoerseData.get(p.server);
        ItemStack ware = x.ware().copyWithCount(1);
        int menge = x.menge(), lose = x.lose();
        if (ware.isEmpty()) return "§cWähle eine Ware.";
        if (menge < 1 || menge > 100_000) return "§cMenge pro Los muss zwischen 1 und 100.000 liegen.";
        if (lose < 1 || lose > 1000) return "§cLose müssen zwischen 1 und 1.000 liegen.";
        List<BoerseNetz.Preis> preise = new ArrayList<>();
        for (BoerseNetz.Preis pr : x.preise()) {
            double g = Math.round(pr.geld() * 100) / 100.0;
            if (g < 0 || g > 1e9 || Double.isNaN(g)) return "§cUngültiger Preis.";
            boolean item = !pr.item().isEmpty();
            if (item && (pr.menge() < 1 || pr.menge() > 100_000)) return "§cDie Menge eines Gegenstands muss zwischen 1 und 100.000 liegen.";
            if (g <= 0 && !item) continue; // leere Zeile
            preise.add(new BoerseNetz.Preis(g, item ? pr.item().copyWithCount(1) : ItemStack.EMPTY, item ? pr.menge() : 0));
        }
        if (preise.isEmpty()) return "§cLege fest, was du dafür willst oder bietest (Geld und/oder ein Gegenstand).";
        if (x.fristStunden() < 0 || x.fristStunden() > 60 * 24) return "§cDie Frist darf höchstens 60 Tage sein.";
        if (preise.size() > 3) return "§cHöchstens drei Preise zur Wahl.";
        if (x.gesuch() && preise.size() > 1) return "§cBei einem Gesuch geht nur eine Gegenleistung (sie wird vorher hinterlegt).";
        long eigene = d.auftraege.values().stream().filter(a -> a.ersteller != null && a.ersteller.equals(p.getUUID())).count();
        if (eigene >= CrownsConfig.BOERSE_MAX_AUFTRAEGE.get() && !Perms.isAdmin(p)) {
            return "§cDu hast schon " + eigene + " offene Aufträge, mehr gehen nicht.";
        }
        AnschlussBlockEntity be = anschluss(p);
        Lager lager = be == null ? null : be.lager();
        String konto = be != null ? be.konto() : spielerKonto(p);
        boolean gesuch = x.gesuch();
        // Was der Ersteller gibt, kommt in Treuhand
        BoerseNetz.Preis bezahlt = preise.get(0);
        ItemStack gibItem = gesuch ? bezahlt.item() : ware;
        long gibAnzahl = (long) (gesuch ? bezahlt.menge() : menge) * lose;
        double gibGeld = gesuch ? bezahlt.geld() * lose : 0;
        if (!gibItem.isEmpty()) {
            if (lager == null || !lager.bereit()) return "§cDafür brauchst du einen Börsen-Anschluss mit Lager (Rechtsklick auf den Anschluss).";
            long da = lager.entnehmen(gibItem, gibAnzahl, true);
            if (da < gibAnzahl) return "§cIm Lager sind nur " + da + " " + name(gibItem) + ", du brauchst " + gibAnzahl + ".";
        }
        if (gibGeld > 0 && kontostand(p, konto) + 1e-9 < gibGeld) return "§cAuf dem Konto fehlen " + Msg.money(gibGeld - kontostand(p, konto)) + ".";
        if (gibGeld > 0 && !abbuchen(p, konto, gibGeld)) return "§cDas Geld konnte nicht abgebucht werden.";
        if (!gibItem.isEmpty()) {
            long raus = lager.entnehmen(gibItem, gibAnzahl, false);
            if (raus < gibAnzahl) {
                lager.einlagern(gibItem, raus, false);
                if (gibGeld > 0) zahlen(p.server, konto, gibGeld);
                return "§cDas Lager hat sich geändert, bitte noch einmal.";
            }
        }
        Auftrag a = new Auftrag();
        a.id = d.nextId++;
        a.typ = gesuch ? Auftrag.Typ.GESUCH : Auftrag.Typ.ANGEBOT;
        a.konto = konto;
        a.name = kontoName(p.server, konto);
        a.ersteller = p.getUUID();
        a.ware = ware;
        a.menge = menge;
        a.preise.addAll(preise);
        a.lose = a.loseGesamt = lose;
        a.erstellt = TimeUtil.now();
        a.anschluss = be == null ? "" : be.adresse();
        a.frist = x.fristStunden() > 0 ? a.erstellt + x.fristStunden() * 3_600_000L : 0;
        d.auftraege.put(a.id, a);
        d.setDirty();
        CrownsCore.LOGGER.info("Warenbörse: {} erstellt #{} {}", p.getGameProfile().getName(), a.id, beschreibung(a));
        bekanntgeben(p.server, a);
        return "§aAuftrag #" + a.id + " steht an der Börse.";
    }

    static String annehmen(ServerPlayer p, long id, int anzahl, int option) {
        BoerseData d = BoerseData.get(p.server);
        Auftrag a = d.auftraege.get(id);
        if (a == null) return "§cDiesen Auftrag gibt es nicht mehr.";
        AnschlussBlockEntity be = anschluss(p);
        Lager lager = be == null ? null : be.lager();
        String konto = be != null ? be.konto() : spielerKonto(p);
        if (konto.equals(a.konto)) return "§cDas ist dein eigener Auftrag.";
        int n = Math.max(1, Math.min(anzahl, a.lose));
        boolean angebot = a.typ == Auftrag.Typ.ANGEBOT;
        if (a.preise.isEmpty()) return "§cDieser Auftrag hat keinen Preis.";
        if (option < 0 || option >= a.preise.size()) option = 0;
        BoerseNetz.Preis pr = a.preise.get(angebot ? option : 0);
        // Was der Annehmende gibt: beim Angebot den gewaehlten Preis, beim Gesuch die Ware
        ItemStack gibItem = angebot ? pr.item() : a.ware;
        long gibAnzahl = (long) (angebot ? pr.menge() : a.menge) * n;
        double gibGeld = angebot ? pr.geld() * n : 0;
        if (!gibItem.isEmpty()) {
            if (lager == null || !lager.bereit()) return "§cDafür brauchst du einen Börsen-Anschluss mit Lager (Rechtsklick auf den Anschluss).";
            long da = verfuegbar(lager, gibItem);
            if (da < gibAnzahl) return "§cIm Lager sind nur " + da + " " + name(gibItem) + ", du brauchst " + gibAnzahl + ".";
        }
        if (gibGeld > 0 && kontostand(p, konto) + 1e-9 < gibGeld) return "§cAuf dem Konto fehlen " + Msg.money(gibGeld - kontostand(p, konto)) + ".";
        if (gibGeld > 0 && !abbuchen(p, konto, gibGeld)) return "§cDas Geld konnte nicht abgebucht werden.";
        // Die wirklich entnommenen Stuecke (passend, aber z.B. mit Reparaturkosten) gehen so an den Empfaenger
        List<BoerseData.Posten> genommen = List.of();
        if (!gibItem.isEmpty()) {
            genommen = entnehmenPassend(lager, gibItem, gibAnzahl);
            if (genommen == null) {
                if (gibGeld > 0) zahlen(p.server, konto, gibGeld);
                return "§cDas Lager hat sich geändert, bitte noch einmal.";
            }
        }
        String adresse = be == null ? "" : be.adresse();
        // Waren: Verkaeufer -> Kaeufer
        String kaeufer = angebot ? konto : a.konto, kaeuferAdresse = angebot ? adresse : a.anschluss;
        String verkaeufer = angebot ? a.konto : konto, verkaeuferAdresse = angebot ? a.anschluss : adresse;
        if (angebot) {
            liefern(p.server, kaeufer, kaeuferAdresse, a.ware, (long) a.menge * n);
            for (BoerseData.Posten x : genommen) liefern(p.server, verkaeufer, verkaeuferAdresse, x.proto, x.anzahl);
        } else {
            for (BoerseData.Posten x : genommen) liefern(p.server, kaeufer, kaeuferAdresse, x.proto, x.anzahl);
            if (pr.mitItem()) liefern(p.server, verkaeufer, verkaeuferAdresse, pr.item(), (long) pr.menge() * n);
        }
        double gebuehr = 0;
        if (pr.geld() > 0) {
            double summe = pr.geld() * n;
            String nation = nationVon(p.server, verkaeufer);
            if (nation != null) gebuehr = Math.round(summe * gebuehrSatz(p.server, nation)) / 100.0;
            zahlen(p.server, verkaeufer, summe - gebuehr);
            if (gebuehr > 0) TreasuryService.credit(CrownsData.get(p.server), nation, gebuehr);
        }
        if (pr.geld() > 0 && !pr.mitItem() && a.menge > 0) {
            d.handel(new BoerseData.Handel(a.ware, pr.geld() / a.menge, (long) a.menge * n, TimeUtil.now(), kontoName(p.server, kaeufer), kontoName(p.server, verkaeufer)));
        }
        a.lose -= n;
        if (a.lose <= 0) d.auftraege.remove(a.id);
        d.setDirty();
        String was = (long) a.menge * n + "x " + name(a.ware);
        CrownsCore.LOGGER.info("Warenbörse: {} nimmt {} Los(e) von #{} an ({})", p.getGameProfile().getName(), n, a.id, beschreibung(a));
        benachrichtigen(p.server, a, "§a" + kontoName(p.server, konto) + (angebot ? " hat bei dir gekauft: §f" : " hat dir geliefert: §f") + was
                + (a.lose > 0 ? "§a (noch " + a.lose + " Lose offen)" : "§a, Auftrag erledigt"));
        return "§a" + (angebot ? "Gekauft: " : "Geliefert: ") + was + (gebuehr > 0 && !angebot ? " §7(Gebühr " + Msg.money(gebuehr) + ")" : "");
    }

    static String zurueckziehen(ServerPlayer p, long id) {
        BoerseData d = BoerseData.get(p.server);
        Auftrag a = d.auftraege.get(id);
        if (a == null) return "§cDiesen Auftrag gibt es nicht mehr.";
        if (!eigen(p, a) && !Perms.isAdmin(p)) return "§cDas ist nicht dein Auftrag.";
        rueckgabe(p.server, a);
        d.auftraege.remove(a.id);
        d.setDirty();
        if (!eigen(p, a)) benachrichtigen(p.server, a, "§eDein Auftrag #" + a.id + " wurde von einem Admin zurückgezogen.");
        return "§aAuftrag #" + a.id + " zurückgezogen, die Treuhand geht zurück.";
    }

    /** Jede Minute: Auftraege mit abgelaufener Frist schliessen, die Treuhand geht zurueck. */
    public static void everyMinute(MinecraftServer server) {
        BoerseData d = BoerseData.get(server);
        long jetzt = TimeUtil.now();
        List<Auftrag> abgelaufen = new ArrayList<>();
        for (Auftrag a : d.auftraege.values()) if (a.frist > 0 && a.frist <= jetzt) abgelaufen.add(a);
        for (Auftrag a : abgelaufen) {
            rueckgabe(server, a);
            d.auftraege.remove(a.id);
            d.setDirty();
            boolean teil = a.lose < a.loseGesamt;
            benachrichtigen(server, a, "§eDie Frist deines Auftrags #" + a.id + " (" + a.menge + "x " + name(a.ware) + ") ist abgelaufen. "
                    + (teil ? (a.loseGesamt - a.lose) + " von " + a.loseGesamt + " Losen wurden erledigt, der Rest" : "Nichts wurde erledigt, alles")
                    + " geht zurück.");
        }
    }

    /** Preisverlauf aller Gegenstaende, die gegen Geld gehandelt wurden (meistgehandelte zuerst, hoechstens 300). */
    public static BoerseNetz.Preise preise(MinecraftServer server) {
        BoerseData d = BoerseData.get(server);
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        long heute = java.time.LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli();
        long tag = 24L * 3600 * 1000, jetzt = TimeUtil.now();
        Map<String, List<BoerseData.Handel>> gruppen = new java.util.LinkedHashMap<>();
        Map<String, ItemStack> proto = new HashMap<>();
        for (BoerseData.Handel h : d.handel) {
            String k = schluessel(h.proto);
            gruppen.computeIfAbsent(k, x -> new ArrayList<>()).add(h);
            proto.put(k, h.proto);
        }
        List<BoerseNetz.PreisInfo> out = new ArrayList<>();
        for (Map.Entry<String, List<BoerseData.Handel>> e : gruppen.entrySet()) {
            List<BoerseData.Handel> l = e.getValue();
            double[] summe = new double[30];
            long[] stueck = new long[30];
            long m7 = 0, m30 = 0;
            double geld7 = 0, min = Double.MAX_VALUE, max = 0;
            for (BoerseData.Handel h : l) {
                int idx = 29 - (int) Math.floorDiv(heute - h.zeit + tag - 1, tag);
                if (h.zeit >= heute) idx = 29;
                if (idx >= 0 && idx < 30) {
                    summe[idx] += h.stueckpreis * h.menge;
                    stueck[idx] += h.menge;
                    m30 += h.menge;
                    min = Math.min(min, h.stueckpreis);
                    max = Math.max(max, h.stueckpreis);
                }
                if (h.zeit >= jetzt - 7 * tag) {
                    m7 += h.menge;
                    geld7 += h.stueckpreis * h.menge;
                }
            }
            double[] tage = new double[30];
            for (int i = 0; i < 30; i++) tage[i] = stueck[i] > 0 ? summe[i] / stueck[i] : Double.NaN;
            BoerseData.Handel letzter = l.get(l.size() - 1);
            out.add(new BoerseNetz.PreisInfo(proto.get(e.getKey()), letzter.stueckpreis, m7 > 0 ? geld7 / m7 : Double.NaN, m7, m30, l.size(), tage,
                    min == Double.MAX_VALUE ? Double.NaN : min, m30 > 0 ? max : Double.NaN));
        }
        out.sort((x, y) -> Long.compare(y.menge30() * 1000L + y.abschluesse(), x.menge30() * 1000L + x.abschluesse()));
        return new BoerseNetz.Preise(out.size() > 300 ? out.subList(0, 300) : out);
    }

    /** Gleiche Gegenstaende zusammenfassen: Item und Daten ohne Reparaturkosten. */
    static String schluessel(ItemStack s) {
        ItemStack c = s.copyWithCount(1);
        if (c.getTag() != null) {
            c.getTag().remove("RepairCost");
            if (c.getTag().isEmpty()) c.setTag(null);
        }
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.getItem()) + (c.getTag() == null ? "" : c.getTag().toString());
    }

    /** Treuhand eines Auftrags an den Ersteller zurueck. */
    static void rueckgabe(MinecraftServer server, Auftrag a) {
        if (a.typ == Auftrag.Typ.ANGEBOT) {
            liefern(server, a.konto, a.anschluss, a.ware, (long) a.menge * a.lose);
        } else {
            BoerseNetz.Preis pr = a.preise.isEmpty() ? new BoerseNetz.Preis(0, ItemStack.EMPTY, 0) : a.preise.get(0);
            if (pr.geld() > 0) zahlen(server, a.konto, pr.geld() * a.lose);
            if (pr.mitItem()) liefern(server, a.konto, a.anschluss, pr.item(), (long) pr.menge() * a.lose);
        }
    }

    static String abholen(ServerPlayer p, boolean insLager) {
        BoerseData d = BoerseData.get(p.server);
        AnschlussBlockEntity be = anschluss(p);
        String konto = be != null ? be.konto() : spielerKonto(p);
        List<BoerseData.Posten> fach = d.abholfach.get(konto);
        if (fach == null || fach.isEmpty()) return "§7Das Abholfach ist leer.";
        Lager lager = insLager && be != null ? be.lager() : null;
        if (insLager && (lager == null || !lager.bereit())) return "§cKein Lager angeschlossen.";
        long bewegt = 0;
        for (var it = fach.iterator(); it.hasNext(); ) {
            BoerseData.Posten x = it.next();
            long vorher = x.anzahl;
            if (lager != null) {
                x.anzahl = lager.einlagern(x.proto, x.anzahl, false);
            } else {
                while (x.anzahl > 0) {
                    ItemStack s = x.proto.copyWithCount((int) Math.min(x.anzahl, x.proto.getMaxStackSize()));
                    int n = s.getCount();
                    if (!p.getInventory().add(s)) {
                        x.anzahl -= n - s.getCount();
                        break;
                    }
                    x.anzahl -= n - s.getCount();
                    if (!s.isEmpty()) break;
                }
            }
            bewegt += vorher - x.anzahl;
            if (x.anzahl <= 0) it.remove();
        }
        if (fach.isEmpty()) d.abholfach.remove(konto);
        d.setDirty();
        return bewegt == 0 ? "§cKein Platz." : "§a" + bewegt + " Gegenstände abgeholt" + (fach.isEmpty() ? "." : ", der Rest passt nicht mehr.");
    }

    // ---- Lieferung und Geld ------------------------------------------------

    /**
     * Ware an ein Konto: in das Lager an der Adresse, wenn es geladen ist und demselben Konto gehoert, der Rest ins
     * Abholfach. Hier kann spaeter eine echte Lieferung (z.B. per Zug) ansetzen.
     */
    static void liefern(MinecraftServer server, String konto, String adresse, ItemStack proto, long anzahl) {
        if (anzahl <= 0 || proto.isEmpty()) return;
        long rest = anzahl;
        AnschlussBlockEntity be = anschlussAn(server, adresse);
        if (be != null && be.konto().equals(konto)) {
            Lager l = be.lager();
            if (l != null && l.bereit()) rest = l.einlagern(proto, anzahl, false);
        }
        if (rest > 0) BoerseData.get(server).abholfach(konto, proto, rest);
    }

    static AnschlussBlockEntity anschlussAn(MinecraftServer server, String adresse) {
        if (adresse == null || adresse.isEmpty()) return null;
        String[] t = adresse.split("\\|");
        if (t.length != 4) return null;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(t[0]);
            ServerLevel lvl = rl == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
            BlockPos pos = new BlockPos(Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]));
            if (lvl == null || !lvl.isLoaded(pos)) return null;
            return lvl.getBlockEntity(pos) instanceof AnschlussBlockEntity be ? be : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static double kontostand(ServerPlayer p, String konto) {
        if (konto.startsWith("n:")) return TreasuryService.stand(CrownsData.get(p.server), konto.substring(2));
        return Economy.get().balance(p);
    }

    static boolean abbuchen(ServerPlayer p, String konto, double betrag) {
        if (konto.startsWith("n:")) return TreasuryService.charge(CrownsData.get(p.server), konto.substring(2), betrag);
        return konto.equals(spielerKonto(p)) && Economy.get().withdraw(p, betrag);
    }

    /** Gutschrift: Nation in die Staatskasse, Spieler sofort oder beim naechsten Login. */
    static void zahlen(MinecraftServer server, String konto, double betrag) {
        if (betrag <= 0) return;
        if (konto.startsWith("n:")) {
            TreasuryService.credit(CrownsData.get(server), konto.substring(2), betrag);
            return;
        }
        UUID id = uuid(konto);
        if (id == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null && Economy.get().deposit(p, betrag)) return;
        BoerseData d = BoerseData.get(server);
        d.guthaben.merge(id, betrag, Double::sum);
        d.setDirty();
    }

    static UUID uuid(String konto) {
        try {
            return konto.startsWith("p:") ? UUID.fromString(konto.substring(2)) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Gebuehr in Prozent fuer Verkaeufer der Nation: eigener Satz der Nation oder Server-Standard, hoechstens gebuehrMax. */
    public static double gebuehrSatz(MinecraftServer server, String nationKey) {
        if (nationKey == null) return 0;
        Nation n = CrownsData.get(server).nations.get(nationKey);
        double satz = n != null && n.boersenGebuehr >= 0 ? n.boersenGebuehr : CrownsConfig.BOERSE_GEBUEHR.get();
        return Math.min(satz, CrownsConfig.BOERSE_GEBUEHR_MAX.get());
    }

    /** Nation, an deren Staatskasse die Gebuehr eines Verkaeufers geht (null = keine). */
    static String nationVon(MinecraftServer server, String konto) {
        if (konto.startsWith("n:")) return konto.substring(2);
        UUID id = uuid(konto);
        return id == null ? null : CrownsData.get(server).nationKeyOf(id);
    }

    static String nationName(MinecraftServer server, String key) {
        Nation n = CrownsData.get(server).nations.get(key);
        return n == null ? key : n.name;
    }

    static String kontoName(MinecraftServer server, String konto) {
        if (konto.startsWith("n:")) return "Nation " + nationName(server, konto.substring(2));
        UUID id = uuid(konto);
        if (id == null) return "?";
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null) return p.getGameProfile().getName();
        var r = CrownsData.get(server).activity.get(id);
        return r != null && !r.name.isBlank() ? r.name : id.toString().substring(0, 8);
    }

    // ---- Meldungen -------------------------------------------------------------

    static String name(ItemStack s) {
        return BoerseNetz.anzeige(s).getString();
    }

    /** Wie viele zum gewuenschten Gegenstand passende Stuecke im Lager liegen (siehe BoerseNetz.passt). */
    static long verfuegbar(Lager lager, ItemStack gewollt) {
        long n = 0;
        for (BoerseData.Posten x : lager.bestand()) if (BoerseNetz.passt(gewollt, x.proto)) n += x.anzahl;
        return n;
    }

    /**
     * Entnimmt anzahl passende Stuecke, genau gleiche zuerst. Gibt die entnommenen Posten zurueck, oder null, wenn es
     * nicht reichte (dann ist alles zurueckgelegt).
     */
    static List<BoerseData.Posten> entnehmenPassend(Lager lager, ItemStack gewollt, long anzahl) {
        List<BoerseData.Posten> kandidaten = new ArrayList<>();
        for (BoerseData.Posten x : lager.bestand()) if (BoerseNetz.passt(gewollt, x.proto)) kandidaten.add(x);
        kandidaten.sort((x, y) -> Boolean.compare(!ItemStack.isSameItemSameTags(gewollt, x.proto), !ItemStack.isSameItemSameTags(gewollt, y.proto)));
        List<BoerseData.Posten> genommen = new ArrayList<>();
        long rest = anzahl;
        for (BoerseData.Posten x : kandidaten) {
            if (rest <= 0) break;
            long raus = lager.entnehmen(x.proto, Math.min(rest, x.anzahl), false);
            if (raus > 0) {
                BoerseData.Posten g = new BoerseData.Posten(x.proto.copyWithCount(1), raus);
                genommen.add(g);
                rest -= raus;
            }
        }
        if (rest > 0) {
            for (BoerseData.Posten g : genommen) lager.einlagern(g.proto, g.anzahl, false);
            return null;
        }
        return genommen;
    }

    static String beschreibung(Auftrag a) {
        List<String> opt = new ArrayList<>();
        for (BoerseNetz.Preis pr : a.preise) {
            opt.add((pr.geld() > 0 ? Msg.money(pr.geld()) + " Geld" : "") + (pr.geld() > 0 && pr.mitItem() ? " + " : "")
                    + (pr.mitItem() ? pr.menge() + "x " + name(pr.item()) : ""));
        }
        String gegen = String.join(" oder ", opt);
        return (a.typ == Auftrag.Typ.ANGEBOT ? "bietet " : "sucht ") + a.menge + "x " + name(a.ware)
                + (a.typ == Auftrag.Typ.ANGEBOT ? " für " : ", zahlt ") + gegen + (a.loseGesamt > 1 ? " (" + a.loseGesamt + " Lose)" : "")
                + (a.frist > 0 ? ", bis " + TimeUtil.fmt(a.frist) : "");
    }

    /** Wie {@link #beschreibung}, aber mit uebersetzbaren Gegenstandsnamen fuer den Chat. */
    static MutableComponent beschreibungText(Auftrag a) {
        MutableComponent c = Component.literal("§7" + (a.typ == Auftrag.Typ.ANGEBOT ? "bietet " : "sucht ") + a.menge + "× ");
        c.append(BoerseNetz.anzeige(a.ware).withStyle(net.minecraft.ChatFormatting.WHITE));
        c.append(Component.literal("§7" + (a.typ == Auftrag.Typ.ANGEBOT ? " für " : ", zahlt ")));
        for (int i = 0; i < a.preise.size(); i++) {
            BoerseNetz.Preis pr = a.preise.get(i);
            if (i > 0) c.append(Component.literal("§7 oder "));
            if (pr.geld() > 0) c.append(Component.literal("§f" + Msg.money(pr.geld()) + " Geld"));
            if (pr.geld() > 0 && pr.mitItem()) c.append(Component.literal("§7 + "));
            if (pr.mitItem()) {
                c.append(Component.literal("§f" + pr.menge() + "× "));
                c.append(BoerseNetz.anzeige(pr.item()).withStyle(net.minecraft.ChatFormatting.WHITE));
            }
        }
        if (a.loseGesamt > 1) c.append(Component.literal("§7 (" + a.loseGesamt + " Lose)"));
        if (a.frist > 0) c.append(Component.literal("§7, bis " + TimeUtil.fmt(a.frist)));
        return c;
    }

    static void bekanntgeben(MinecraftServer server, Auftrag a) {
        if (CrownsConfig.BOERSE_MELDUNG.get()) {
            // Gegenstandsnamen als Uebersetzungsschluessel, damit jeder Client sie in seiner Sprache zeigt
            MutableComponent c = Component.literal(Msg.PREFIX + "§6Börse: §f" + a.name + " ").append(beschreibungText(a)).append(" ");
            c.append(Component.literal("§e[Ansehen]").setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/boerse"))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Warenbörse öffnen (handeln geht am Anschluss)")))));
            server.getPlayerList().broadcastSystemMessage(c, false);
        }
        if (CrownsConfig.BOERSE_DISCORD.get()) {
            de.niklasmetzger.crownscore.discord.DiscordWebhook.news(":scales: **Warenbörse:** " + a.name + " " + beschreibung(a));
        }
    }

    /** Nachricht an den Ersteller: online im Chat, sonst ins Postfach. */
    static void benachrichtigen(MinecraftServer server, Auftrag a, String text) {
        if (a.ersteller == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(a.ersteller);
        if (p != null) Msg.player(p, text);
        else de.niklasmetzger.crownscore.handel.Postfach.an(server, a.ersteller, "Warenbörse", text.replaceAll("§.", ""), "/boerse");
    }

    public static final class BoerseEvents {
        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            BoerseData d = BoerseData.get(p.server);
            Double g = d.guthaben.remove(p.getUUID());
            if (g != null && g > 0) {
                if (Economy.get().deposit(p, g)) Msg.player(p, "§aErlöse von der Warenbörse: §f" + Msg.money(g));
                else d.guthaben.put(p.getUUID(), g);
                d.setDirty();
            }
            if (!d.abholfach.getOrDefault(spielerKonto(p), List.of()).isEmpty()) {
                Msg.player(p, "§eIn deinem Abholfach an der Warenbörse liegen Gegenstände (/börse).");
            }
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
            SITZUNGEN.remove(e.getEntity().getUUID());
        }
    }
}
