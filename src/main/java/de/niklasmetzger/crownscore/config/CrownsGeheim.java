package de.niklasmetzger.crownscore.config;

import de.niklasmetzger.crownscore.CrownsCore;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/**
 * Zugangsdaten (Bot-Token, Webhooks, Antragsschluessel) in config/crownscore-geheim.toml. Das ist eine COMMON-Config:
 * Forge schickt sie im Gegensatz zur Server-Config (serverconfig/crownscore-server.toml) nicht beim Einloggen an die
 * Spieler. Werte, die noch in der alten Server-Config stehen, werden beim Start hierher verschoben und dort geleert.
 */
public final class CrownsGeheim {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.ConfigValue<String> WEBHOOK_KRIEGSNEWS;
    public static final ForgeConfigSpec.ConfigValue<String> WEBHOOK_GERICHT;
    public static final ForgeConfigSpec.ConfigValue<String> WEBHOOK_AKTIVITAET;
    public static final ForgeConfigSpec.ConfigValue<String> WEBHOOK_NEWS;
    public static final ForgeConfigSpec.ConfigValue<String> WEBHOOK_ANTRAEGE;
    public static final ForgeConfigSpec.ConfigValue<String> BOT_TOKEN;
    public static final ForgeConfigSpec.ConfigValue<String> ANTRAG_SCHLUESSEL;
    public static final ForgeConfigSpec.ConfigValue<String> TABELLE_URL;
    public static final ForgeConfigSpec.ConfigValue<String> TABELLE_SCHLUESSEL;
    public static final ForgeConfigSpec.ConfigValue<String> NIM_SCHLUESSEL;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Zugangsdaten von Crowns Core. Diese Datei bleibt auf dem Server, nie in Chats oder Repos teilen.").push("geheim");
        BOT_TOKEN = b.comment("Bot-Token aus dem Discord Developer Portal (Einstellungen des Bots: [discordbot] in der Server-Config)")
                .define("botToken", "");
        WEBHOOK_KRIEGSNEWS = b.comment("Webhook: Kriegserklaerungen, Friedensschluesse, Blitzkrieg-Ablauf").define("webhookKriegsnews", "");
        WEBHOOK_GERICHT = b.comment("Webhook: Export von Akten und Vertraegen").define("webhookGericht", "");
        WEBHOOK_AKTIVITAET = b.comment("Webhook: Woechentlicher Aktivitaetsbericht").define("webhookAktivitaet", "");
        WEBHOOK_NEWS = b.comment("Webhook: Allgemeine Meldungen (Wahlen, Kolonien, Darlehen). Leer = Kriegsnews-Webhook").define("webhookNews", "");
        WEBHOOK_ANTRAEGE = b.comment("Webhook: Antraege an die Admins (Stadtgruendungen). Leer = News-Webhook").define("webhookAntraege", "");
        ANTRAG_SCHLUESSEL = b.comment("Gemeinsamer Schluessel mit dem Antrags-Dienst (ANTRAEGE_SCHLUESSEL in editor/.env). Leer = nur im Spiel entscheiden")
                .define("antragSchluessel", "");
        TABELLE_URL = b.comment("Google-Tabelle: Adresse der Web-App des Apps Scripts (endet auf /exec)").define("tabelleUrl", "");
        TABELLE_SCHLUESSEL = b.comment("Google-Tabelle: derselbe Wert wie SCHLUESSEL im Apps Script").define("tabelleSchluessel", "");
        NIM_SCHLUESSEL = b.comment("Zeitung: API-Schluessel von NVIDIA NIM (build.nvidia.com, beginnt mit nvapi-). Leer = Zeitung ohne Sprachmodell")
                .define("nimSchluessel", "");
        b.pop();
        SPEC = b.build();
    }

    private CrownsGeheim() {}

    private record Paar(String name, ForgeConfigSpec.ConfigValue<String> alt, ForgeConfigSpec.ConfigValue<String> neu) {}

    /**
     * Schiebt Zugangsdaten aus der Server-Config hierher und leert sie dort, damit sie nicht mehr an Spieler gehen.
     * Steht hier schon ein Wert, gewinnt er, der alte wird trotzdem geleert. Aufruf, sobald die Server-Config geladen ist.
     */
    public static void uebernehmen() {
        if (!SPEC.isLoaded() || !CrownsConfig.SPEC.isLoaded()) return;
        List<Paar> paare = List.of(
                new Paar("botToken", CrownsConfig.ALT_BOT_TOKEN, BOT_TOKEN),
                new Paar("webhookKriegsnews", CrownsConfig.ALT_WEBHOOK_KRIEGSNEWS, WEBHOOK_KRIEGSNEWS),
                new Paar("webhookGericht", CrownsConfig.ALT_WEBHOOK_GERICHT, WEBHOOK_GERICHT),
                new Paar("webhookAktivitaet", CrownsConfig.ALT_WEBHOOK_AKTIVITAET, WEBHOOK_AKTIVITAET),
                new Paar("webhookNews", CrownsConfig.ALT_WEBHOOK_NEWS, WEBHOOK_NEWS),
                new Paar("webhookAntraege", CrownsConfig.ALT_WEBHOOK_ANTRAEGE, WEBHOOK_ANTRAEGE),
                new Paar("antragSchluessel", CrownsConfig.ALT_ANTRAG_SCHLUESSEL, ANTRAG_SCHLUESSEL));
        boolean geaendert = false;
        for (Paar p : paare) {
            String alt = p.alt().get();
            if (alt == null || alt.isBlank()) continue;
            if (p.neu().get().isBlank()) {
                p.neu().set(alt.trim());
                CrownsCore.LOGGER.info("Config: {} nach config/crownscore-geheim.toml verschoben", p.name());
            } else {
                CrownsCore.LOGGER.info("Config: {} stand doppelt, der Wert aus crownscore-geheim.toml gilt", p.name());
            }
            p.alt().set("");
            geaendert = true;
        }
        if (geaendert) {
            SPEC.save();
            CrownsConfig.SPEC.save();
        }
    }
}
