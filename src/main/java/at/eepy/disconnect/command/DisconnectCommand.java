package at.eepy.disconnect.command;

import at.eepy.disconnect.EepyDisconnect;
import at.eepy.disconnect.detect.DisconnectService;
import at.eepy.disconnect.model.Category;
import at.eepy.disconnect.template.Template;
import at.eepy.disconnect.template.TemplateRenderer;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.ban.BanListType;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * {@code /eepydisconnect} (alias {@code /edisconnect}) built with Paper's
 * Brigadier API. Nothing here can ban anyone: {@code test} only disconnects the
 * sender, and only after an explicit {@code confirm}.
 */
public final class DisconnectCommand {

    private static final String ADMIN = "eepydisconnect.admin";

    private final EepyDisconnect plugin;

    public DisconnectCommand(EepyDisconnect plugin) {
        this.plugin = plugin;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        SuggestionProvider<CommandSourceStack> templates = (ctx, builder) -> {
            String typed = builder.getRemainingLowerCase();
            Arrays.stream(Category.values()).map(Category::id).filter(id -> id.startsWith(typed)).forEach(builder::suggest);
            return builder.buildFuture();
        };
        return Commands.literal("eepydisconnect")
                .executes(this::info)
                .then(Commands.literal("help").executes(this::help))
                .then(Commands.literal("reload").requires(permission("eepydisconnect.reload")).executes(this::reload))
                .then(Commands.literal("templates").requires(permission("eepydisconnect.preview")).executes(this::templates))
                .then(Commands.literal("preview").requires(permission("eepydisconnect.preview"))
                        .then(Commands.argument("template", StringArgumentType.word()).suggests(templates)
                                .executes(this::preview)))
                .then(Commands.literal("test").requires(permission("eepydisconnect.test"))
                        .then(Commands.argument("template", StringArgumentType.word()).suggests(templates)
                                .executes(ctx -> test(ctx, false))
                                .then(Commands.literal("confirm").executes(ctx -> test(ctx, true)))))
                .then(Commands.literal("debug").requires(permission("eepydisconnect.debug")).executes(this::debug))
                .build();
    }

    private int info(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        long enabled = service().runtime().templates().values().stream().filter(Template::enabled).count();
        send(sender, "<prefix><text>EepyDisconnect <primary><version></primary> <subtle>· ban & kick screens for <server></subtle></text>",
                Placeholder.unparsed("version", plugin.getPluginMeta().getVersion()),
                Placeholder.unparsed("server", service().runtime().config().branding().get("server")));
        send(sender, "<muted>Templates</muted> <text><enabled>/<total> enabled</text>  <line>·</line>  <subtle>/eepydisconnect help</subtle>",
                Placeholder.unparsed("enabled", Long.toString(enabled)),
                Placeholder.unparsed("total", Integer.toString(Category.values().length)));
        return Command.SINGLE_SUCCESS;
    }

    private int help(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        send(sender, "<prefix><highlight>Commands</highlight>");
        helpLine(sender, null, "/eepydisconnect", "Plugin information");
        helpLine(sender, "eepydisconnect.reload", "/eepydisconnect reload", "Reload config and templates");
        helpLine(sender, "eepydisconnect.preview", "/eepydisconnect templates", "List all templates");
        helpLine(sender, "eepydisconnect.preview", "/eepydisconnect preview <template>", "Show a template in chat");
        helpLine(sender, "eepydisconnect.test", "/eepydisconnect test <template>", "See the real screen yourself (no ban)");
        helpLine(sender, "eepydisconnect.debug", "/eepydisconnect debug", "Technical information");
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        EepyDisconnect.LoadResult result = plugin.reload();
        for (String error : result.errors()) {
            int colon = error.indexOf(": ");
            send(sender, message("reload-failed"),
                    Placeholder.unparsed("file", colon < 0 ? "a file" : error.substring(0, colon)),
                    Placeholder.unparsed("error", colon < 0 ? error : error.substring(colon + 2)));
            plugin.getLogger().warning(error);
        }
        long enabled = service().runtime().templates().values().stream().filter(Template::enabled).count();
        send(sender, message("reload-success"),
                Placeholder.unparsed("ms", Long.toString(result.millis())),
                Placeholder.unparsed("enabled", Long.toString(enabled)),
                Placeholder.unparsed("total", Integer.toString(Category.values().length)));
        if (!result.warnings().isEmpty()) {
            send(sender, message("reload-warnings"), Placeholder.unparsed("count", Integer.toString(result.warnings().size())));
            if (sender instanceof Player) {
                result.warnings().forEach(warning -> send(sender, "<subtle>• <warning></subtle>",
                        Placeholder.unparsed("warning", warning)));
            }
        }
        return Command.SINGLE_SUCCESS;
    }

