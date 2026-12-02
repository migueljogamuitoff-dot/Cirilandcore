package br.com.ciriland.core;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class SecurityListener implements Listener {
    private final CirilandCore plugin;
    private final Map<UUID, Long> lastMove = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> speedViolations = new ConcurrentHashMap<>();

    public SecurityListener(CirilandCore plugin) {
        this.plugin = plugin;
    }

    private boolean bypass(Player player) {
        return player.hasPermission("ciriland.security.bypass")
            || (plugin.getProgressionManager() != null && plugin.getProgressionManager().isStaff(player));
    }

    private boolean dupeBypass(Player player) {
        return player.hasPermission("ciriland.security.bypass");
    }

    private String prefix() {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private void alert(Player player, String reason) {
        String message = prefix() + ChatColor.RED + "[Segurança] " + player.getName()
            + " suspeita de " + reason + ".";
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.hasPermission("ciriland.security.alerts")) online.sendMessage(message);
        }
        plugin.getLogger().warning("[Segurança] " + player.getName() + " suspeita de " + reason);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) return;
        Player player = event.getPlayer();
        if (bypass(player) || player.isInsideVehicle() || player.isGliding()
            || player.isFlying() || player.getAllowFlight() || player.isSwimming()) {
            lastMove.remove(player.getUniqueId());
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() == null || !from.getWorld().equals(to.getWorld())) return;

        long now = System.nanoTime();
        UUID id = player.getUniqueId();
        Long previous = lastMove.put(id, now);
        if (previous == null) return;

        double seconds = (now - previous) / 1_000_000_000.0;
        if (seconds < 0.08 || seconds > 1.5) return;

        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double speed = Math.sqrt(dx * dx + dz * dz) / seconds;

        double limit = plugin.getConfig().getDouble("security.max-horizontal-speed", 16.0);
        PotionEffect effect = player.getPotionEffect(PotionEffectType.SPEED);
        if (effect != null) limit *= 1.0 + (0.20 * (effect.getAmplifier() + 1));

        if (speed > limit) {
            event.setTo(from);
            int violations = speedViolations.merge(id, 1, Integer::sum);
            if (violations == 1 || violations % 3 == 0) alert(player, "velocidade anormal (" + String.format(java.util.Locale.US, "%.1f", speed) + " blocos/s)");
            if (violations >= plugin.getConfig().getInt("security.speed-alert-threshold", 6)) {
                player.sendMessage(prefix() + ChatColor.RED + "Movimento bloqueado pelo anti-cheat. Se foi lag, aguarde um instante.");
                speedViolations.put(id, 0);
            }
        } else if (speedViolations.getOrDefault(id, 0) > 0) {
            speedViolations.computeIfPresent(id, (key, value) -> Math.max(0, value - 1));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onReach(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || bypass(player)) return;
        if (!(event.getEntity() instanceof org.bukkit.entity.LivingEntity target)) return;
        if (!player.getWorld().equals(target.getWorld())) return;
        double maxReach = plugin.getConfig().getDouble("security.max-hit-reach", 6.2);
        if (player.getEyeLocation().distanceSquared(target.getLocation().add(0, target.getHeight() * 0.5, 0)) > maxReach * maxReach) {
            event.setCancelled(true);
            alert(player, "alcance de ataque acima do limite");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCreative(InventoryCreativeEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || dupeBypass(player)) return;
        ItemStack item = event.getCursor();
        if (item != null && !item.getType().isAir()) {
            event.setCancelled(true);
            alert(player, "tentativa de criação de item no inventário criativo");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || bypass(player)) return;
        if (invalidStack(event.getCurrentItem()) || invalidStack(event.getCursor())) {
            event.setCancelled(true);
            alert(player, "stack de item com quantidade inválida");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || bypass(player)) return;
        for (ItemStack item : event.getNewItems().values()) {
            if (invalidStack(item)) {
                event.setCancelled(true);
                alert(player, "tentativa de inserir stack inválido");
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || dupeBypass(player)) return;
        if (invalidStack(event.getItem().getItemStack())) {
            event.setCancelled(true);
            alert(player, "tentativa de pegar item com stack inválido");
        }
    }

    private boolean invalidStack(ItemStack item) {
        return item != null && !item.getType().isAir() && item.getAmount() > item.getMaxStackSize();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        lastMove.remove(id);
        speedViolations.remove(id);
    }
}
