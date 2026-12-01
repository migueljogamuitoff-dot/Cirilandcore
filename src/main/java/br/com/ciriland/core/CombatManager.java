package br.com.ciriland.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

public final class CombatManager implements Listener {
    private static final long COMBAT_TIME_MS = 15_000L;
    private final CirilandCore plugin;
    private final Map<UUID, Long> taggedUntil = new HashMap<>();
    private final Set<UUID> combatLogout = new HashSet<>();
    private final BukkitTask ticker;

    public CombatManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public boolean isInCombat(Player player) {
        if (player == null) return false;
        long until = taggedUntil.getOrDefault(player.getUniqueId(), 0L);
        if (until <= System.currentTimeMillis()) {
            taggedUntil.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    private long remainingSeconds(Player player) {
        return Math.max(0L, (taggedUntil.getOrDefault(player.getUniqueId(), 0L)
            - System.currentTimeMillis() + 999L) / 1000L);
    }

    private boolean bypass(Player player) {
        return player.hasPermission("ciriland.combat.bypass");
    }

    private String prefix() {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private void tag(Player player) {
        if (player == null || bypass(player)) return;
        boolean newlyTagged = !isInCombat(player);
        taggedUntil.put(player.getUniqueId(), System.currentTimeMillis() + COMBAT_TIME_MS);
        if (newlyTagged) {
            player.sendMessage(prefix() + ChatColor.RED + "Você entrou em combate! Não fuja por 15 segundos após o último golpe.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerFight(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Entity source = event.getDamager();
        Player attacker = source instanceof Player player ? player
            : source instanceof Projectile projectile && projectile.getShooter() instanceof Player player ? player : null;
        if (attacker == null || attacker.equals(victim)) return;
        if (!attacker.getWorld().equals(victim.getWorld())) return;
        tag(attacker);
        tag(victim);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void blockCombatTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (!isInCombat(player) || bypass(player)) return;
        event.setCancelled(true);
        player.sendMessage(prefix() + ChatColor.RED + "Teleporte bloqueado: você está em combate por mais "
            + remainingSeconds(player) + "s.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void blockCombatCommands(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!isInCombat(player) || bypass(player)) return;
        String message = event.getMessage().toLowerCase(java.util.Locale.ROOT).trim();
        String root = message.startsWith("/") ? message.substring(1).split("\\s+", 2)[0] : message;
        int namespace = root.indexOf(':');
        if (namespace >= 0) root = root.substring(namespace + 1);
        Set<String> blocked = Set.of("rtp", "spawn", "netherlobby", "endlobby", "tpa", "tpahere",
            "tpaccept", "tpdeny", "tp", "teleport", "home", "homes", "warp", "back",
            "terreno", "terrenos", "sethome", "delhome");
        if (!blocked.contains(root)) return;
        event.setCancelled(true);
        player.sendMessage(prefix() + ChatColor.RED + "Comando bloqueado durante o combate. Aguarde "
            + remainingSeconds(player) + "s sem receber golpes.");
    }

    private void tick() {
        long now = System.currentTimeMillis();
        taggedUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!isInCombat(player)) continue;
            player.sendActionBar(ChatColor.RED + "⚔ COMBATE " + ChatColor.GRAY
                + "— " + ChatColor.YELLOW + remainingSeconds(player) + "s");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCombatLogout(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (!isInCombat(player) || bypass(player)) {
            taggedUntil.remove(id);
            return;
        }
        combatLogout.add(id);
        // Solta primeiro todos os itens (incluindo armadura e mão secundária), mesmo
        // que o servidor use a regra keepInventory; depois aplica a morte por logout.
        for (org.bukkit.inventory.ItemStack stack : player.getInventory().getStorageContents()) {
            dropLogoutStack(player, stack);
        }
        for (org.bukkit.inventory.ItemStack stack : player.getInventory().getArmorContents()) {
            dropLogoutStack(player, stack);
        }
        dropLogoutStack(player, player.getInventory().getItemInOffHand());
        player.getInventory().clear();
        player.getInventory().setArmorContents(new org.bukkit.inventory.ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        if (player.getHealth() > 0.0) player.setHealth(0.0);
        taggedUntil.remove(id);
    }

    private void dropLogoutStack(Player player, org.bukkit.inventory.ItemStack stack) {
        if (stack != null && !stack.getType().isAir()) {
            player.getWorld().dropItemNaturally(player.getLocation(), stack.clone());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void forceCombatDrops(PlayerDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        if (!combatLogout.remove(id)) return;
        event.setKeepInventory(false);
        event.getItemsToKeep().clear();
        event.setKeepLevel(false);
        event.setDroppedExp(Math.max(event.getDroppedExp(), 0));
        event.setDeathMessage(null);
    }

    public void shutdown() {
        ticker.cancel();
        taggedUntil.clear();
        combatLogout.clear();
    }
}
