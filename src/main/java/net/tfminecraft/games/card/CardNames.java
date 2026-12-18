package net.tfminecraft.games.card;

import java.util.Locale;

import org.bukkit.Color;

import net.tfminecraft.games.Messages;

/**
 * Suit dust matches the cards theme. Rank names are catalog ranks (ace is 1).
 */
public final class CardNames {

    private CardNames() {}

    public static String suitLabel(String suit) {
        if (suit == null || suit.isBlank()) {
            return Messages.get("card.unknown_suit");
        }
        return switch (suit.toLowerCase(Locale.ROOT)) {
            case "cerrith" -> Messages.get("card.cerrith");
            case "seithr" -> Messages.get("card.seithr");
            case "oseni" -> Messages.get("card.oseni");
            case "mitlan" -> Messages.get("card.mitlan");
            default -> Messages.get("card.other_suit", "value", capitalize(suit));
        };
    }

    public static String rankLabel(Card card) {
        if (card == null) {
            return Messages.get("card.unknown_rank");
        }
        if (card.isJoker()) {
            return Messages.get("card.joker");
        }
        return switch (card.getRank()) {
            case 1 -> Messages.get("card.ace");
            case 11 -> Messages.get("card.jack");
            case 12 -> Messages.get("card.queen");
            case 13 -> Messages.get("card.king");
            default -> Messages.get("card.number", "n", String.valueOf(card.getRank()));
        };
    }

    public static Color suitDust(Card card) {
        if (card == null || card.isJoker() || card.getSuit() == null) {
            return Color.fromRGB(0xaa, 0xaa, 0xaa);
        }
        return switch (card.getSuit().toLowerCase(Locale.ROOT)) {
            case "cerrith" -> Color.fromRGB(0x55, 0xff, 0x55);
            case "seithr" -> Color.fromRGB(0xff, 0xff, 0xff);
            case "oseni" -> Color.fromRGB(0xff, 0xaa, 0x00);
            case "mitlan" -> Color.fromRGB(0x55, 0x55, 0xff);
            default -> Color.fromRGB(0xaa, 0xaa, 0xaa);
        };
    }

    private static String capitalize(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
