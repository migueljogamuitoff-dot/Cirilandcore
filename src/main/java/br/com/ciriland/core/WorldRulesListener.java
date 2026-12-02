package br.com.ciriland.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public final class WorldRulesListener implements Listener {
    private final CirilandCore plugin;

    public WorldRulesListener(CirilandCore plugin) {
        this.plugin = plugin;
    }

    private String key(World world) {
        String name = world.getName();
        for (String id : new String[]{"main-lobby", "nether-lobby", "end-lobby", "survival", "nether", "end"}) {
            if (name.equalsIgnoreCase(plugin.getConfig().getString("worlds." + id, ""))) {
                return id;
            }
        }
        return null;
    }

    private boolean rule(World world, String rule, boolean fallback) {
        String id = key(world);
        return id == null ? fallback : plugin.getConfig().getBoolean("world-rules." + id + "." + rule, fallback);
    }

    private boolean protectedLobby(World world) {
        String id = key(world);
        return id != null && (id.equals("main-lobby") || id.equals("nether-lobby") || id.equals("end-lobby"))
            && !rule(world, "build", false);
    }

    private void deny(Player player) {
        player.sendMessage(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] ")
            .replace('&', '§') + "§cEsta ação está bloqueada neste mundo.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (protectedLobby(event.getBlock().getWorld())) {
            event.setCancelled(true);
            deny(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (protectedLobby(event.getBlock().getWorld())) {
            event.setCancelled(true);
            deny(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (protectedLobby(event.getBlock().getWorld())) {
            event.setCancelled(true);
            deny(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (protectedLobby(event.getBlock().getWorld())) {
            event.setCancelled(true);
            deny(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null || !protectedLobby(event.getClickedBlock().getWorld())) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block.getState() instanceof org.bukkit.block.Container
            || block.getType().name().contains("DOOR")
            || block.getType().name().contains("TRAPDOOR")
            || block.getType().name().contains("GATE")
            || block.getType().name().contains("BUTTON")
            || block.getType().name().contains("LEVER")) {
            event.setCancelled(true);
            deny(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        // Libera somente o local exato de spawn solicitado pelo SpawnerManager.
        // Assim, spawners continuam funcionando mesmo quando mobs naturais estão desativados.
        SpawnerManager spawnerManager = plugin.getSpawnerManager();
        if (spawnerManager != null && spawnerManager.isPendingSpawnerSpawn(event.getLocation())) {
            return;
        }
        if (!rule(event.getLocation().getWorld(), "mobs", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player attacker = findPlayer(event.getDamager());
        if (attacker == null) {
            return;
        }
        if (plugin.getPvpRegionManager() != null
            && plugin.getPvpRegionManager().controls(attacker, (Player) event.getEntity())) return;
        String worldId = key(event.getEntity().getWorld());
        // O Survival principal usa PvP ativo quando o modo de combate está habilitado,
        // inclusive em servidores que ainda possuem config.yml antigo com pvp: false.
        if ("survival".equals(worldId) && plugin.getConfig().getBoolean("combat.enabled", true)) return;
        if (!rule(event.getEntity().getWorld(), "pvp", true)) {
            event.setCancelled(true);
        }
    }

    private Player findPlayer(Entity entity) {
        if (entity instanceof Player player) {
            return player;
        }
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        if (protectedLobby(event.getLocation().getWorld())) {
            event.blockList().clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        if (protectedLobby(event.getBlock().getWorld())) {
            event.blockList().clear();
        }
    }
}
