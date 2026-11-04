package at.eepy.disconnect.model;

import net.kyori.adventure.text.Component;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * Everything known about one disconnect. Values that the server does not
 * provide stay {@code null}; templates then show a default or hide the line,
 * so nothing is ever made up.
 *
 * @param reason  ban reason or the original kick message
 * @param staff   who banned (vanilla stores this as the ban "source")
 * @param created when the ban was created
 * @param expires when a temporary ban ends; {@code null} = permanent
 * @param banId   only provided by ban plugins that have ids; vanilla has none
 */
public record DisconnectInfo(String player, @Nullable String ip, @Nullable Component reason, @Nullable String staff,
                             @Nullable Instant created, @Nullable Instant expires, @Nullable String banId,
                             int online, int max) {

    public static DisconnectInfo of(String player, @Nullable String ip, int online, int max) {
        return new DisconnectInfo(player, ip, null, null, null, null, null, online, max);
    }

    public DisconnectInfo withReason(@Nullable Component newReason) {
        return new DisconnectInfo(player, ip, newReason, staff, created, expires, banId, online, max);
    }
}
