package net.tfminecraft.games;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Channel;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;

public final class Messages {
    private static PluginMessages config = PluginMessages.bundled(Games.class);
    private static Games owner;

    private Messages() {}

    static boolean load(Games plugin) {
        if (owner == plugin) {
            config.reload();
        } else {
            config = PluginMessages.load(plugin);
            owner = plugin;
            return true;
        }
        // On a read error TLibs retained the previous overrides. Keep their original book too.
        return config.problems().stream().noneMatch(problem -> problem.startsWith("messages.yml cannot be read"));
    }

    public static void reportReload(CommandSender sender, boolean ok) {
        String key = !ok ? "reload.failed" : config.problems().isEmpty() ? "reload.success" : "reload.problems";
        config.get(key,
                MessageType.STAFF, Arg.text("prefix", "")).on(Channel.CHAT).send(sender);
    }

    public static void refuse(Player player, String key) {
        // INFO with an explicit channel allows repeated clicks to get a response every time.
        config.get(key, MessageType.INFO, Arg.text("prefix", "")).on(Channel.ACTION_BAR).send(player);
    }

    public static String get(String path) {
        return get(path, new String[0]);
    }

    public static String get(String path, String... pairs) {
        Arg[] args = new Arg[1 + pairs.length / 2];
        args[0] = Arg.text("prefix", "");
        for (int i = 1; i < pairs.length; i += 2) {
            String name = pairs[i - 1];
            String value = pairs[i] == null ? "" : pairs[i];
            args[1 + i / 2] = switch (name) {
                case "cards", "rank", "suit", "reason" -> Arg.trusted(name, value);
                default -> Arg.text(name, value);
            };
        }
        if (path.equals("place.options_confirm") || path.equals("place.options_cancel")) {
            String id = path.substring("place.options_".length());
            return config.get(path, MessageType.INFO, args[0],
                    Arg.component("button", config.button(id).component())).legacy();
        }
        Message message = config.get(path, MessageType.INFO, args);
        return switch (path) {
            case "place.gui_title", "place.options_title" -> message.onLightBackground().legacy();
            default -> message.legacy();
        };
    }

    public static String bookField(String id, String field, String value) {
        if (pages(id) == 0) {
            return value;
        }
        return config.get("books." + id + "." + field, MessageType.INFO, Arg.text("value", value)).plain();
    }

    public static String page(String id, int number, String original) {
        String text = original.replace("#6b3f1d&l", "<header>")
                .replace("#6b3f1d", "<accent>")
                .replace("#232323", "</header><text>").replace("#7a2f2f", "</header><error>");
        Message source = config.text(text, MessageType.INFO).onLightBackground();
        if (number > pages(id)) {
            return source.legacy();
        }
        return config.get("books." + id + ".page-" + number, MessageType.INFO,
                Arg.component("page", source.component())).onLightBackground().legacy();
    }

    // Extra pages and server-specific books continue to come from help.yml.
    private static int pages(String id) {
        return switch (id) {
            case "index", "freeplay" -> 6;
            case "blackjack" -> 17;
            case "poker" -> 20;
            case "draw" -> 9;
            default -> 0;
        };
    }
}
