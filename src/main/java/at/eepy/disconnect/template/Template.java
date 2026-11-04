package at.eepy.disconnect.template;

import at.eepy.disconnect.model.Category;

import java.util.List;
import java.util.Set;

/**
 * A compiled screen: MiniMessage lines with placeholders already turned into
 * private tags.
 *
 * @param enabled {@code false} = the original message is kept for this case
 */
public record Template(Category category, boolean enabled, List<Line> lines) {

    /**
     * @param requires placeholders that must be known, otherwise the line is hidden
     */
    public record Line(Set<String> requires, String miniMessage) {
    }
}
