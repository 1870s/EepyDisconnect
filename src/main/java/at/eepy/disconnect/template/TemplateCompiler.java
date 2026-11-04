package at.eepy.disconnect.template;

import at.eepy.disconnect.config.Settings;
import at.eepy.disconnect.model.Category;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a template file into a {@link Template} once per (re)load:
 * <ol>
 *   <li>{@code [staff,ban_id]} at the start of a line becomes a visibility condition,</li>
 *   <li>{@code {header}}, {@code {separator}}, {@code {footer}} and {@code {appeal}} are replaced
 *       with the building blocks from config.yml,</li>
 *   <li>{@code {reason}} style placeholders become private {@code <dc_reason>} tags whose values are
 *       inserted as text later, so names and reasons can never inject formatting.</li>
 * </ol>
 */
public final class TemplateCompiler {

    public static final Set<String> PLACEHOLDERS = Set.of(
            "player", "server", "website", "discord", "ip", "date", "reason", "staff", "created", "expires",
            "duration", "remaining", "ban_id", "online", "max");
    public static final String TAG_PREFIX = "dc_";

    private static final Pattern CONDITION = Pattern.compile("^\\[([a-z_,\\s]+)]\\s*");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z_]+)}");

    private final Map<String, String> components;

    public TemplateCompiler(Map<String, String> components) {
        this.components = components;
    }

    public Template compile(Category category, Settings file) {
        List<Template.Line> lines = new ArrayList<>();
        List<String> raw = file.stringList("lines");
        if (raw.isEmpty()) {
            file.warn("lines", "is empty, the original message is kept");
        }
        for (int i = 0; i < raw.size(); i++) {
            lines.add(compileLine(raw.get(i), file, "lines[" + (i + 1) + "]"));
        }
        return new Template(category, file.bool("enabled", true) && !lines.isEmpty(), List.copyOf(lines));
    }

    Template.Line compileLine(String raw, Settings file, String path) {
        String text = raw;
        Set<String> requires = new HashSet<>();
        Matcher condition = CONDITION.matcher(text);
        if (condition.find()) {
            for (String name : condition.group(1).split(",")) {
                String trimmed = name.trim();
                if (PLACEHOLDERS.contains(trimmed)) {
                    requires.add(trimmed);
                } else if (!trimmed.isEmpty()) {
                    file.warn(path, "[" + trimmed + "] is not a placeholder, condition ignored");
                }
            }
            text = text.substring(condition.end());
        }
        for (Map.Entry<String, String> component : components.entrySet()) {
            text = text.replace("{" + component.getKey() + "}", component.getValue());
        }
        Matcher placeholder = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder(text.length() + 16);
        while (placeholder.find()) {
            String name = placeholder.group(1).toLowerCase(Locale.ROOT);
            if (PLACEHOLDERS.contains(name)) {
                placeholder.appendReplacement(out, "<" + TAG_PREFIX + name + ">");
            } else {
                file.warn(path, "{" + placeholder.group(1) + "} is not a placeholder and is shown as text");
                placeholder.appendReplacement(out, Matcher.quoteReplacement(placeholder.group()));
            }
        }
        placeholder.appendTail(out);
        return new Template.Line(Set.copyOf(requires), out.toString());
    }
}
