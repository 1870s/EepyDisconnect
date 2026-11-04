package at.eepy.disconnect.template;

import at.eepy.disconnect.EepyDisconnect;
import at.eepy.disconnect.config.DisconnectConfig;
import at.eepy.disconnect.config.Settings;
import at.eepy.disconnect.model.Category;
import at.eepy.disconnect.model.DisconnectInfo;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class TemplateTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern LEFTOVER = Pattern.compile("<[a-zA-Z_#/!][^<>]*>|\\{[a-z_]+}");
    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    private final List<String> warnings = new ArrayList<>();
    private final DisconnectConfig config = DisconnectConfig.parse(settings("config.yml"), settings("messages.yml"));
    private final TemplateCompiler compiler = new TemplateCompiler(config.components());
    private final TemplateRenderer renderer = new TemplateRenderer(config);

    private Settings settings(String name) {
        try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/" + name), name)) {
            return new Settings(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)), name, warnings);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Template template(Category category) {
        return compiler.compile(category, settings(EepyDisconnect.templateFile(category)));
    }

    private String render(Category category, DisconnectInfo info) {
        return PLAIN.serialize(renderer.render(template(category), info, NOW));
    }

    private static DisconnectInfo ban(String reason, String staff, Instant created, Instant expires) {
        return new DisconnectInfo("Steve", "203.0.113.7", reason == null ? null : Component.text(reason), staff,
                created, expires, null, 3, 100);
    }

    @Test
    void everyBundledTemplateLoadsAndRendersCleanly() {
        DisconnectInfo full = new DisconnectInfo("Steve", "203.0.113.7", Component.text("Griefing"), "Muezza",
                NOW.minus(Duration.ofDays(1)), NOW.plus(Duration.ofDays(2)), "42", 3, 100);
        for (Category category : Category.values()) {
            Template template = template(category);
            assertTrue(template.enabled(), category.id());
            String text = render(category, full);
            assertFalse(LEFTOVER.matcher(text).find(), category.id() + ":\n" + text);
            assertTrue(text.contains("✦   e e p y   ✦"), category.id());
            assertTrue(text.contains("dsc.gg/muezza") && text.contains("eepy.at"), category.id());
            System.out.println("── " + category.id() + " ──\n" + text);
        }
        assertEquals(List.of(), warnings);
    }

    @Test
    void permanentBanShowsOnlyRealData() {
        String text = render(Category.PERMANENT_BAN, ban("Cheating", "Muezza", NOW.minus(Duration.ofDays(3)), null));
        assertTrue(text.contains("PERMANENTLY BANNED"));
        assertTrue(text.contains("Reason  Cheating"));
        assertTrue(text.contains("Banned by  Muezza"));
        assertTrue(text.contains("Since  01.11.2026 13:00"), text); // Europe/Vienna
        assertFalse(text.contains("Ban ID"), "vanilla bans have no id, so the line is hidden");
    }

    @Test
    void consoleBansAndMissingValuesUseFallbacks() {
        String text = render(Category.PERMANENT_BAN, ban(null, "Server", null, null));
        assertTrue(text.contains("Reason  No reason given"));
        assertFalse(text.contains("Banned by"), "console is not shown as a moderator");
        assertFalse(text.contains("Since"));
    }

    @Test
    void temporaryBanCountsDownFromTheStoredExpiry() {
        Instant expires = NOW.plus(Duration.ofDays(2).plusHours(5).plusMinutes(30));
        String text = render(Category.TEMPORARY_BAN, ban("Griefing", "Muezza", NOW.minus(Duration.ofHours(1)), expires));
        assertTrue(text.contains("TEMPORARILY BANNED"));
        assertTrue(text.contains("Time left  2d 5h 30m"), text);
        assertTrue(text.contains("Ends  06.11.2026 18:30"), text);
    }

    @Test
    void playerInputCanNotInjectFormatting() {
        Component screen = renderer.render(template(Category.KICK),
                ban("<red><bold>{player} hacked</bold>", null, null, null), NOW);
        String text = PLAIN.serialize(screen);
        assertTrue(text.contains("<red><bold>{player} hacked</bold>"), "shown literally: " + text);
    }

    @Test
    void unknownPlaceholdersAndConditionsAreReported() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("lines", List.of("{oops} line", "[nope] hidden?", "[staff] by {staff}"));
        List<String> local = new ArrayList<>();
        Template template = compiler.compile(Category.KICK, new Settings(yaml, "templates/kick.yml", local));
        assertEquals(2, local.size(), local.toString());
        assertTrue(local.getFirst().contains("{oops}"));
        String text = PLAIN.serialize(renderer.render(template, ban("x", null, null, null), NOW));
        assertEquals("{oops} line\nhidden?", text, "unknown condition ignored, [staff] line hidden");
    }

    @Test
    void disabledOrEmptyTemplatesKeepTheOriginalMessage() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("enabled", false);
        yaml.set("lines", List.of("x"));
        assertFalse(compiler.compile(Category.KICK, new Settings(yaml, "t.yml", new ArrayList<>())).enabled());
        assertFalse(compiler.compile(Category.KICK, new Settings(new YamlConfiguration(), "t.yml", new ArrayList<>())).enabled());
    }

    @Test
    void durationsAreReadable() {
        assertEquals("2d 5h 30m", Durations.format(Duration.ofMinutes(2 * 1440 + 5 * 60 + 30)));
        assertEquals("3h", Durations.format(Duration.ofHours(3)));
        assertEquals("1d 15m", Durations.format(Duration.ofDays(1).plusMinutes(15)));
        assertEquals("less than a minute", Durations.format(Duration.ofSeconds(40)));
        assertEquals("less than a minute", Durations.format(Duration.ofSeconds(-5)), "never negative");
    }
}
