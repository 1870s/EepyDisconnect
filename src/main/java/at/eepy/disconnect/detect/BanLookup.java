package at.eepy.disconnect.detect;

import at.eepy.disconnect.model.DisconnectInfo;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.ban.BanListType;
import net.kyori.adventure.text.Component;
import org.bukkit.BanEntry;
import org.bukkit.Server;
import org.jspecify.annotations.Nullable;

import java.net.InetAddress;
import java.time.Instant;
import java.util.Date;

/**
 * Reads ban details from Minecraft's own ban lists (banned-players.json and
 * banned-ips.json, which EssentialsX also uses). Read only: nothing is ever
 * added, changed or removed. The lists are held in memory by the server, so
 * a lookup does no file I/O.
 */
public final class BanLookup {

    private final Server server;

    public BanLookup(Server server) {
        this.server = server;
    }

    /** Active ban of a player profile, or {@code null}. */
    public @Nullable BanEntry<?> profileBan(PlayerProfile profile) {
        BanEntry<?> entry = server.getBanList(BanListType.PROFILE).getBanEntry(profile);
        return active(entry) ? entry : null;
    }

    /** Active ban of an address, or {@code null}. */
    public @Nullable BanEntry<?> ipBan(@Nullable InetAddress address) {
        if (address == null) {
            return null;
        }
        BanEntry<?> entry = server.getBanList(BanListType.IP).getBanEntry(address);
        return active(entry) ? entry : null;
    }

    private static boolean active(@Nullable BanEntry<?> entry) {
        return entry != null && (entry.getExpiration() == null || entry.getExpiration().toInstant().isAfter(Instant.now()));
    }

    /** Copies what the ban entry really contains; missing values stay {@code null}. */
    public static DisconnectInfo withBan(DisconnectInfo info, BanEntry<?> entry) {
        String reason = entry.getReason();
        return new DisconnectInfo(info.player(), info.ip(),
                reason == null || reason.isBlank() ? null : Component.text(reason),
                entry.getSource(), instant(entry.getCreated()), instant(entry.getExpiration()), null,
                info.online(), info.max());
    }

    private static @Nullable Instant instant(@Nullable Date date) {
        return date == null ? null : date.toInstant();
    }
}
