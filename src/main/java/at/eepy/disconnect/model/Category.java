package at.eepy.disconnect.model;

import org.jspecify.annotations.Nullable;

/**
 * The situations EepyDisconnect can recognise reliably. Each one has a template
 * file of the same name in {@code templates/}.
 */
public enum Category {
    PERMANENT_BAN("permanent-ban"),
    TEMPORARY_BAN("temporary-ban"),
    IP_BAN("ip-ban"),
    KICK("kick"),
    AFK("afk"),
    WHITELIST("whitelist"),
    MAINTENANCE("maintenance"),
    SERVER_FULL("server-full"),
    RESTART("restart"),
    SHUTDOWN("shutdown"),
    GENERIC("generic");

    private final String id;

    Category(String id) {
        this.id = id;
    }

    /** Template name, e.g. {@code temporary-ban}. */
    public String id() {
        return id;
    }

    public static @Nullable Category byId(String id) {
        for (Category category : values()) {
            if (category.id.equalsIgnoreCase(id)) {
                return category;
            }
        }
        return null;
    }
}
