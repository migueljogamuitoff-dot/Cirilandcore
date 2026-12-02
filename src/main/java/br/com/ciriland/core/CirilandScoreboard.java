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
    private final String[] entries = new String[11];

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

        org.bukkit.World.Environment environment = player.getWorld().getEnvironment();
        String worldLabel;
        String worldColor;
        switch (environment) {
            case NETHER -> { worldLabel = "NETHER"; worldColor = "&c"; }
            case THE_END -> { worldLabel = "END"; worldColor = "&5"; }
            default -> { worldLabel = "WORLD"; worldColor = "&a"; }
        }
        String rank = rankOf(player);
        int level = plugin.getProgressionManager() == null ? 1 : plugin.getProgressionManager().getOverallLevel(player);
        long xpNow = plugin.getProgressionManager() == null ? 0 : plugin.getProgressionManager().getOverallXpIntoLevel(player);
        long xpNext = plugin.getProgressionManager() == null ? 100 : plugin.getProgressionManager().getOverallXpForNextLevel(player);
        String[] lines = {
            "&d&l✦ THE WORLD SMP ✦",
            "&b☻ &7" + player.getName(),
            "&6♛ &7Rank: " + rank,
            "&e✦ &7Nível: &a" + level + " &8| &f" + xpNow + "/" + xpNext + " XP",
            "&a$ &7Saldo: &f" + money.format(plugin.getBalance(player)),
            "&b● &7Online: &f" + Bukkit.getOnlinePlayers().size(),
            "&d⌂ &7Mundo: " + worldColor + worldLabel,
            "&8&m----------------",
            "&e⚔ &7Aventure &8• &dEvolua",
            "&7Sobreviva &8• &eEvolua",
            "&8&m----------------"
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
            String prefix = plugin.getProgressionManager() == null
                ? color("&7[Membro] ") : plugin.getProgressionManager().getNameplatePrefix(target);
            String suffix = plugin.getProgressionManager() == null
                ? color(" &8| &e" + target.getPing() + "ms")
                : plugin.getProgressionManager().getNameplateSuffix(target);
            team.setPrefix(prefix);
            team.setSuffix(suffix);
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
            if (!team.hasEntry(target.getName())) team.addEntry(target.getName());
        }
    }

    private String rankOf(Player player) {
        if (player.getName().equalsIgnoreCase("Maedocirilo01")) return "&dMãe do Cirilo01 &c/ Admin";
        if (player.getName().equalsIgnoreCase("Cirilo01")) return "&dDono &c/ Admin";
        if (player.hasPermission("ciriland.rank.dono")
            && (player.hasPermission("ciriland.rank.admin") || player.hasPermission("ciriland.admin")))
            return "&dDono &c/ Admin";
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
        Objective health = board.registerNewObjective("twhealth", "health", color("&c❤"));
        health.setDisplaySlot(DisplaySlot.BELOW_NAME);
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
