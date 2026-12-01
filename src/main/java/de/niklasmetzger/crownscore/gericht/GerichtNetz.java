package de.niklasmetzger.crownscore.gericht;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Nachrichten zwischen Richterpult-Oberflaeche und Server. */
public final class GerichtNetz {
    private GerichtNetz() {}

    /**
     * Ein Teilnehmer: schluessel "d:<Discord-ID>" (auf der Buehne) oder "p:<UUID>" (nur Wortmeldung im Spiel).
     * ign leer = nicht verknuepft, discord leer = nicht auf der Buehne.
     */
    public record Eintrag(String schluessel, String ign, String discord, boolean sprecher, boolean meldung) {
        void write(FriendlyByteBuf b) {
            b.writeUtf(schluessel, 64);
            b.writeUtf(ign, 64);
            b.writeUtf(discord, 64);
            b.writeBoolean(sprecher);
            b.writeBoolean(meldung);
        }

        static Eintrag read(FriendlyByteBuf b) {
            return new Eintrag(b.readUtf(64), b.readUtf(64), b.readUtf(64), b.readBoolean(), b.readBoolean());
        }
    }

    /** Ein Fall fuer den Reiter Faelle. status = OFFEN, VERHANDLUNG, ENTSCHIEDEN, ABGEWIESEN. */
    public record FallInfo(int id, String klaeger, String beklagter, String grund, String status, String urteil) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(id);
            b.writeUtf(klaeger, 64);
            b.writeUtf(beklagter, 64);
            b.writeUtf(grund, 300);
            b.writeUtf(status, 32);
            b.writeUtf(urteil, 600);
        }

        static FallInfo read(FriendlyByteBuf b) {
            return new FallInfo(b.readVarInt(), b.readUtf(64), b.readUtf(64), b.readUtf(300), b.readUtf(32), b.readUtf(600));
        }
    }

    /**
     * Stand fuer die Oberflaeche. oeffnen = Oberflaeche aufmachen, sonst nur aktualisieren, falls offen. fall = Fall
     * der laufenden Verhandlung (0 = keiner), dazu Geschworene, Pool-Groesse und Stand ihrer Abstimmung.
     */
    public record Stand(boolean oeffnen, boolean offen, String titel, String vorsitz, boolean richter, boolean discord,
                        List<Eintrag> eintraege, String meldung, List<FallInfo> faelle, int fall, String geschworene, int pool,
                        boolean abstimmung, String juryErgebnis, boolean gefaengnis) {
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(oeffnen);
            b.writeBoolean(offen);
            b.writeUtf(titel, 256);
            b.writeUtf(vorsitz, 64);
            b.writeBoolean(richter);
            b.writeBoolean(discord);
            b.writeVarInt(eintraege.size());
            for (Eintrag e : eintraege) e.write(b);
            b.writeUtf(meldung, 512);
            b.writeVarInt(faelle.size());
            for (FallInfo f : faelle) f.write(b);
            b.writeVarInt(fall);
            b.writeUtf(geschworene, 1000);
            b.writeVarInt(pool);
            b.writeBoolean(abstimmung);
            b.writeUtf(juryErgebnis, 300);
            b.writeBoolean(gefaengnis);
        }

        public static Stand read(FriendlyByteBuf b) {
            boolean oeffnen = b.readBoolean(), offen = b.readBoolean();
            String titel = b.readUtf(256), vorsitz = b.readUtf(64);
            boolean richter = b.readBoolean(), discord = b.readBoolean();
            int n = Math.min(b.readVarInt(), 500);
            List<Eintrag> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(Eintrag.read(b));
            String meldung = b.readUtf(512);
            int m = Math.min(b.readVarInt(), 200);
            List<FallInfo> f = new ArrayList<>();
            for (int i = 0; i < m; i++) f.add(FallInfo.read(b));
            return new Stand(oeffnen, offen, titel, vorsitz, richter, discord, l, meldung, f, b.readVarInt(), b.readUtf(1000), b.readVarInt(),
                    b.readBoolean(), b.readUtf(300), b.readBoolean());
        }
    }

    /**
     * Handlung am Richterpult. text = Titel (Eroeffnen), Schluessel des Teilnehmers (Wort/Entziehen), Fallnummer
     * (Verhandeln/Abweisen), Anzahl (Auslosen), Spielername (Ernennen/Entlassen), Minuten (Abstimmen) oder beim
     * Urteil "art|wert|klaeger(1/0)|begruendung".
     */
    public record Aktion(int art, String text) {
        public static final int AKTUALISIEREN = 0, EROEFFNEN = 1, SCHLIESSEN = 2, WORT = 3, ENTZIEHEN = 4, ALLE_ENTZIEHEN = 5, ABLEHNEN = 6,
                VERHANDELN = 7, ABWEISEN = 8, AUSLOSEN = 9, ERNENNEN = 10, ENTLASSEN = 11, ABSTIMMEN = 12, URTEIL = 13, AUSZAEHLEN = 14;

        public void write(FriendlyByteBuf b) {
            b.writeVarInt(art);
            b.writeUtf(text, 512);
        }

        public static Aktion read(FriendlyByteBuf b) {
            return new Aktion(b.readVarInt(), b.readUtf(512));
        }
    }
}
