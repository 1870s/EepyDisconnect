package at.eepy.disconnect.template;

import at.eepy.disconnect.config.DisconnectConfig;
import at.eepy.disconnect.model.DisconnectInfo;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Renders a {@link Template} for one disconnect.
 * <p>
 * Stateless apart from the immutable config, so it is safe on the login
 * threads. Every value is inserted as plain text or as a finished component;
 * a player name or ban reason containing {@code <red>} stays literal text.
 */
public final class TemplateRenderer {

    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final DisconnectConfig config;
    private final TagResolver styleTags;

    public TemplateRenderer(DisconnectConfig config) {
        this.config = config;
        List<TagResolver> resolvers = new ArrayList<>();
        config.palette().forEach((name, color) -> resolvers.add(TagResolver.resolver(name, Tag.styling(color))));
        this.styleTags = TagResolver.resolver(resolvers);
    }

    public Component render(Template template, DisconnectInfo info, Instant now) {
        Map<String, Component> values = values(info, now);
        TagResolver tags = TagResolver.resolver(styleTags, TagResolver.resolver(values.entrySet().stream()
                .map(entry -> Placeholder.component(TemplateCompiler.TAG_PREFIX + entry.getKey(), entry.getValue()))
                .toList()));
        Set<String> known = known(info);
        List<Component> lines = new ArrayList<>();
        for (Template.Line line : template.lines()) {
            if (known.containsAll(line.requires())) {
                lines.add(parse(line.miniMessage(), tags));
            }
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    /** Parses a MiniMessage text with the palette, e.g. for command messages. */
    public Component parse(String text, TagResolver... extra) {
        try {
            return miniMessage.deserialize(text, TagResolver.resolver(styleTags, TagResolver.resolver(extra)));
        } catch (RuntimeException e) {
            return Component.text(miniMessage.stripTags(text));
        }
    }

    /** Which placeholders have real data (for {@code [name]} line conditions). */
    Set<String> known(DisconnectInfo info) {
        Set<String> known = new HashSet<>(Set.of("player", "server", "website", "discord", "date", "online", "max"));
        if (info.ip() != null) known.add("ip");
        if (info.reason() != null) known.add("reason");
        if (staffKnown(info.staff())) known.add("staff");
        if (info.created() != null) known.add("created");
        if (info.expires() != null) {
            known.add("expires");
            known.add("remaining");
            if (info.created() != null) known.add("duration");
        }
        if (info.banId() != null && !info.banId().isBlank()) known.add("ban_id");
        return known;
    }

    private boolean staffKnown(@Nullable String staff) {
        return staff != null && !staff.isBlank() && !config.hiddenStaff().contains(staff);
    }

    Map<String, Component> values(DisconnectInfo info, Instant now) {
        Map<String, Component> values = new HashMap<>();
        Map<String, String> branding = config.branding();
        values.put("player", text(info.player()));
        values.put("server", text(branding.get("server")));
        values.put("website", text(branding.get("website")));
        values.put("discord", text(branding.get("discord")));
        values.put("ip", text(info.ip() != null ? info.ip() : ""));
        values.put("date", text(format(now)));
        values.put("reason", info.reason() != null ? info.reason() : text(config.defaultReason()));
        values.put("staff", text(staffKnown(info.staff()) ? info.staff() : config.defaultStaff()));
        values.put("created", text(info.created() != null ? format(info.created()) : ""));
        values.put("expires", text(info.expires() != null ? format(info.expires()) : ""));
        values.put("duration", text(info.expires() != null && info.created() != null
                ? Durations.format(Duration.between(info.created(), info.expires())) : ""));
        values.put("remaining", text(info.expires() != null ? Durations.format(Duration.between(now, info.expires())) : ""));
        values.put("ban_id", text(info.banId() != null ? info.banId() : ""));
        values.put("online", text(Integer.toString(info.online())));
        values.put("max", text(Integer.toString(info.max())));
        return values;
    }

    private String format(Instant instant) {
        return config.dateFormat().format(instant.atZone(config.zone()));
    }

    private static Component text(@Nullable String value) {
        return Component.text(value == null ? "" : value);
    }
}
