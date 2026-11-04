package at.eepy.disconnect.detect;

import at.eepy.disconnect.config.DisconnectConfig;
import at.eepy.disconnect.model.Category;
import at.eepy.disconnect.model.DisconnectInfo;
import at.eepy.disconnect.template.Template;
import at.eepy.disconnect.template.TemplateRenderer;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.connection.PlayerConnection;
import io.papermc.paper.connection.PlayerLoginConnection;
import io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.BanEntry;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerKickEvent;
import org.jspecify.annotations.Nullable;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Replaces the TEXT of login refusals and kicks with the matching template.
 * <p>
 * It never changes a decision: a refused login stays refused (only
 * {@link PlayerConnectionValidateLoginEvent#kickMessage} is set, never
 * {@code allow()}), a kick stays a kick. Messages of other plugins are left
 * alone unless the vanilla ban list confirms a ban. If anything goes wrong,
 * the original message is kept.
 */
public final class DisconnectService implements Listener {

    /** Everything built from one configuration, swapped as a whole on reload. */
    public record Runtime(DisconnectConfig config, Map<Category, Template> templates, TemplateRenderer renderer,
                          Classifier.ServerTexts serverTexts, List<String> warnings) {
    }

    private final Server server;
    private final Logger logger;
    private final BanLookup bans;
    private final Set<UUID> testing = ConcurrentHashMap.newKeySet();
    private final AtomicLong restyled = new AtomicLong();
    private final AtomicLong untouched = new AtomicLong();
    private volatile Runtime runtime;
    private volatile String last = "nothing yet";
    private volatile long lastErrorLog;

    public DisconnectService(Server server, Logger logger, Runtime runtime) {
        this.server = server;
        this.logger = logger;
        this.bans = new BanLookup(server);
        this.runtime = runtime;
    }

    public void apply(Runtime newRuntime) {
        this.runtime = newRuntime;
    }

    public Runtime runtime() {
        return runtime;
    }

    // ── login refusals (login thread) ─────────────────────────────────────

    // HIGHEST: other plugins have made their decision; MONITOR would be read-only.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLogin(PlayerConnectionValidateLoginEvent event) {
        if (event.isAllowed()) {
            return;
        }
        try {
            Runtime current = runtime;
            PlayerProfile profile = profile(event.getConnection());
            InetAddress address = address(event.getConnection());
            DisconnectInfo info = DisconnectInfo.of(profile != null && profile.getName() != null ? profile.getName() : "",
                    address == null ? null : address.getHostAddress(), server.getOnlinePlayers().size(), server.getMaxPlayers());

            Classifier.LoginReason reason = Classifier.login(event.getKickMessage(), current.serverTexts());
            if (reason == null && current.config().restyleConfirmedBans()) {
                // Another plugin refused the login. Only restyle it if Minecraft's ban list confirms a ban.
                if (profile != null && bans.profileBan(profile) != null) {
                    reason = Classifier.LoginReason.PROFILE_BAN;
                } else if (bans.ipBan(address) != null) {
                    reason = Classifier.LoginReason.IP_BAN;
                }
            }
            if (reason == null) {
                untouched.incrementAndGet();
                return;
            }
            Category category;
            switch (reason) {
                case PROFILE_BAN -> {
                    BanEntry<?> entry = profile == null ? null : bans.profileBan(profile);
                    if (entry == null) {
                        untouched.incrementAndGet();
                        return; // no ban data: keep the original instead of guessing
                    }
                    info = BanLookup.withBan(info, entry);
                    category = info.expires() == null ? Category.PERMANENT_BAN : Category.TEMPORARY_BAN;
                }
                case IP_BAN -> {
                    BanEntry<?> entry = bans.ipBan(address);
                    if (entry == null) {
                        untouched.incrementAndGet();
                        return;
                    }
                    info = BanLookup.withBan(info, entry);
                    category = Category.IP_BAN;
                }
                case WHITELIST -> category = current.config().whitelistTemplate();
                case SERVER_FULL -> category = Category.SERVER_FULL;
                default -> throw new IllegalStateException("unhandled " + reason);
            }
            Component screen = render(current, category, info);
            if (screen != null) {
                event.kickMessage(screen); // the login stays refused
                record("login " + info.player() + " → " + category.id());
            }
        } catch (RuntimeException e) {
            error(e);
        }
    }

    // ── kicks (main thread) ───────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        Player player = event.getPlayer();
        if (testing.remove(player.getUniqueId())) {
            return; // /eepydisconnect test already built the screen
        }
        try {
            Runtime current = runtime;
            DisconnectConfig config = current.config();
            Category category = Classifier.kick(event.getCause(), server.isStopping(), config.whitelistTemplate(),
                    config.restyleTechnical(), config.restylePluginKicks());
            if (category == null) {
                untouched.incrementAndGet();
                return;
            }
            InetSocketAddress socket = player.getAddress();
            DisconnectInfo info = DisconnectInfo.of(player.getName(),
                    socket == null ? null : socket.getAddress().getHostAddress(),
                    server.getOnlinePlayers().size(), server.getMaxPlayers()).withReason(event.reason());
            if (category == Category.PERMANENT_BAN) {
                BanEntry<?> entry = bans.profileBan(player.getPlayerProfile());
                if (entry == null) {
                    untouched.incrementAndGet();
                    return;
                }
                info = BanLookup.withBan(info, entry);
                category = info.expires() == null ? Category.PERMANENT_BAN : Category.TEMPORARY_BAN;
            } else if (category == Category.IP_BAN) {
                BanEntry<?> entry = bans.ipBan(socket == null ? null : socket.getAddress());
                if (entry == null) {
                    untouched.incrementAndGet();
                    return;
                }
                info = BanLookup.withBan(info, entry);
            }
            Component screen = render(current, category, info);
            if (screen != null) {
                event.reason(screen);
                record("kick " + player.getName() + " (" + event.getCause() + ") → " + category.id());
            }
        } catch (RuntimeException e) {
            error(e);
        }
    }

    // ── commands ──────────────────────────────────────────────────────────

    /** Sample values that look real but are clearly examples, for previews and tests. */
    public DisconnectInfo sample(Category category, String player) {
        Instant now = Instant.now();
        DisconnectInfo base = DisconnectInfo.of(player, "203.0.113.7", server.getOnlinePlayers().size(), server.getMaxPlayers());
        Component reason = Component.text(switch (category) {
            case PERMANENT_BAN, IP_BAN -> "Cheating (example)";
            case TEMPORARY_BAN -> "Griefing (example)";
            case KICK -> "Please read the rules (example)";
            default -> "Timed out (example)";
        });
        return switch (category) {
            case PERMANENT_BAN, IP_BAN -> new DisconnectInfo(player, base.ip(), reason, "ExampleMod",
                    now.minusSeconds(86_400), null, null, base.online(), base.max());
            case TEMPORARY_BAN -> new DisconnectInfo(player, base.ip(), reason, "ExampleMod",
                    now.minusSeconds(3_600), now.plusSeconds(2 * 86_400 + 5 * 3_600 + 30 * 60 + 30), null,
                    base.online(), base.max());
            default -> base.withReason(reason);
        };
    }

    public @Nullable Component render(Category category, DisconnectInfo info) {
        return render(runtime, category, info);
    }

    /**
     * Shows the shutdown screen. Paper disables plugins before it disconnects players on /stop,
     * so the kick event can not be used then; instead the players are disconnected here while
     * this plugin is being disabled. Other plugins are still enabled and see a normal quit.
     */
    public int shutdown(Collection<? extends Player> players) {
        Template template = runtime.templates().get(Category.SHUTDOWN);
        if (template == null || !template.enabled()) {
            return 0;
        }
        int count = 0;
        for (Player player : List.copyOf(players)) {
            InetSocketAddress socket = player.getAddress();
            DisconnectInfo info = DisconnectInfo.of(player.getName(),
                    socket == null ? null : socket.getAddress().getHostAddress(),
                    server.getOnlinePlayers().size(), server.getMaxPlayers());
            test(player, runtime.renderer().render(template, info, Instant.now()));
            count++;
        }
        return count;
    }

    /** Disconnects a player with a template; marked so the kick listener leaves it alone. Never bans. */
    public void test(Player player, Component screen) {
        testing.add(player.getUniqueId());
        player.kick(screen, PlayerKickEvent.Cause.PLUGIN);
        testing.remove(player.getUniqueId());
    }

    private @Nullable Component render(Runtime current, Category category, DisconnectInfo info) {
        Template template = current.templates().get(category);
        if (template == null || !template.enabled()) {
            return null;
        }
        return current.renderer().render(template, info, Instant.now());
    }

    private static @Nullable PlayerProfile profile(PlayerConnection connection) {
        if (connection instanceof PlayerLoginConnection login) {
            return login.getAuthenticatedProfile() != null ? login.getAuthenticatedProfile() : login.getUnsafeProfile();
        }
        if (connection instanceof PlayerConfigurationConnection configuration) {
            return configuration.getProfile();
        }
        return null;
    }

    private static @Nullable InetAddress address(PlayerConnection connection) {
        InetSocketAddress client = connection.getClientAddress();
        return client == null ? null : client.getAddress();
    }

    private void record(String what) {
        restyled.incrementAndGet();
        last = what;
    }

    private void error(RuntimeException e) {
        long now = System.nanoTime();
        if (now - lastErrorLog > 60_000_000_000L) {
            lastErrorLog = now;
            logger.log(Level.SEVERE, "Could not build a disconnect screen; the original message was kept", e);
        }
    }

    public long restyledCount() {
        return restyled.get();
    }

    public long untouchedCount() {
        return untouched.get();
    }

    public String last() {
        return last;
    }
}
