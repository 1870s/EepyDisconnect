package at.eepy.disconnect.detect;

import at.eepy.disconnect.model.Category;
import net.kyori.adventure.text.Component;
import org.bukkit.event.player.PlayerKickEvent.Cause;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClassifierTest {

    private static final Classifier.ServerTexts TEXTS = new Classifier.ServerTexts(
            "You are not whitelisted on this server!", "The server is full!");

    private static Category kick(Cause cause) {
        return Classifier.kick(cause, false, Category.WHITELIST, true, false);
    }

    @Test
    void vanillaLoginRefusalsAreRecognisedByTheirTranslationKey() {
        assertEquals(Classifier.LoginReason.PROFILE_BAN,
                Classifier.login(Component.translatable("multiplayer.disconnect.banned.reason", Component.text("x")), TEXTS));
        assertEquals(Classifier.LoginReason.PROFILE_BAN,
                Classifier.login(Component.translatable("multiplayer.disconnect.banned.expiration"), TEXTS));
        assertEquals(Classifier.LoginReason.IP_BAN, Classifier.login(Component.translatable("multiplayer.disconnect.banned_ip.reason"), TEXTS));
        assertEquals(Classifier.LoginReason.WHITELIST, Classifier.login(Component.translatable("multiplayer.disconnect.not_whitelisted"), TEXTS));
        assertEquals(Classifier.LoginReason.SERVER_FULL, Classifier.login(Component.translatable("multiplayer.disconnect.server_full"), TEXTS));
    }

    @Test
    void paperTextRefusalsAreRecognisedByTheExactConfiguredText() {
        assertEquals(Classifier.LoginReason.WHITELIST, Classifier.login(Component.text("You are not whitelisted on this server!"), TEXTS));
        assertEquals(Classifier.LoginReason.SERVER_FULL, Classifier.login(Component.text("The server is full!"), TEXTS));
        assertNull(Classifier.login(Component.text("You are not whitelisted on this server! (AntiVPN)"), TEXTS));
        assertEquals("You are not whitelisted on this server!", Classifier.plain("&cYou are not whitelisted on this server!"));
    }

    @Test
    void messagesFromOtherPluginsAreNotRecognised() {
        assertNull(Classifier.login(Component.text("You are banned! (LiteBans)"), TEXTS));
        assertNull(Classifier.login(Component.translatable("some.other.plugin.key"), TEXTS));
        assertNull(Classifier.login(null, TEXTS));
    }

    @Test
    void kickCausesMapToTheRightTemplate() {
        assertEquals(Category.KICK, kick(Cause.KICK_COMMAND));
        assertEquals(Category.PERMANENT_BAN, kick(Cause.BANNED));
        assertEquals(Category.IP_BAN, kick(Cause.IP_BANNED));
        assertEquals(Category.WHITELIST, kick(Cause.WHITELIST));
        assertEquals(Category.AFK, kick(Cause.IDLING));
        assertEquals(Category.RESTART, kick(Cause.RESTART_COMMAND));
        assertEquals(Category.MAINTENANCE, Classifier.kick(Cause.WHITELIST, false, Category.MAINTENANCE, true, false));
    }

    @Test
    void technicalDisconnectsAreNeverShownAsModeration() {
        for (String name : Classifier.TECHNICAL) {
            assertEquals(Category.GENERIC, kick(Cause.valueOf(name)), name);
        }
        assertNull(Classifier.kick(Cause.TIMEOUT, false, Category.WHITELIST, false, false), "technical restyling off");
    }

    @Test
    void pluginKicksAreLeftAloneUnlessEnabled() {
        assertNull(kick(Cause.PLUGIN));
        assertNull(kick(Cause.UNKNOWN));
        assertEquals(Category.KICK, Classifier.kick(Cause.PLUGIN, false, Category.WHITELIST, true, true));
    }

    @Test
    void stoppingTheServerWinsOverTheCause() {
        assertEquals(Category.SHUTDOWN, Classifier.kick(Cause.PLUGIN, true, Category.WHITELIST, true, false));
        assertEquals(Category.SHUTDOWN, Classifier.kick(Cause.UNKNOWN, true, Category.WHITELIST, true, false));
        assertEquals(Category.RESTART, Classifier.kick(Cause.RESTART_COMMAND, true, Category.WHITELIST, true, false));
    }
}
