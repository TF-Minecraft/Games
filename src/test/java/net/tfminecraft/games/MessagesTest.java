package net.tfminecraft.games;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import net.tfminecraft.tlibs.feedback.Channel;
import net.tfminecraft.tlibs.feedback.PluginMessages;
import net.tfminecraft.tlibs.feedback.SentMessages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessagesTest {
    @TempDir Path directory;
    private Games previousPlugin;
    private Object previousConfig;
    private Field config;
    private Logger logger;

    @BeforeEach
    void saveState() throws Exception {
        previousPlugin = Games.plugin;
        config = Messages.class.getDeclaredField("config");
        config.setAccessible(true);
        previousConfig = config.get(null);
        Games.plugin = mock(Games.class);
        when(Games.plugin.getName()).thenReturn("Games");
        when(Games.plugin.getDataFolder()).thenReturn(directory.toFile());
        when(Games.plugin.getResource(anyString())).thenAnswer(call ->
                Games.class.getResourceAsStream("/" + call.getArgument(0)));
        logger = mock(Logger.class);
        when(Games.plugin.getLogger()).thenReturn(logger);
    }

    @AfterEach
    void restoreState() throws Exception {
        Games.plugin = previousPlugin;
        config.set(null, previousConfig);
    }

    @Test
    void overridesAndBrokenReload() throws Exception {
        Path file = directory.resolve("messages.yml");
        Files.writeString(file, "poker:\n  action_called: '&a{prefix}Custom {name}'\n  action_folded: ''\n");
        Messages.load(Games.plugin);
        assertEquals("\u00a7aCustom <red>Alice", Messages.get("poker.action_called", "name", "<red>Alice"));
        assertEquals("", Messages.get("poker.action_folded"));
        assertTrue(Messages.get("poker.allin_notice").contains("betting turns"));
        try (var sent = SentMessages.record()) {
            Messages.reportReload(mock(org.bukkit.entity.Player.class), true);
            assertTrue(sent.all().getFirst().message().plain().contains("warnings"));
        }
        Files.writeString(file, "broken: [");
        Messages.load(Games.plugin);
        assertEquals("", Messages.get("poker.action_folded"));
        try (var sent = SentMessages.record()) {
            var staff = mock(org.bukkit.entity.Player.class);
            Messages.reportReload(staff, true);
            assertTrue(sent.all().getFirst().message().plain().contains("warnings"));
            Messages.reportReload(staff, false);
            assertTrue(sent.all().getLast().message().plain().contains("failed"));
        }
    }

    @Test
    void failedReloadKeepsTheWholeBookAndCustomHex() throws Exception {
        var books = net.tfminecraft.games.cache.Cache.helpBooks;
        var before = new java.util.LinkedHashMap<>(books);
        try {
            var loader = new net.tfminecraft.games.loader.HelpLoader();
            Path help = directory.resolve("help.yml");
            Path messages = directory.resolve("messages.yml");
            Files.writeString(help, "poker:\n  pages: ['#123456Custom', 'Original']\n");
            Files.writeString(messages, "books:\n  poker:\n    title: First\n");
            assertTrue(Messages.load(Games.plugin));
            assertTrue(loader.loadSafe(help.toFile()));
            var original = books.get("poker");
            assertEquals("First", original.title());
            assertEquals("\u00a7x\u00a71\u00a72\u00a73\u00a74\u00a75\u00a76Custom", original.pages().getFirst());
            Files.writeString(messages, "books:\n  poker:\n    title: Second\n    page-2: Changed\n");
            Files.writeString(help, "broken: [");
            assertTrue(Messages.load(Games.plugin));
            assertFalse(loader.loadSafe(help.toFile()));
            assertSame(original, books.get("poker"));
            assertEquals("First", books.get("poker").title());
            assertTrue(books.get("poker").pages().getLast().endsWith("Original"));
            Files.writeString(messages, "broken: [");
            assertFalse(Messages.load(Games.plugin));
        } finally {
            books.clear();
            books.putAll(before);
        }
    }

    @Test
    void shippedKeysMatchUsesAndOldFilesRemainValid() throws Exception {
        var resources = Path.of("src/main/resources");
        var yaml = YamlConfiguration.loadConfiguration(resources.resolve("messages.yml").toFile());
        Set<String> keys = new TreeSet<>();
        for (String path : yaml.getKeys(true)) {
            if (path.endsWith(".text")) {
                keys.add(path.substring(0, path.length() - 5));
            }
        }
        Set<String> used = new TreeSet<>();
        var literal = Pattern.compile("\"([a-z]+\\.[a-z_]+)\"");
        var direct = Pattern.compile("Messages\\.(?:get\\(|refuse\\(player, )\"([^\"]+)\"(?!\\.)");
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                direct.matcher(source).results().forEach(match -> used.add(match.group(1)));
                if (file.endsWith("ConfigLoader.java")) continue;
                literal.matcher(source).results().map(match -> match.group(1))
                        .filter(key -> yaml.contains(key.split("\\.")[0]))
                        .filter(key -> !key.endsWith(".yml") && !key.endsWith("_")).forEach(used::add);
            }
        }
        var help = YamlConfiguration.loadConfiguration(resources.resolve("help.yml").toFile());
        for (String book : help.getKeys(false)) {
            String prefix = "books." + book + ".";
            used.add(prefix + "title");
            used.add(prefix + "author");
            for (int i = 1; i <= help.getStringList(book + ".pages").size(); i++) {
                used.add(prefix + "page-" + i);
            }
        }
        // Older full files contain these retired messages. Keep accepting their overrides on reload.
        var retired = Set.of("dealer.already", "dealer.left", "dealer.no_flush", "dealer.none", "hand.locked",
                "poker.called", "poker.checked", "poker.folded", "poker.raised", "wager.spawn_failed");
        assertTrue(keys.containsAll(retired));
        keys.removeAll(retired);
        assertEquals(used, keys);
        var bundled = PluginMessages.bundled(Games.class);
        assertEquals(java.util.List.of(), bundled.problems());
        for (String key : keys) {
            assertFalse(bundled.get(key, net.tfminecraft.tlibs.feedback.MessageType.INFO).plain().isBlank(), key);
        }
    }

    @Test
    void usageAndNestedCardNamesStayLiteral() {
        assertTrue(Messages.get("bet.usage").contains("min <n>"));
        assertTrue(Messages.get("poker.usage").contains("<player>"));
        String card = Messages.get("hand.card", "rank", Messages.get("card.king"),
                "suit", Messages.get("card.mitlan"));
        String shown = Messages.get("hand.shown", "name", "<red>Alice", "cards", card);
        assertTrue(shown.contains("<red>Alice"));
        assertTrue(shown.contains("\u00a79Mitlan"));
        assertTrue(shown.contains("\u00a7fKing"));
        assertFalse(shown.contains("{cards}"));
    }

    @Test
    void actionBarRepeatsAndKeepsItsChannel() {
        var player = mock(org.bukkit.entity.Player.class);
        try (var sent = SentMessages.record()) {
            Messages.refuse(player, "dealer.taken");
            Messages.refuse(player, "dealer.taken");
            assertEquals(2, sent.all().size());
            assertEquals(Set.of(Channel.ACTION_BAR), sent.all().getFirst().message().channels());
        }
    }
}
