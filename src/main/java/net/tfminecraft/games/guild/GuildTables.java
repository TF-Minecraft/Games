package net.tfminecraft.games.guild;

import net.tfminecraft.games.Chat;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.api.SimpleFactionsApi;
import net.tfminecraft.simplefactions.enums.GuildModifier;
import net.tfminecraft.games.Games;
import net.tfminecraft.games.Messages;
import net.tfminecraft.games.table.Table;
import net.tfminecraft.games.table.TableHouse;
import net.tfminecraft.games.table.TableManager;

/**
 * SimpleFactions guild auto-dealer caps. Isolated so blackjack/GUI do not import SF.
 */
public final class GuildTables {

    private static boolean loggedFail;

    private GuildTables() {}

    public static boolean counts(Table table) {
        return table != null && !table.staffMint()
                && table.ownerGuildId() != null && !table.ownerGuildId().isBlank();
    }

    public static boolean wouldCount(TableHouse house) {
        return house != null && !house.staffMint();
    }

    /**
     * True when this table's house money comes from something other than a person: the staff mint,
     * or the bank of the guild that owns it. That is a different question from who turns the cards,
     * so a guild table is backed whether or not somebody is stood at the shoe. A table with no
     * guild is stocked by whoever deals it, out of their own pocket.
     */
    public static boolean houseBacked(Table table) {
        if (table == null) {
            return false;
        }
        return table.staffMint() || (table.ownerGuildId() != null && !table.ownerGuildId().isBlank());
    }

    public static String guildId(Player player) {
        if (player == null) {
            return null;
        }
        try {
            if (!sfReady()) {
                return null;
            }
            Guild guild = FactionManager.getGuildByMember(player);
            if (guild == null) {
                return null;
            }
            String id = guild.getId();
            return id == null || id.isBlank() ? null : id;
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return null;
        }
    }

    public static String displayName(String guildId) {
        if (guildId == null || guildId.isBlank()) {
            return null;
        }
        try {
            Guild guild = guild(guildId);
            if (guild == null) {
                return null;
            }
            String name = guild.getName();
            return name == null || name.isBlank() ? null : name;
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return null;
        }
    }

    public static int cap(String guildId) {
        try {
            if (!sfReady()) {
                return 0;
            }
            Guild guild = FactionManager.getGuildByString(guildId);
            if (guild == null) {
                return 0;
            }
            return Math.max(0, (int) guild.getModifier(GuildModifier.AUTO_DEALER_TABLES));
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return 0;
        }
    }

    public static int count(String guildId) {
        int n = 0;
        UUID current = incarnation(guildId);
        for (Table table : TableManager.get().tables()) {
            if (counts(table) && guildId.equals(table.ownerGuildId())
                    && current != null && current.equals(table.ownerGuildIncarnation())) {
                n++;
            }
        }
        return n;
    }

    public static boolean canAddGuildAuto(String guildId) {
        return count(guildId) < cap(guildId);
    }

    public static boolean overCap(String guildId) {
        return count(guildId) > cap(guildId);
    }

    public static boolean frozen(Table table) {
        return counts(table) && (!owns(table.ownerGuildId(), table.ownerGuildIncarnation())
                || overCap(table.ownerGuildId()));
    }

    public static boolean canStartGuildAutoRound(Table table) {
        if (counts(table) && !owns(table.ownerGuildId(), table.ownerGuildIncarnation())) return false;
        if (table.live()) {
            return true;
        }
        return !frozen(table);
    }

    /**
     * Null if this house may be saved/placed. Otherwise a messages.yml key.
     */
    public static String refuseKey(Player player, TableHouse house, Table existing) {
        if (house != null && house.staffMint()) {
            return null;
        }
        if (!wouldCount(house)) {
            return null;
        }
        String id = house.ownerGuildId();
        if (id == null || id.isBlank()) {
            id = guildId(player);
            house.setOwnerGuildId(id);
        }
        if (id == null) {
            return "place.no_guild";
        }
        if (existing == null && house.ownerGuildIncarnation() == null)
            house.setOwnerGuildIncarnation(incarnation(id));
        if (!owns(id, house.ownerGuildIncarnation()) || !isLeader(id, player)) {
            return "place.not_leader";
        }
        if (existing != null && counts(existing)) {
            return null;
        }
        if (!canAddGuildAuto(id)) {
            return "place.no_slots";
        }
        return null;
    }