    private int templates(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        send(sender, "<prefix><highlight>Templates</highlight> <subtle>(templates/\\<name>.yml)</subtle>");
        for (Category category : Category.values()) {
            Template template = service().runtime().templates().get(category);
            boolean on = template != null && template.enabled();
            send(sender, (on ? "<primary>●</primary>" : "<subtle>○</subtle>") + " <text><id></text> <subtle><state></subtle>",
                    Placeholder.unparsed("id", category.id()),
                    Placeholder.unparsed("state", on ? "" : "disabled, original message is kept"));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int preview(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        Category category = category(ctx);
        if (category == null) {
            return 0;
        }
        send(sender, message("preview-header"), Placeholder.unparsed("template", category.id()));
        Template template = service().runtime().templates().get(category);
        if (template == null || !template.enabled()) {
            send(sender, message("template-disabled"), Placeholder.unparsed("template", category.id()));
        }
        Component screen = screen(category, sender.getName());
        sender.sendMessage(screen);
        return Command.SINGLE_SUCCESS;
    }

    private int test(CommandContext<CommandSourceStack> ctx, boolean confirmed) {
        CommandSender sender = ctx.getSource().getSender();
        Category category = category(ctx);
        if (category == null) {
            return 0;
        }
        if (!(sender instanceof Player player)) {
            send(sender, message("player-only"));
            return 0;
        }
        if (!confirmed) {
            send(sender, message("test-confirm"), Placeholder.unparsed("template", category.id()));
            return Command.SINGLE_SUCCESS;
        }
        service().test(player, screen(category, player.getName()));
        return Command.SINGLE_SUCCESS;
    }

    private int debug(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        DisconnectService.Runtime runtime = service().runtime();
        send(sender, "<prefix><highlight>Debug</highlight>");
        row(sender, "Plugin", "EepyDisconnect " + plugin.getPluginMeta().getVersion() + " · " + Bukkit.getName() + " "
                + Bukkit.getVersion() + " · Java " + Runtime.version());
        long enabled = runtime.templates().values().stream().filter(Template::enabled).count();
        row(sender, "Templates", enabled + "/" + Category.values().length + " enabled");
        row(sender, "Behaviour", "whitelist → " + runtime.config().whitelistTemplate().id()
                + " · technical " + onOff(runtime.config().restyleTechnical())
                + " · plugin kicks " + onOff(runtime.config().restylePluginKicks())
                + " · confirmed bans " + onOff(runtime.config().restyleConfirmedBans()));
        row(sender, "Time", runtime.config().zone() + " · " + runtime.config().dateFormat().format(ZonedDateTime.now(runtime.config().zone())));
        row(sender, "Handled", service().restyledCount() + " restyled · " + service().untouchedCount() + " left original");
        row(sender, "Last", service().last());
        row(sender, "Ban lists", Bukkit.getBanList(BanListType.PROFILE).getEntries().size() + " players · "
                + Bukkit.getBanList(BanListType.IP).getEntries().size() + " addresses (read only)");
        row(sender, "Config", runtime.warnings().size() + " warning(s)");
        return Command.SINGLE_SUCCESS;
    }

    // ── helpers ───────────────────────────────────────────────────────────

    private Component screen(Category category, String player) {
        Component screen = service().render(category, service().sample(category, player));
        if (screen == null) {
            // Disabled template: render it anyway for previews/tests.
            Template template = service().runtime().templates().get(category);
            screen = service().runtime().renderer().render(new Template(category, true, template.lines()),
                    service().sample(category, player), Instant.now());
        }
        return screen;
    }

    private @Nullable Category category(CommandContext<CommandSourceStack> ctx) {
        String raw = StringArgumentType.getString(ctx, "template");
        Category category = Category.byId(raw);
        if (category == null) {
            send(ctx.getSource().getSender(), message("unknown-template"), Placeholder.unparsed("template", raw),
                    Placeholder.unparsed("templates", String.join(", ", Arrays.stream(Category.values()).map(Category::id).toList())));
        }
        return category;
    }

    private DisconnectService service() {
        return plugin.service();
    }

    private String message(String key) {
        return service().runtime().config().message(key);
    }

    private void send(CommandSender sender, String text, TagResolver... tags) {
        if (text.isEmpty()) {
            return;
        }
        TemplateRenderer renderer = service().runtime().renderer();
        Component prefix = renderer.parse(service().runtime().config().message("prefix"));
        sender.sendMessage(renderer.parse(text, TagResolver.resolver(Placeholder.component("prefix", prefix), TagResolver.resolver(tags))));
    }

    private void helpLine(CommandSender sender, @Nullable String permission, String usage, String description) {
        if (permission == null || allowed(sender, permission)) {
            send(sender, "<primary><usage></primary> <line>›</line> <text><description></text>",
                    Placeholder.unparsed("usage", usage), Placeholder.unparsed("description", description));
        }
    }

    private void row(CommandSender sender, String label, String value) {
        send(sender, "<muted><label></muted> <line>›</line> <text><value></text>",
                Placeholder.unparsed("label", String.format(Locale.ROOT, "%-10s", label)),
                Placeholder.unparsed("value", value));
    }

    private static String onOff(boolean value) {
        return value ? "on" : "off";
    }

    private static Predicate<CommandSourceStack> permission(String node) {
        return source -> allowed(source.getSender(), node);
    }

    private static boolean allowed(CommandSender sender, String node) {
        return sender.hasPermission(node) || sender.hasPermission(ADMIN);
    }
}
