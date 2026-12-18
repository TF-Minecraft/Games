package net.tfminecraft.games;

import org.bukkit.command.CommandSender;

/** Deliver pre-rendered game lines, including identical consecutive results, without extra sounds. */
public final class Chat {
    private Chat() {}

    public static void send(CommandSender recipient, String line) {
        if (!line.isEmpty()) {
            recipient.sendMessage(line);
        }
    }
}
