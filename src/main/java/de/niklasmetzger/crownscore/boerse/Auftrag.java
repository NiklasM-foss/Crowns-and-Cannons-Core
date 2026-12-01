package de.niklasmetzger.crownscore.boerse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Ein Auftrag an der Warenboerse. ANGEBOT: der Ersteller gibt Ware und will eine der Gegenleistungen (bis zu drei
 * Preise zur Wahl, je Geld und/oder ein Gegenstand). GESUCH: der Ersteller will Ware und bietet genau eine
 * Gegenleistung. Gehandelt wird in Losen: ein Los ist menge x ware gegen einen Preis. Was der Ersteller gibt, liegt fuer alle offenen Lose in Treuhand (aus dem Lager bzw. Konto
 * genommen), damit beim Abschluss nichts fehlen kann.
 */
public class Auftrag {
    public enum Typ { ANGEBOT, GESUCH }

    public long id;
    public Typ typ = Typ.ANGEBOT;
    /** "p:<uuid>" fuer Spieler, "n:<nation>" fuer die Staatskasse einer Nation. */
    public String konto = "";
    /** Anzeigename (Spieler oder Nation). */
    public String name = "";
    public UUID ersteller;
    public ItemStack ware = ItemStack.EMPTY;
    public int menge = 1;
    /** Preise je Los; beim Angebot waehlt der Kaeufer einen, beim Gesuch gibt es genau einen. */
    public final List<BoerseNetz.Preis> preise = new ArrayList<>();
    public int lose = 1, loseGesamt = 1;
    public long erstellt;
    /** Lager des Erstellers fuer die Lieferung: "dim|x|y|z", leer = Abholfach. */
    public String anschluss = "";
    /** Ablauf (ms), 0 = ohne Frist. Danach geht die Treuhand zurueck (Lieferauftrag bis zu einem Tag). */
    public long frist;

    public boolean nation() {
        return konto.startsWith("n:");
    }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putLong("id", id);
        t.putString("typ", typ.name());
        t.putString("konto", konto);
        t.putString("name", name);
        if (ersteller != null) t.putUUID("ersteller", ersteller);
        t.put("ware", ware.save(new CompoundTag()));
        t.putInt("menge", menge);
        net.minecraft.nbt.ListTag pl = new net.minecraft.nbt.ListTag();
        for (BoerseNetz.Preis p : preise) {
            CompoundTag c = new CompoundTag();
            c.putDouble("geld", p.geld());
            c.put("item", p.item().save(new CompoundTag()));
            c.putInt("menge", p.menge());
            pl.add(c);
        }
        t.put("preise", pl);
        t.putInt("lose", lose);
        t.putInt("loseGesamt", loseGesamt);
        t.putLong("erstellt", erstellt);
        t.putString("anschluss", anschluss);
        t.putLong("frist", frist);
        return t;
    }

    public static Auftrag fromNbt(CompoundTag t) {
        Auftrag a = new Auftrag();
        a.id = t.getLong("id");
        try {
            a.typ = Typ.valueOf(t.getString("typ"));
        } catch (IllegalArgumentException e) {
            a.typ = Typ.ANGEBOT;
        }
        a.konto = t.getString("konto");
        a.name = t.getString("name");
        a.ersteller = t.hasUUID("ersteller") ? t.getUUID("ersteller") : null;
        a.ware = ItemStack.of(t.getCompound("ware"));
        a.menge = t.getInt("menge");
        for (net.minecraft.nbt.Tag x : t.getList("preise", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            a.preise.add(new BoerseNetz.Preis(c.getDouble("geld"), ItemStack.of(c.getCompound("item")), c.getInt("menge")));
        }
        a.lose = t.getInt("lose");
        a.loseGesamt = t.getInt("loseGesamt");
        a.erstellt = t.getLong("erstellt");
        a.anschluss = t.getString("anschluss");
        a.frist = t.getLong("frist");
        return a;
    }
}
