package at.eepy.disconnect.config;

import at.eepy.disconnect.model.Category;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Validated snapshot of config.yml and messages.yml. Immutable, so the login
 * thread and the main thread can share it safely; reloads replace it as a whole.
 */
public record DisconnectConfig(
        Map<String, String> branding,
        Map<String, TextColor> palette,
        Map<String, String> components,
        ZoneId zone,
        DateTimeFormatter dateFormat,
        String defaultReason,
        String defaultStaff,
        Set<String> hiddenStaff,
        Category whitelistTemplate,
        boolean restyleTechnical,
        boolean restylePluginKicks,
        boolean restyleConfirmedBans,
        Map<String, String> messages) {

    private static final Pattern TAG_NAME = Pattern.compile("[a-z0-9_-]+");

    public static DisconnectConfig parse(Settings config, Settings messages) {
        Settings branding = config.section("branding");
        Map<String, String> brand = Map.of(
                "server", branding.string("server-name", "eepy"),
                "ip", branding.string("ip", "mc.eepy.at"),
                "website", branding.string("website", "eepy.at"),
                "discord", branding.string("discord", "dsc.gg/muezza"));

        Map<String, TextColor> palette = new LinkedHashMap<>();
        Settings paletteSection = config.section("palette");
        for (String key : paletteSection.keys()) {
            String name = key.toLowerCase(Locale.ROOT);
            if (!TAG_NAME.matcher(name).matches() || StandardTags.defaults().has(name)) {
                paletteSection.warn(key, "can not be used as a colour name");
                continue;
            }
            TextColor color = paletteSection.color(key, null);
            if (color != null) {
                palette.put(name, color);
            }
        }

        Settings componentSection = config.section("components");
        Map<String, String> components = new LinkedHashMap<>();
        for (String name : List.of("header", "separator", "footer", "appeal")) {
            components.put(name, componentSection.string(name, ""));
        }

        Settings placeholders = config.section("placeholders");
        String zoneId = placeholders.string("timezone", "Europe/Vienna");
        ZoneId zone;
        try {
            zone = ZoneId.of(zoneId);
        } catch (DateTimeException e) {
            placeholders.warn("timezone", "'" + zoneId + "' is not a time zone, using the server's");
            zone = ZoneId.systemDefault();
        }
        String pattern = placeholders.string("date-format", "dd.MM.yyyy HH:mm");
        DateTimeFormatter dateFormat;
        try {
            dateFormat = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH);
        } catch (IllegalArgumentException e) {
            placeholders.warn("date-format", "'" + pattern + "' is not a valid date pattern, using dd.MM.yyyy HH:mm");
            dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.ENGLISH);
        }
        Settings defaults = placeholders.section("defaults");

        Settings behaviour = config.section("behaviour");
        String whitelist = behaviour.string("whitelist-template", "whitelist");
        Category whitelistTemplate = switch (whitelist.toLowerCase(Locale.ROOT)) {
            case "whitelist" -> Category.WHITELIST;
            case "maintenance" -> Category.MAINTENANCE;
            default -> {
                behaviour.warn("whitelist-template", "must be \"whitelist\" or \"maintenance\", using whitelist");
                yield Category.WHITELIST;
            }
        };

        Map<String, String> messageMap = new HashMap<>();
        for (String key : messages.keys()) {
            messageMap.put(key, messages.string(key, ""));
        }

        return new DisconnectConfig(brand, Map.copyOf(palette), Map.copyOf(components), zone, dateFormat,
                defaults.string("reason", "No reason given"),
                defaults.string("staff", "Staff"),
                Set.copyOf(placeholders.stringList("hidden-staff-names")),
                whitelistTemplate,
                behaviour.bool("restyle-technical", true),
                behaviour.bool("restyle-plugin-kicks", false),
                behaviour.bool("restyle-confirmed-bans", true),
                Map.copyOf(messageMap));
    }

    public String message(String key) {
        return messages.getOrDefault(key, "");
    }
}
