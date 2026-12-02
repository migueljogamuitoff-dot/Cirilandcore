package br.com.ciriland.core;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

public final class ServerMaintenanceManager implements Listener {
    private final CirilandCore plugin;
    private final File repairFile;
    private final YamlConfiguration repairData;
    private final Map<String, RepairRecord> repairs = new LinkedHashMap<>();
    private BukkitTask cleanupTask;
    private BukkitTask saveTask;
    private boolean scanRunning = false;

    private record RepairRecord(String world, int x, int y, int z, String material, String blockData) {}

    public ServerMaintenanceManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.repairFile = new File(plugin.getDataFolder(), "world-repair.yml");
        this.repairData = YamlConfiguration.loadConfiguration(repairFile);
        loadRepairs();

        cleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::startCleanupCountdown,
            20L * 60L * 60L, 20L * 60L * 60L);
        saveTask = Bukkit.getScheduler().runTaskTimer(plugin, this::saveRepairs, 20L * 60L, 20L * 60L);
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

    // Guarda o bloco original antes de o jogador o quebrar. Só atua fora dos terrenos.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNaturalBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isRepairWorld(block.getWorld()) || isInsideClaim(block) || !isNaturalTerrainBlock(block.getType())) return;
        remember(block);
    }

    // Registra folhas naturais antes de desaparecerem por decaimento após a queda dos troncos.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNaturalLeafDecay(BlockFadeEvent event) {
        Block block = event.getBlock();
        if (isRepairWorld(block.getWorld()) && !isInsideClaim(block)
            && block.getType().name().endsWith("_LEAVES")) {
            remember(block);
        }
    }

    // Registra os blocos que creepers e outras explosões vão destruir fora dos terrenos.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        if (!isRepairWorld(event.getLocation().getWorld())) return;
        for (Block block : event.blockList()) {
            if (!isInsideClaim(block) && isNaturalTerrainBlock(block.getType())) remember(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        if (!isRepairWorld(event.getBlock().getWorld())) return;
        for (Block block : event.blockList()) {
            if (!isInsideClaim(block) && isNaturalTerrainBlock(block.getType())) remember(block);
        }
    }

    private boolean isRepairWorld(World world) {
        return world != null && world.getName().equalsIgnoreCase(
            plugin.getConfig().getString("worlds.survival", "world"));
    }

    private boolean isInsideClaim(Block block) {
        return plugin.getClaimsManager() != null
            && plugin.getClaimsManager().isInsideClaim(block.getLocation());
    }

    private boolean isNaturalTerrainBlock(Material material) {
        String name = material.name();
        if (!material.isBlock()) return false;
        // Folhas são blocos não sólidos; precisam ser aceitas explicitamente.
        if (name.endsWith("_LEAVES")) return true;
        if (!material.isSolid()) return false;
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM")
            || name.endsWith("_HYPHAE")
            || name.equals("STONE") || name.equals("DEEPSLATE") || name.equals("GRANITE")
            || name.equals("DIORITE") || name.equals("ANDESITE") || name.equals("TUFF")
            || name.equals("CALCITE") || name.equals("DRIPSTONE_BLOCK") || name.equals("BASALT")
            || name.equals("SMOOTH_BASALT") || name.equals("BLACKSTONE") || name.equals("NETHERRACK")
            || name.equals("END_STONE") || name.equals("DIRT") || name.equals("COARSE_DIRT")
            || name.equals("ROOTED_DIRT") || name.equals("GRASS_BLOCK") || name.equals("PODZOL")
            || name.equals("MYCELIUM") || name.equals("MUD") || name.equals("CLAY")
            || name.equals("SAND") || name.equals("RED_SAND") || name.equals("GRAVEL")
            || name.equals("SANDSTONE") || name.equals("RED_SANDSTONE")
            || name.equals("SNOW_BLOCK") || name.equals("ICE") || name.equals("PACKED_ICE")
            || name.equals("BLUE_ICE") || name.equals("OBSIDIAN")
            || name.endsWith("_ORE") || name.equals("ANCIENT_DEBRIS")
            || name.equals("COAL_BLOCK") || name.equals("RAW_IRON_BLOCK")
            || name.equals("RAW_COPPER_BLOCK") || name.equals("RAW_GOLD_BLOCK");
    }

    private void remember(Block block) {
        String key = block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
        repairs.put(key, new RepairRecord(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(),
            block.getType().name(), block.getBlockData().getAsString()));
    }

    private void loadRepairs() {
        var section = repairData.getConfigurationSection("repairs");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String path = "repairs." + id;
            String world = repairData.getString(path + ".world");
            String material = repairData.getString(path + ".material");
            String blockData = repairData.getString(path + ".block-data");
            if (world == null || material == null || blockData == null) continue;
            RepairRecord record = new RepairRecord(world, repairData.getInt(path + ".x"),
                repairData.getInt(path + ".y"), repairData.getInt(path + ".z"), material, blockData);
            repairs.put(world + ":" + record.x() + ":" + record.y() + ":" + record.z(), record);
        }
    }

    private void saveRepairs() {
        repairData.set("repairs", null);
        for (RepairRecord record : repairs.values()) {
            String id = UUID.nameUUIDFromBytes((record.world() + ":" + record.x() + ":" + record.y() + ":" + record.z())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
            String path = "repairs." + id;
            repairData.set(path + ".world", record.world());
            repairData.set(path + ".x", record.x());
            repairData.set(path + ".y", record.y());
            repairData.set(path + ".z", record.z());
            repairData.set(path + ".material", record.material());
            repairData.set(path + ".block-data", record.blockData());
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            repairData.save(repairFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Não foi possível salvar os reparos do mundo: " + ex.getMessage());
        }
    }

    public boolean startManualScan(CommandSender sender) {
        if(scanRunning)return false;
        scanRunning=true;
        if(sender!=null)sender.sendMessage(prefix()+color("&aVarredura iniciada. O mapa será restaurado em 10 segundos."));
        startFinalCountdown();
        return true;
    }

    private void startCleanupCountdown() {
        if(scanRunning)return;
        scanRunning=true;
        Bukkit.broadcastMessage(prefix() + color("&eVarredura do mundo: itens dropados serão limpos e blocos naturais destruídos fora dos terrenos serão restaurados em &f60 segundos&e."));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Bukkit.broadcastMessage(prefix() + color("&eLimpeza e restauração do mapa em &f30 &esegundos."));
        }, 20L * 30L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Bukkit.broadcastMessage(prefix() + color("&eLimpeza e restauração do mapa em &f15 &esegundos."));
        }, 20L * 45L);
        Bukkit.getScheduler().runTaskLater(plugin, this::startFinalCountdown, 20L * 50L);
    }

    private void startFinalCountdown() {
        final int[] seconds = {10};
        Bukkit.broadcastMessage(prefix() + color("&c&l10"));
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int left = --seconds[0];
            Bukkit.broadcastMessage(prefix() + color(left == 0
                ? "&c&l0 &e— iniciando a varredura e restauração completa!"
                : "&eVarredura do mapa em &c&l" + left + "&e..."));
            if (left <= 0) {
                int removedItems = 0;
                for (World world : Bukkit.getWorlds()) {
                    Collection<Item> drops = world.getEntitiesByClass(Item.class);
                    removedItems += drops.size();
                    for (Entity item : drops) item.remove();
                }
                int restored = restoreBrokenNaturalBlocks();
                saveRepairs();
                Bukkit.broadcastMessage(prefix() + color("&aVarredura concluída! &f" + removedItems
                    + " &aitens removidos e &f" + restored + " &ablocos naturais restaurados fora dos terrenos."));
                task.cancel();
                scanRunning=false;
            }
        }, 20L, 20L);
    }

    private int restoreBrokenNaturalBlocks() {
        int restored = 0;
        var iterator = repairs.entrySet().iterator();
        while (iterator.hasNext()) {
            RepairRecord record = iterator.next().getValue();
            World world = Bukkit.getWorld(record.world());
            if (world == null || !world.isChunkLoaded(record.x() >> 4, record.z() >> 4)) continue;
            Block block = world.getBlockAt(record.x(), record.y(), record.z());

            // Nunca sobrescreve algo que alguém construiu depois da destruição.
            if (!block.getType().isAir() || isInsideClaim(block)) {
                iterator.remove();
                continue;
            }
            try {
                Material material = Material.valueOf(record.material());
                block.setType(material, false);
                block.setBlockData(Bukkit.createBlockData(record.blockData()), false);
                restored++;
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Bloco ignorado durante reparo: " + record.material());
            }
            iterator.remove();
        }
        return restored;
    }

    public void shutdown() {
        if (cleanupTask != null) cleanupTask.cancel();
        if (saveTask != null) saveTask.cancel();
        saveRepairs();
    }

    private String prefix() {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
