package at.eepy.disconnect;

import at.eepy.disconnect.command.DisconnectCommand;
import at.eepy.disconnect.config.ConfigStore;
import at.eepy.disconnect.config.DisconnectConfig;
import at.eepy.disconnect.config.Settings;
import at.eepy.disconnect.detect.Classifier;
import at.eepy.disconnect.detect.DisconnectService;
import at.eepy.disconnect.model.Category;
import at.eepy.disconnect.template.Template;
import at.eepy.disconnect.template.TemplateCompiler;
import at.eepy.disconnect.template.TemplateRenderer;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * EepyDisconnect entry point: loads config.yml, messages.yml and the templates,
 * and registers the {@link DisconnectService}. No tasks, no storage.
 */
public final class EepyDisconnect extends JavaPlugin {

    private ConfigStore store;
    private @Nullable DisconnectService service;

    /** Outcome of a (re)load. */
    public record LoadResult(List<String> errors, List<String> warnings, long millis) {
    }

    @Override
    public void onEnable() {
        store = new ConfigStore(this);
        List<String> errors = new ArrayList<>();
        DisconnectService.Runtime runtime = buildRuntime(errors);
        errors.forEach(error -> getLogger().severe(error + " (using the bundled defaults for this file)"));
        runtime.warnings().forEach(getLogger()::warning);

        DisconnectService created = new DisconnectService(getServer(), getLogger(), runtime);
        this.service = created;
        getServer().getPluginManager().registerEvents(created, this);
        DisconnectCommand command = new DisconnectCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> event.registrar().register(command.build(), "EepyDisconnect administration", List.of("edisconnect")));
        long enabled = runtime.templates().values().stream().filter(Template::enabled).count();
        getLogger().info("Enabled with " + enabled + "/" + runtime.templates().size() + " templates.");
    }

    @Override
    public void onDisable() {
        if (service != null && getServer().isStopping()) {
            int shown = service.shutdown(getServer().getOnlinePlayers());
            if (shown > 0) {
                getLogger().info("Showed the shutdown screen to " + shown + " player(s).");
            }
        }
        HandlerList.unregisterAll(this);
        service = null;
    }

    /** Reloads every file; a broken file keeps its previous version. */
    public LoadResult reload() {
        long started = System.nanoTime();
        List<String> errors = new ArrayList<>();
        DisconnectService.Runtime runtime = buildRuntime(errors);
        service().apply(runtime);
        runtime.warnings().forEach(getLogger()::warning);
        return new LoadResult(List.copyOf(errors), runtime.warnings(), (System.nanoTime() - started) / 1_000_000);
    }

    public DisconnectService service() {
        return Objects.requireNonNull(service, "plugin is not enabled");
    }

    private DisconnectService.Runtime buildRuntime(List<String> errors) {
        List<String> warnings = new ArrayList<>();
        Settings config = new Settings(loadOrKeep(ConfigStore.MAIN, errors), ConfigStore.MAIN, warnings);
        Settings messages = new Settings(loadOrKeep(ConfigStore.MESSAGES, errors), ConfigStore.MESSAGES, warnings);
        DisconnectConfig parsed = DisconnectConfig.parse(config, messages);
        TemplateCompiler compiler = new TemplateCompiler(parsed.components());
        Map<Category, Template> templates = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            String file = templateFile(category);
            templates.put(category, compiler.compile(category, new Settings(loadOrKeep(file, errors), file, warnings)));
        }
        // Paper sends the whitelist and server-full refusals as text from spigot.yml. Read once per load
        // (never during a login); the defaults are Spigot's own.
        YamlConfiguration spigot = YamlConfiguration.loadConfiguration(new File("spigot.yml"));
        Classifier.ServerTexts serverTexts = new Classifier.ServerTexts(
                Classifier.plain(spigot.getString("messages.whitelist", "You are not whitelisted on this server!")),
                Classifier.plain(spigot.getString("messages.server-full", "The server is full!")));
        return new DisconnectService.Runtime(parsed, Map.copyOf(templates), new TemplateRenderer(parsed), serverTexts,
                List.copyOf(warnings));
    }

    private YamlConfiguration loadOrKeep(String name, List<String> errors) {
        try {
            return store.load(name);
        } catch (ConfigStore.LoadException e) {
            errors.add(name + ": " + e.getMessage());
            return store.lastGoodOrDefault(name);
        }
    }

    public static String templateFile(Category category) {
        return "templates/" + category.id() + ".yml";
    }
}
