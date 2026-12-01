package br.com.ciriland.core;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class CirilandScoreboard implements Listener {
    private final CirilandCore plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final DecimalFormat money = new DecimalFormat("#,##0.##");
    private final String[] entries = new String[10];

    public CirilandScoreboard(CirilandCore plugin) {
        this.plugin = plugin;
        for (int i = 0; i < entries.length; i++) entries[i] = ChatColor.values()[i].toString();
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 40L);
    }

    private void updateAll() {
        for (Player player : Bukkit.getOnlinePlayers()) update(player);
    }

    private void update(Player player) {
        Scoreboard board = boards.computeIfAbsent(player.getUniqueId(), id -> createBoard());
        if (player.getScoreboard() != board) player.setScoreboard(board);
        updateOverheadTags(board);

        String world = player.getWorld().getName();
        if (world.length() > 16) world = world.substring(0, 16);
        String rank = rankOf(player);
        String[] lines = {
            "&8&m--------------------",
            "&d&l✦ THE WORLD SMP ✦",
            "&7Jogador: &f" + player.getName(),
            "&7Rank: " + rank,
            "&7Saldo: &a$" + money.format(plugin.getBalance(player)),
            "&8&m--------------------",
            "&7Online: &b" + Bukkit.getOnlinePlayers().size(),
            "&7Mundo: &f" + world,
            "&7Modo: &dSurvival",
            "&8• &7Sua aventura começa aqui"
        };

        for (int i = 0; i < lines.length; i++) {
            Team team = board.getTeam("line" + i);
            if (team == null) team = board.registerNewTeam("line" + i);
            if (!team.hasEntry(entries[i])) team.addEntry(entries[i]);
            team.setPrefix(color(lines[i]));
        }
    }

    private void updateOverheadTags(Scoreboard board) {
        for (Player target : Bukkit.getOnlinePlayers()) {
            String teamName = "tw" + target.getUniqueId().toString().replace("-", "").substring(0, 14);
            Team team = board.getTeam(teamName);
            if (team == null) team = board.registerNewTeam(teamName);
            team.setPrefix(rankTag(target));
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
            if (!team.hasEntry(target.getName())) team.addEntry(target.getName());
        }
    }

    private String rankTag(Player player) {
        String rank = plugin.getEconomyMarketKits() == null ? "" : plugin.getEconomyMarketKits().storedRank(player);
        if (player.getName().equalsIgnoreCase("Cirilo01") || player.hasPermission("ciriland.rank.dono")
            || player.hasPermission("ciriland.kit.dono")) return color("&d&l[DONO] &r");
        if (player.hasPermission("ciriland.admin") || player.hasPermission("ciriland.rank.admin") || player.isOp())
            return color("&c&l[ADMIN] &r");
        if (rank.equals("supervip") || player.hasPermission("ciriland.rank.supervip"))
            return color("&6&l[SUPERVIP] &r");
        if (rank.equals("vip") || player.hasPermission("ciriland.rank.vip"))
            return color("&e&l[VIP] &r");
        if (player.hasPermission("ciriland.rank.mvp")) return color("&b&l[MVP] &r");
        return color("&7[Membro] &r");
    }

    private String rankOf(Player player) {
        if (player.hasPermission("ciriland.rank.dono")) return "&dDono";
        if (player.hasPermission("ciriland.rank.admin") || player.hasPermission("ciriland.admin")) return "&cAdmin";
        if (player.hasPermission("ciriland.rank.mvp")) return "&bMVP";
        if ((plugin.getEconomyMarketKits() != null && plugin.getEconomyMarketKits().storedRank(player).equals("supervip"))
            || player.hasPermission("ciriland.rank.supervip")) return "&6SuperVIP";
        if ((plugin.getEconomyMarketKits() != null && plugin.getEconomyMarketKits().storedRank(player).equals("vip"))
            || player.hasPermission("ciriland.rank.vip")) return "&eVIP";
        return "&7Membro";
    }

    private Scoreboard createBoard() {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective("theworld", "dummy", color("&d&l✦ THE WORLD ✦"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());
        for (int i = 0; i < entries.length; i++) objective.getScore(entries[i]).setScore(entries.length - i);
        return board;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        boards.remove(event.getPlayer().getUniqueId());
    }

    private String color(String value) {
        return ChatColor.translateAlternateColorCodes('&', value);
    }
}
