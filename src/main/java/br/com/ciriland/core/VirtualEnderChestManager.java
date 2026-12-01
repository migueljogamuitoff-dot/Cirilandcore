package br.com.ciriland.core;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class VirtualEnderChestManager implements Listener {
    private static final String TITLE = color("&8✦ &5THE WORLD SMP &8- &dEnder Chest");
    private final CirilandCore plugin;
    private final File folder;
    private final Map<UUID, EnderPageHolder> opened = new HashMap<>();

    public VirtualEnderChestManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "enderchests");
        if (!folder.exists()) folder.mkdirs();
    }

    public boolean command(Player player, String[] args) {
        int capacity = pageCapacity(player);
        if (capacity <= 0) {
            player.sendMessage(prefix() + color("&cO Ender Chest virtual é exclusivo de VIP, SuperVIP, Admin e Dono."));
            return true;
        }
        int page = 0;
        if (args.length > 0) {
            try { page = Integer.parseInt(args[0]) - 1; }
            catch (NumberFormatException ex) {
                player.sendMessage(prefix() + color("&cUse /enderchest [página]."));
                return true;
            }
        }
        openPage(player, page);
        return true;
    }

    private int pageCapacity(Player player) {
        if (player.hasPermission("ciriland.admin") || player.hasPermission("ciriland.rank.admin")
            || player.hasPermission("ciriland.rank.dono")
            || player.hasPermission("theworld.enderchest.infinite")) return 100000;
        if (player.hasPermission("ciriland.rank.supervip")
            || player.hasPermission("theworld.enderchest.supervip")) return 50;
        if (player.hasPermission("ciriland.rank.vip")
            || player.hasPermission("theworld.enderchest.vip")) return 10;
        return 0;
    }

    private void openPage(Player player, int requestedPage) {
        int capacity = pageCapacity(player);
        if (capacity <= 0) {
            player.sendMessage(prefix() + color("&cVocê não tem acesso a este armazenamento."));
            return;
        }
        int page = Math.max(0, Math.min(requestedPage, capacity - 1));
        EnderPageHolder holder = new EnderPageHolder(player.getUniqueId(), page);
        Inventory inv = Bukkit.createInventory(holder, 36, TITLE);
        holder.setInventory(inv);

        YamlConfiguration storage = loadPage(player.getUniqueId(), page);
        String base = "pages." + page + ".slots.";
        for (int slot = 0; slot < 27; slot++) {
            ItemStack item = storage.getItemStack(base + slot);
            if (item != null && !item.getType().isAir()) inv.setItem(slot, item);
        }

        ItemStack filler = icon(Material.PURPLE_STAINED_GLASS_PANE, " ", java.util.List.of());
        for (int slot = 27; slot < 36; slot++) inv.setItem(slot, filler);
        if (page > 0) inv.setItem(27, icon(Material.ARROW, "&ePágina anterior",
            java.util.List.of("&7Voltar para a página " + page)));
        int occupied = 0;
        for (int slot = 0; slot < 27; slot++) {
            ItemStack stored = inv.getItem(slot);
            if (stored != null && !stored.getType().isAir()) occupied++;
        }
        inv.setItem(31, icon(Material.BOOK, "&d&lARMAZENAMENTO",
            java.util.List.of("&7Página: &f" + (page + 1) + "&7/&f" + capacity,
                "&7Espaços usados nesta página: &f" + occupied + "&7/27",
                "&7" + progressBar(occupied, 27),
                "&7Capacidade total: &f" + formatCapacity(capacity),
                "&8Os itens são salvos automaticamente.")));
        inv.setItem(33, icon(Material.BARRIER, "&cFechar", java.util.List.of("&7Fechar o Ender Chest")));
        if (page + 1 < capacity) inv.setItem(35, icon(Material.ARROW, "&ePróxima página",
            java.util.List.of("&7Ir para a página " + (page + 2))));

        opened.put(player.getUniqueId(), holder);
        player.openInventory(inv);
    }

    private String formatCapacity(int pages) {
        long slots = (long) pages * 27L;
        if (pages >= 100000) return "2.700.000 espaços";
        return String.format(java.util.Locale.US, "%,d espaços", slots);
    }

    private String progressBar(int value, int max) {
        int filled = Math.max(0, Math.min(10, (int)Math.round(value * 10.0 / Math.max(1, max))));
        StringBuilder bar = new StringBuilder("&a");
        for (int i = 0; i < filled; i++) bar.append("■");
        bar.append("&7");
        for (int i = filled; i < 10; i++) bar.append("□");
        return bar.toString();
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof EnderPageHolder holder)) return;
        if (!holder.owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        int raw = event.getRawSlot();
        if (event.isShiftClick()) {
            event.setCancelled(true);
            return;
        }
        if (raw >= top.getSize()) return;
        if (raw >= 27) {
            event.setCancelled(true);
            if (raw == 27 && holder.page > 0) {
                savePage(holder);
                openPage(player, holder.page - 1);
            } else if (raw == 35) {
                savePage(holder);
                openPage(player, holder.page + 1);
            } else if (raw == 33) {
                savePage(holder);
                player.closeInventory();
            }
            return;
        }

        // Permite colocar, retirar e trocar itens normalmente nos 27 espaços.
        Bukkit.getScheduler().runTask(plugin, () -> savePage(holder));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof EnderPageHolder holder)) return;
        for (int raw : event.getRawSlots()) {
            if (raw >= 27) {
                event.setCancelled(true);
                return;
            }
        }
        Bukkit.getScheduler().runTask(plugin, () -> savePage(holder));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof EnderPageHolder holder)) return;
        savePage(holder);
        opened.remove(holder.owner, holder);
    }

    public void saveAllOpen() {
        for (EnderPageHolder holder : opened.values()) savePage(holder);
        opened.clear();
    }

    private YamlConfiguration loadPage(UUID owner, int page) {
        File file = fileFor(owner, page);
        return YamlConfiguration.loadConfiguration(file);
    }

    private void savePage(EnderPageHolder holder) {
        if (holder.inventory == null) return;
        File file = fileFor(holder.owner, holder.page);
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        String base = "pages." + holder.page + ".slots.";
        for (int slot = 0; slot < 27; slot++) {
            ItemStack item = holder.inventory.getItem(slot);
            data.set(base + slot, item == null || item.getType().isAir() ? null : item.clone());
        }
        try {
            data.save(file);
        } catch (Exception ex) {
            plugin.getLogger().severe("Falha ao salvar Ender Chest de " + holder.owner + ": " + ex.getMessage());
        }
    }

    private File fileFor(UUID owner, int page) {
        File playerFolder = new File(folder, owner.toString());
        if (!playerFolder.exists()) playerFolder.mkdirs();
        return new File(playerFolder, page + ".yml");
    }

    private ItemStack icon(Material material, String name, java.util.List<String> lore) {
        ItemStack item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setLore(lore.stream().map(VirtualEnderChestManager::color).toList());
        item.setItemMeta(meta);
        return item;
    }

    private String prefix() {
        return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private static final class EnderPageHolder implements InventoryHolder {
        private final UUID owner;
        private final int page;
        private Inventory inventory;

        private EnderPageHolder(UUID owner, int page) {
            this.owner = owner;
            this.page = page;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
