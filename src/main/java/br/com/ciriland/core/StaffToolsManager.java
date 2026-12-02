package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;

public final class StaffToolsManager implements Listener {
    private final CirilandCore plugin;
    private final Map<UUID, Map<Location, BlockData>> fakeBlocks = new HashMap<>();
    private final Set<UUID> xrayEnabled = new HashSet<>();
    private final Map<UUID, Long> reportCooldown = new HashMap<>();
    private final Map<UUID, MiningWindow> mining = new HashMap<>();
    private final File reportsFile;
    private final YamlConfiguration reports;
    private int nextReportId;

    private static final Set<Material> ORES = Set.of(
        Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE, Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
        Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
        Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE, Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
        Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
        Material.NETHER_GOLD_ORE, Material.NETHER_QUARTZ_ORE, Material.ANCIENT_DEBRIS
    );
    private static final Set<Material> RARE_ORES = Set.of(
        Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE,
        Material.DEEPSLATE_EMERALD_ORE, Material.ANCIENT_DEBRIS
    );

    private static final class MiningWindow {
        long start = System.currentTimeMillis();
        int rareHiddenOres;
    }

    public StaffToolsManager(CirilandCore plugin) {
        this.plugin = plugin;
        reportsFile = new File(plugin.getDataFolder(), "reports.yml");
        reports = YamlConfiguration.loadConfiguration(reportsFile);
        nextReportId = reports.getKeys(false).stream().mapToInt(s -> {
            try { return Integer.parseInt(s); } catch (Exception ex) { return 0; }
        }).max().orElse(0) + 1;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickXray, 10L, 10L);
    }

    public boolean command(Player player, String name, String[] args) {
        if (name.equals("x-ray") || name.equals("xray")) {
            if (!isAuthorized(player)) {
                player.sendMessage(prefix() + color("&cSomente Dono/Admin, Mod e Ajudante podem usar o X-ray de fiscalização."));
                return true;
            }
            if (!xrayEnabled.remove(player.getUniqueId())) {
                xrayEnabled.add(player.getUniqueId());
                player.sendMessage(prefix() + color("&aX-ray de fiscalização &lATIVADO&a. Minérios ocultos serão revelados apenas para você."));
            } else {
                restore(player);
                player.sendMessage(prefix() + color("&cX-ray de fiscalização desativado."));
            }
            return true;
        }
        if (name.equals("report")) {
            submitReport(player, args);
            return true;
        }
        if (name.equals("reports")) {
            showReports(player);
            return true;
        }
        return false;
    }

    private boolean isAuthorized(Player player) {
        return player.getName().equalsIgnoreCase("Cirilo01")
            || player.getName().equalsIgnoreCase("DreamPvP3617")
            || player.getName().equalsIgnoreCase("Maedocirilo01")
            || player.hasPermission("ciriland.admin") || player.isOp()
            || plugin.getProgressionManager().isStaff(player);
    }

    private void tickXray() {
        for (UUID id : new HashSet<>(xrayEnabled)) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline() || !isAuthorized(player)) {
                if (player != null) restore(player);
                xrayEnabled.remove(id);
                continue;
            }
            restore(player);
            Location center = player.getLocation();
            if (center.getWorld() == null) continue;
            int radius = 10;
            int minY = Math.max(center.getWorld().getMinHeight(), center.getBlockY() - radius);
            int maxY = Math.min(center.getWorld().getMaxHeight() - 1, center.getBlockY() + radius);
            int revealed = 0;
            for (int x = center.getBlockX() - radius; x <= center.getBlockX() + radius && revealed < 36; x++) {
                for (int y = minY; y <= maxY && revealed < 36; y++) {
                    for (int z = center.getBlockZ() - radius; z <= center.getBlockZ() + radius && revealed < 36; z++) {
                        if (!center.getWorld().isChunkLoaded(x >> 4, z >> 4)) continue;
                        Block ore = center.getWorld().getBlockAt(x, y, z);
                        if (!ORES.contains(ore.getType())) continue;
                        if (ore.getLocation().distanceSquared(center) > radius * radius) continue;
                        revealLine(player, ore.getLocation().add(0.5, 0.5, 0.5));
                        revealed++;
                    }
                }
            }
        }
    }

    private void revealLine(Player player, Location target) {
        Location eye = player.getEyeLocation();
        if (!eye.getWorld().equals(target.getWorld())) return;
        Vector direction = target.toVector().subtract(eye.toVector());
        double distance = direction.length();
        if (distance < 1.0) return;
        direction.normalize();
        Map<Location, BlockData> changed = fakeBlocks.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
        for (double d = 0.5; d < distance - 0.8; d += 0.7) {
            Location point = eye.clone().add(direction.clone().multiply(d));
            Block block = point.getBlock();
            Material type = block.getType();
            if (!type.isOccluding() || ORES.contains(type)) continue;
            Location key = block.getLocation();
            if (changed.containsKey(key)) continue;
            changed.put(key, block.getBlockData().clone());
            player.sendBlockChange(key, Bukkit.createBlockData(Material.AIR));
        }
    }

    private void restore(Player player) {
        Map<Location, BlockData> changed = fakeBlocks.remove(player.getUniqueId());
        if (changed == null) return;
        for (Map.Entry<Location, BlockData> entry : changed.entrySet()) {
            if (entry.getKey().getWorld() != null && entry.getKey().getWorld().isChunkLoaded(
                entry.getKey().getBlockX() >> 4, entry.getKey().getBlockZ() >> 4)) {
                player.sendBlockChange(entry.getKey(), entry.getValue());
            }
        }
    }

    private void submitReport(Player reporter, String[] args) {
        if (args.length < 2) {
            reporter.sendMessage(prefix() + color("&eUse: /report <jogador> <motivo>."));
            return;
        }
        long now = System.currentTimeMillis();
        long last = reportCooldown.getOrDefault(reporter.getUniqueId(), 0L);
        if (now - last < 120000L) {
            reporter.sendMessage(prefix() + color("&cAguarde antes de enviar outro report."));
            return;
        }
        String target = args[0];
        if (target.equalsIgnoreCase(reporter.getName())) {
            reporter.sendMessage(prefix() + color("&cVocê não pode reportar a si mesmo."));
            return;
        }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        if (reason.length() < 4 || reason.length() > 180) {
            reporter.sendMessage(prefix() + color("&cO motivo deve ter entre 4 e 180 caracteres."));
            return;
        }
        int id = nextReportId++;
        String base = String.valueOf(id);
        reports.set(base + ".reporter", reporter.getName());
        reports.set(base + ".target", target);
        reports.set(base + ".reason", reason);
        reports.set(base + ".created", now);
        reports.set(base + ".status", "OPEN");
        try { reports.save(reportsFile); }
        catch (Exception ex) {
            reporter.sendMessage(prefix() + color("&cNão foi possível salvar seu report."));
            plugin.getLogger().severe("Falha ao salvar reports.yml: " + ex.getMessage());
            return;
        }
        reportCooldown.put(reporter.getUniqueId(), now);
        reporter.sendMessage(prefix() + color("&aReport #" + id + " enviado. A equipe irá analisar."));
        String alert = prefix() + color("&c[REPORT #" + id + "] &f" + reporter.getName()
            + " reportou &e" + target + " &7- &f" + reason);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (plugin.getProgressionManager().isStaff(online) || online.hasPermission("ciriland.security.alerts"))
                online.sendMessage(alert);
        }
        plugin.getLogger().info("[REPORT #" + id + "] " + reporter.getName() + " -> " + target + ": " + reason);
    }

    private void showReports(Player player) {
        if (!isAuthorized(player)) {
            player.sendMessage(prefix() + color("&cSomente a equipe pode consultar os reports."));
            return;
        }
        player.sendMessage(prefix() + color("&6&lREPORTS EM ABERTO"));
        int shown = 0;
        for (String id : reports.getKeys(false)) {
            if (!reports.getString(id + ".status", "OPEN").equals("OPEN")) continue;
            player.sendMessage(color("&e#" + id + " &f" + reports.getString(id + ".reporter")
                + " &7-> &c" + reports.getString(id + ".target") + " &8| &f" + reports.getString(id + ".reason")));
            if (++shown >= 15) break;
        }
        if (shown == 0) player.sendMessage(color("&7Nenhum report aberto."));
    }

    @EventHandler(ignoreCancelled = true)
    public void onOreBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (isAuthorized(player)) return;
        Material type = event.getBlock().getType();
        if (!RARE_ORES.contains(type)) return;
        boolean hidden = true;
        for (org.bukkit.block.BlockFace face : org.bukkit.block.BlockFace.values()) {
            if (face.getModY() == 0 && face.getModX() == 0 && face.getModZ() == 0) continue;
            if (event.getBlock().getRelative(face).isPassable()) { hidden = false; break; }
        }
        if (!hidden) return;
        MiningWindow window = mining.computeIfAbsent(player.getUniqueId(), k -> new MiningWindow());
        long now = System.currentTimeMillis();
        if (now - window.start > 180000L) {
            window.start = now;
            window.rareHiddenOres = 0;
        }
        window.rareHiddenOres++;
        if (window.rareHiddenOres == 6 || window.rareHiddenOres == 10) {
            String msg = prefix() + color("&c[Anti-X-ray] &f" + player.getName()
                + " minerou " + window.rareHiddenOres + " minérios raros sem exposição natural em até 3 minutos. Revisar manualmente.");
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (plugin.getProgressionManager().isStaff(online) || online.hasPermission("ciriland.security.alerts"))
                    online.sendMessage(msg);
            }
            plugin.getLogger().warning("[Anti-Xray] Suspeita para " + player.getName()
                + ": " + window.rareHiddenOres + " minérios raros ocultos em 3 minutos.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        xrayEnabled.remove(id);
        restore(event.getPlayer());
        reportCooldown.remove(id);
        mining.remove(id);
    }

    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) restore(player);
        xrayEnabled.clear();
    }

    private String prefix() {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }
    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
