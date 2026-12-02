package br.com.ciriland.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

public final class PvpRegionManager implements Listener {
    private static final String TITLE = color("&8✦ &5THE WORLD SMP &8- &cConfigurar PvP");
    private final CirilandCore plugin;
    private final NamespacedKey actionKey;
    private final Map<UUID, Setup> setups = new HashMap<>();

    private static final class Setup {
        private final boolean enabled;
        private Location first;
        private Location second;
        private int awaiting;
        private Setup(boolean enabled) { this.enabled = enabled; }
    }

    private record Region(String id, boolean enabled, long createdAt) { }

    public PvpRegionManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, "pvp_region_action");
    }

    public boolean command(Player player, String[] args) {
        if (args.length != 1 || !(args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("off"))) {
            player.sendMessage(prefix() + color("&eUse: &f/pvp on &7ou &f/pvp off"));
            return true;
        }
        ProgressionManager progression = plugin.getProgressionManager();
        if (progression == null || !progression.canManagePvp(player)) {
            player.sendMessage(prefix() + color("&cSomente dono/admin e a equipe autorizada podem configurar regiões PvP."));
            return true;
        }
        if (isContentCreatorOnly(player) && args[0].equalsIgnoreCase("off")) {
            player.sendMessage(prefix() + color("&cContent Creator pode abrir arenas de evento com PvP ligado. Para desligar uma área, peça a um membro da equipe."));
            return true;
        }
        Setup setup = new Setup(args[0].equalsIgnoreCase("on"));
        setups.put(player.getUniqueId(), setup);
        openMenu(player, setup);
        return true;
    }

    private void openMenu(Player player, Setup setup) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE);
        inv.setItem(4, item(Material.IRON_SWORD, setup.enabled ? "&c&lCRIAR ÁREA COM PVP" : "&a&lCRIAR ÁREA SEM PVP",
            "&7Marque dois cantos para delimitar a região.",
            setup.enabled ? "&7O combate entre jogadores será permitido." : "&7O combate entre jogadores será bloqueado.",
            "&8O restante do servidor mantém as regras atuais.", "HEADER"));
        inv.setItem(11, item(Material.RED_CONCRETE, "&e&lMARCAR PONTO 1",
            setup.first == null ? "&7Ainda não selecionado" : "&aSelecionado: " + coords(setup.first),
            "&7Clique e depois toque em um bloco no mapa.", "POS1"));
        inv.setItem(15, item(Material.BLUE_CONCRETE, "&e&lMARCAR PONTO 2",
            setup.second == null ? "&7Ainda não selecionado" : "&aSelecionado: " + coords(setup.second),
            "&7Clique e depois toque em outro bloco.", "POS2"));
        boolean ready = setup.first != null && setup.second != null;
        inv.setItem(22, item(ready ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
            "&a&lCONFIRMAR REGIÃO",
            ready ? "&7Salvar esta área." : "&cMarque os dois pontos primeiro.", "SAVE"));
        inv.setItem(26, item(Material.BARRIER, "&cCancelar", "&7Fechar sem salvar.", "CANCEL"));
        player.openInventory(inv);
    }

    private ItemStack item(Material material, String name, String... loreAndAction) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(color(name));
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (int i = 0; i < loreAndAction.length - 1; i++) lines.add(color(loreAndAction[i]));
        meta.setLore(lines);
        String action = loreAndAction.length == 0 ? "" : loreAndAction[loreAndAction.length - 1];
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !event.getView().getTitle().equals(TITLE)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if (action == null) return;
        Setup setup = setups.get(player.getUniqueId());
        if (setup == null) { player.closeInventory(); return; }
        switch (action) {
            case "POS1" -> beginSelection(player, setup, 1);
            case "POS2" -> beginSelection(player, setup, 2);
            case "SAVE" -> saveRegion(player, setup);
            case "CANCEL" -> {
                setups.remove(player.getUniqueId());
                player.closeInventory();
                player.sendMessage(prefix() + color("&7Configuração de PvP cancelada."));
            }
            default -> { }
        }
    }

    private boolean isContentCreatorOnly(Player player) {
        ProgressionManager progression = plugin.getProgressionManager();
        if (progression == null || !progression.hasStaffTag(player, "CONTENT_CREATOR")) return false;
        return !progression.isServerOwner(player) && !player.hasPermission("ciriland.admin")
            && !player.hasPermission("ciriland.rank.admin") && !player.isOp()
            && !progression.hasStaffTag(player, "MOD") && !progression.hasStaffTag(player, "AJUDANTE")
            && !progression.hasStaffTag(player, "PROMOTOR");
    }

    private int aBlockX(Location location) { return location.getBlockX(); }
    private int aBlockY(Location location) { return location.getBlockY(); }
    private int aBlockZ(Location location) { return location.getBlockZ(); }

    private void beginSelection(Player player, Setup setup, int point) {
        setup.awaiting = point;
        player.closeInventory();
        player.sendMessage(prefix() + color("&eToque em um bloco para marcar o ponto " + point + "."));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onSelectBlock(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Setup setup = setups.get(player.getUniqueId());
        if (setup == null || setup.awaiting == 0) return;
        if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        event.setCancelled(true);
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        Location selected = block.getLocation();
        if (setup.awaiting == 1) setup.first = selected;
        else setup.second = selected;
        int selectedPoint = setup.awaiting;
        setup.awaiting = 0;
        player.sendMessage(prefix() + color("&aPonto " + selectedPoint + " marcado em &f" + coords(selected) + "&a."));
        openMenu(player, setup);
    }

    private void saveRegion(Player player, Setup setup) {
        if (setup.first == null || setup.second == null) {
            player.sendMessage(prefix() + color("&cMarque os dois pontos antes de confirmar."));
            return;
        }
        if (setup.first.getWorld() != setup.second.getWorld()) {
            player.sendMessage(prefix() + color("&cOs dois pontos precisam estar no mesmo mundo."));
            return;
        }
        if (isContentCreatorOnly(player)) {
            int width = Math.abs(aBlockX(setup.first) - aBlockX(setup.second));
            int depth = Math.abs(aBlockZ(setup.first) - aBlockZ(setup.second));
            int height = Math.abs(aBlockY(setup.first) - aBlockY(setup.second));
            if (width > 63 || depth > 63 || height > 127) {
                player.sendMessage(prefix() + color("&cPara Content Creator, a arena pode ter no máximo 64x64 blocos e 128 de altura."));
                return;
            }
        }
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String path = "pvp-regions." + id;
        Location a = setup.first, b = setup.second;
        plugin.getConfig().set(path + ".world", a.getWorld().getName());
        plugin.getConfig().set(path + ".x1", Math.min(a.getBlockX(), b.getBlockX()));
        plugin.getConfig().set(path + ".y1", Math.min(a.getBlockY(), b.getBlockY()));
        plugin.getConfig().set(path + ".z1", Math.min(a.getBlockZ(), b.getBlockZ()));
        plugin.getConfig().set(path + ".x2", Math.max(a.getBlockX(), b.getBlockX()));
        plugin.getConfig().set(path + ".y2", Math.max(a.getBlockY(), b.getBlockY()));
        plugin.getConfig().set(path + ".z2", Math.max(a.getBlockZ(), b.getBlockZ()));
        long createdAt = System.currentTimeMillis();
        plugin.getConfig().set(path + ".enabled", setup.enabled);
        plugin.getConfig().set(path + ".created-at", createdAt);
        plugin.getConfig().set(path + ".created-by", player.getName());
        plugin.getConfig().set(path + ".created-by-uuid", player.getUniqueId().toString());
        if (setup.enabled) a.getWorld().setPVP(true);
        plugin.saveConfig();
        plugin.getLogger().info("Região PvP " + id + " criada por " + player.getName()
            + " em " + a.getWorld().getName() + " (" + (setup.enabled ? "ON" : "OFF") + ").");
        setups.remove(player.getUniqueId());
        player.closeInventory();
        player.sendMessage(prefix() + color(setup.enabled
            ? "&aRegião salva! PvP ativado somente dentro da área selecionada."
            : "&aRegião salva! PvP desativado dentro da área selecionada."));
    }

    public boolean controls(Player attacker, Player victim) {
        return regionAt(attacker.getLocation()) != null || regionAt(victim.getLocation()) != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = findPlayer(event.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        Region attackerRegion = regionAt(attacker.getLocation());
        Region victimRegion = regionAt(victim.getLocation());
        if (attackerRegion == null && victimRegion == null) return;
        boolean sameEnabledRegion = attackerRegion != null && victimRegion != null
            && attackerRegion.id().equals(victimRegion.id()) && victimRegion.enabled();
        if (!sameEnabledRegion) event.setCancelled(true);
    }

    private Region regionAt(Location location) {
        if (location == null || location.getWorld() == null) return null;
        ConfigurationSection regions = plugin.getConfig().getConfigurationSection("pvp-regions");
        if (regions == null) return null;
        Region newest = null;
        for (String id : regions.getKeys(false)) {
            String base = "pvp-regions." + id;
            if (!location.getWorld().getName().equalsIgnoreCase(plugin.getConfig().getString(base + ".world", ""))) continue;
            int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
            if (x >= plugin.getConfig().getInt(base + ".x1") && x <= plugin.getConfig().getInt(base + ".x2")
                && y >= plugin.getConfig().getInt(base + ".y1") && y <= plugin.getConfig().getInt(base + ".y2")
                && z >= plugin.getConfig().getInt(base + ".z1") && z <= plugin.getConfig().getInt(base + ".z2")) {
                long createdAt = plugin.getConfig().getLong(base + ".created-at", 0L);
                if (newest == null || createdAt >= newest.createdAt())
                    newest = new Region(id, plugin.getConfig().getBoolean(base + ".enabled", false), createdAt);
            }
        }
        return newest;
    }

    private Player findPlayer(Entity entity) {
        if (entity instanceof Player player) return player;
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Player player) return player;
        return null;
    }

    private String coords(Location location) {
        return location.getWorld().getName() + " " + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
    }

    private String prefix() {
        return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private static String color(String value) {
        return ChatColor.translateAlternateColorCodes('&', value == null ? "" : value);
    }
}
