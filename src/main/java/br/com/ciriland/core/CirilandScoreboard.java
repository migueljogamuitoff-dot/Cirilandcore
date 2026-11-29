package br.com.ciriland.core;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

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
    private final String[] entries = new String[6];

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

        String world = player.getWorld().getName();
        if (world.length() > 14) world = world.substring(0, 14);
        String[] lines = {
            "&8&m----------------",
            "&fJogador: &d" + player.getName(),
            "&fMoedas: &a" + money.format(plugin.getBalance(player)),
            "&fOnline: &b" + Bukkit.getOnlinePlayers().size(),
            "&fMundo: &e" + world,
            "&5&lCIRILAND SMP"
        };

        for (int i = 0; i < lines.length; i++) {
            Team team = board.getTeam("line" + i);
            if (team == null) team = board.registerNewTeam("line" + i);
            if (!team.hasEntry(entries[i])) team.addEntry(entries[i]);
            team.setPrefix(color(lines[i]));
        }
    }

    private Scoreboard createBoard() {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective("ciriland", "dummy", color("&5&lCIRILAND"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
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
