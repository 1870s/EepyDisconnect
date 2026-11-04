package at.eepy.disconnect.detect;

import at.eepy.disconnect.model.Category;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.player.PlayerKickEvent.Cause;
import org.jspecify.annotations.Nullable;


import java.util.Set;

/**
 * Decides which situation a disconnect is, using only facts the server gives:
 * the translation key or exact server text of a login refusal, or the cause of a kick.
 * Anything not recognised returns {@code null} and keeps its original message.
 */
public final class Classifier {

    /** What a vanilla login refusal is about. */
    public enum LoginReason { PROFILE_BAN, IP_BAN, WHITELIST, SERVER_FULL }

    /**
     * Disconnects caused by the connection or the client, never by staff. Kick causes are
     * compared by name, because Paper renames constants between versions (26.1 {@code KICK_COMMAND}
     * is {@code KICKED} from 26.2 on) and a name list keeps one jar working on all of them.
     */
    static final Set<String> TECHNICAL = Set.of(
            "TIMEOUT", "FLYING_PLAYER", "FLYING_VEHICLE", "INVALID_VEHICLE_MOVEMENT", "INVALID_PLAYER_MOVEMENT",
            "INVALID_ENTITY_ATTACKED", "INVALID_PAYLOAD", "INVALID_COOKIE", "SPAM", "ILLEGAL_ACTION",
            "ILLEGAL_CHARACTERS", "OUT_OF_ORDER_CHAT", "UNSIGNED_CHAT", "CHAT_VALIDATION_FAILED",
            "EXPIRED_PROFILE_PUBLIC_KEY", "INVALID_PUBLIC_KEY_SIGNATURE", "TOO_MANY_PENDING_CHATS", "SELF_INTERACTION",
            "DUPLICATE_LOGIN", "RESOURCE_PACK_REJECTION");

    private Classifier() {
    }

    /** Plain text of a spigot.yml message, which may contain {@code &} or {@code §} colour codes. */
    public static String plain(@Nullable String legacy) {
        if (legacy == null) {
            return "";
        }
        return PlainTextComponentSerializer.plainText()
                .serialize(LegacyComponentSerializer.legacyAmpersand().deserialize(legacy.replace('§', '&'))).strip();
    }

    /**
     * Paper sends some refusals as plain text from spigot.yml ({@code messages.whitelist},
     * {@code messages.server-full}) instead of a translation. These are recognised by an
     * exact match with the configured text.
     */
    public record ServerTexts(String whitelist, String serverFull) {
        public static final ServerTexts NONE = new ServerTexts("", "");
    }

    /** Recognises Minecraft's own login refusals by translation key or by the exact server text. */
    public static @Nullable LoginReason login(@Nullable Component message, ServerTexts texts) {
        if (message == null) {
            return null;
        }
        if (!(message instanceof TranslatableComponent translatable)) {
            String plain = PlainTextComponentSerializer.plainText().serialize(message).strip();
            if (!plain.isEmpty() && plain.equals(texts.whitelist())) {
                return LoginReason.WHITELIST;
            }
            if (!plain.isEmpty() && plain.equals(texts.serverFull())) {
                return LoginReason.SERVER_FULL;
            }
            return null;
        }
        return switch (translatable.key()) {
            case "multiplayer.disconnect.banned", "multiplayer.disconnect.banned.reason",
                 "multiplayer.disconnect.banned.expiration" -> LoginReason.PROFILE_BAN;
            case "multiplayer.disconnect.banned_ip.reason", "multiplayer.disconnect.banned_ip.expiration" ->
                    LoginReason.IP_BAN;
            case "multiplayer.disconnect.not_whitelisted" -> LoginReason.WHITELIST;
            case "multiplayer.disconnect.server_full" -> LoginReason.SERVER_FULL;
            default -> null;
        };
    }

    /**
     * Category for a kick. Bans are returned as {@link Category#PERMANENT_BAN}; the
     * caller switches to the temporary template when the ban entry has an expiry.
     *
     * @param stopping the server is shutting down
     * @return {@code null} = keep the original message
     */
    public static @Nullable Category kick(Cause cause, boolean stopping, Category whitelistTemplate,
                                          boolean restyleTechnical, boolean restylePluginKicks) {
        String name = cause.name();
        if (name.equals("RESTART_COMMAND")) {
            return Category.RESTART;
        }
        if (stopping) {
            return Category.SHUTDOWN;
        }
        return switch (name) {
            case "KICK_COMMAND", "KICKED" -> Category.KICK;
            case "BANNED" -> Category.PERMANENT_BAN;
            case "IP_BANNED" -> Category.IP_BAN;
            case "WHITELIST" -> whitelistTemplate;
            case "IDLING" -> Category.AFK;
            case "PLUGIN", "UNKNOWN" -> restylePluginKicks ? Category.KICK : null;
            default -> TECHNICAL.contains(name) && restyleTechnical ? Category.GENERIC : null;
        };
    }
}