    public static void tellRefuse(Player player, String key, TableHouse house) {
        if ("place.no_slots".equals(key)) {
            String id = house.ownerGuildId();
            Chat.send(player, Messages.get(key,
                    "used", String.valueOf(count(id)),
                    "cap", String.valueOf(cap(id))));
            return;
        }
        Chat.send(player, Messages.get(key));
    }

    public static void stampGuild(Player player, TableHouse house) {
        if (house.staffMint()) {
            return;
        }
        if (house.ownerGuildId() == null || house.ownerGuildId().isBlank()) {
            house.setOwnerGuildId(guildId(player));
            house.setOwnerGuildIncarnation(incarnation(house.ownerGuildId()));
        }
    }

    public static boolean mayDeal(Table table, Player player) {
        if (table == null || player == null) {
            return false;
        }
        if (table.ownershipHeld() || table.estatePending()) return false;
        if (player.hasPermission(TableHouse.STAFF_PERM) || player.hasPermission("games.admin")) {
            return true;
        }
        String guildId = table.ownerGuildId();
        if (guildId != null && !guildId.isBlank()) {
            return owns(guildId, table.ownerGuildIncarnation()) && isMember(guildId, player);
        }
        return net.tfminecraft.games.ownership.OwnershipKind.of(table) == net.tfminecraft.games.ownership.OwnershipKind.PRIVATE
                && !table.estatePending() && net.tfminecraft.games.ownership.CharacterAccess.owns(table, player);
    }

    /** True for the leader of the guild that owns this table, who is the one who may place and remove it. */
    public static boolean leadsOwner(Table table, Player player) {
        String guildId = table.ownerGuildId();
        return owns(guildId, table.ownerGuildIncarnation()) && isLeader(guildId, player);
    }

    /** An incarnation lookup that keeps "no such guild" apart from "could not ask". */
    public record Lookup(UUID incarnation, boolean failed) {}

    public static Lookup resolveIncarnation(String guildId) {
        if (guildId == null || guildId.isBlank()) return new Lookup(null, false);
        try {
            if (!sfReady()) return new Lookup(null, true);
            Guild guild = FactionManager.getGuildByString(guildId);
            if (guild == null) return new Lookup(null, false);
            UUID incarnation = guild.getIncarnationId();
            // A live guild without an incarnation is not proof of deletion; ask again later.
            return incarnation == null ? new Lookup(null, true) : new Lookup(incarnation, false);
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return new Lookup(null, true);
        }
    }

    public static UUID incarnation(String guildId) {
        Lookup lookup = resolveIncarnation(guildId);
        return lookup.failed() ? null : lookup.incarnation();
    }

    public static boolean owns(String guildId, UUID incarnation) {
        return incarnation != null && incarnation.equals(incarnation(guildId));
    }

    public static boolean ready() {
        try {
            return sfReady();
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    private static boolean isMember(String guildId, Player player) {
        try {
            Guild guild = guild(guildId);
            return guild != null && guild.isMember(player);
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    private static boolean isLeader(String guildId, Player player) {
        try {
            Guild guild = guild(guildId);
            if (guild == null) {
                return false;
            }
            return guild.isLeader(player);
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    // Moving guild money lives in the wager package, behind BankAccount, so a withdrawal cannot
    // happen without the matching leg on the felt. See net.tfminecraft.games.wager.GuildBank.

    private static Guild guild(String guildId) {
        if (!sfReady()) {
            return null;
        }
        return FactionManager.getGuildByString(guildId);
    }

    private static boolean sfReady() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("SimpleFactions");
        return plugin != null && plugin.isEnabled() && SimpleFactionsApi.ready();
    }

    private static void warn(Throwable ex) {
        if (!loggedFail) {
            loggedFail = true;
            if (Games.plugin != null) Games.plugin.getLogger().warning("[Games] SimpleFactions guild tables skipped: " + ex.getMessage());
        }
    }
}
