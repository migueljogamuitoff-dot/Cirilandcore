package br.com.ciriland.core;

import java.util.Collection;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

public final class ServerMaintenanceManager implements Listener {
    private final CirilandCore plugin;
    private BukkitTask cleanupTask;

    public ServerMaintenanceManager(CirilandCore plugin) {
        this.plugin = plugin;
        cleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::startCleanupCountdown,
            20L * 60L * 60L, 20L * 60L * 60L);
        for (Player player : Bukkit.getOnlinePlayers()) applyStaffFlight(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> applyStaffFlight(event.getPlayer()));
    }

    private void applyStaffFlight(Player player) {
        boolean staff = plugin.getProgressionManager() != null
            && plugin.getProgressionManager().isStaff(player);
        if (staff) {
            player.setAllowFlight(true);
        } else if (!player.isOp() && !player.hasPermission("ciriland.admin")
            && player.getGameMode() != org.bukkit.GameMode.CREATIVE
            && player.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
    }

    private void startCleanupCountdown() {
        final int[] seconds = {60};
        Bukkit.broadcastMessage(prefix() + color("&eLimpeza automática: todos os itens dropados serão removidos em &f60 segundos&e."));
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int left = --seconds[0];
            if (left == 30 || left == 15 || left == 10 || left <= 9) {
                Bukkit.broadcastMessage(prefix() + color("&eLimpeza de itens em &f" + left + " &esegundos."));
            }
            if (left <= 0) {
                int removed = 0;
                for (org.bukkit.World world : Bukkit.getWorlds()) {
                    Collection<Item> drops = world.getEntitiesByClass(Item.class);
                    removed += drops.size();
                    for (Entity item : drops) item.remove();
                }
                Bukkit.broadcastMessage(prefix() + color("&aLimpeza concluída! &f" + removed + " &aitens removidos do chão."));
                task.cancel();
            }
        }, 20L, 20L);
    }

    public void shutdown() {
        if (cleanupTask != null) cleanupTask.cancel();
    }

    private String prefix() {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
