package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class BagManager implements Listener {
    private static final String SHOP_TITLE = color("&8✦ &5THE WORLD SMP &8- &dLoja de Bags");
    private static final String STORAGE_TITLE = color("&8✦ &5THE WORLD SMP &8- &dSua Bag");
    private static final String ACTION_PREFIX = color("&0CIRILAND_BAG_");
    private final CirilandCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey bagKey;
    private final NamespacedKey ownerKey;
    private final Map<UUID, Integer> pageByPlayer = new java.util.HashMap<>();

    private static final int[] CAPACITIES = {1, 5, 10, 15, 20};
    private static final long[] PRICES = {2_000_000L, 22_000_000L, 48_000_000L, 74_000_000L, 100_000_000L};
    private static final int[] SHOP_SLOTS = {10, 12, 14, 16, 22};

    public BagManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bags.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.bagKey = new NamespacedKey(plugin, "player_bag");
        this.ownerKey = new NamespacedKey(plugin, "player_bag_owner");
    }

    public void openShopMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, SHOP_TITLE);
        int current = effectiveCapacity(player);
        int[] caps = CAPACITIES;
        for (int i = 0; i < caps.length; i++) {
            int capacity = caps[i];
            ItemStack item = new ItemStack(capacity >= 15 ? Material.ENDER_CHEST : Material.CHEST);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(color("&e&lBAG &f" + capacity + " BAÚS"));
                List<String> lore = new ArrayList<>();
                lore.add(color("&7Capacidade: &f" + capacity + " baús (&e" + (capacity * 27) + " slots&7)"));
                lore.add(color("&7Preço: &a" + money(PRICES[i]) + " moedas"));
                lore.add(color(current >= capacity ? "&aVocê já possui esta capacidade ou superior." : "&eClique para comprar ou melhorar"));
                lore.add(ACTION_PREFIX + "BUY:" + capacity);
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(SHOP_SLOTS[i], item);
        }
        inv.setItem(4, named(Material.NETHER_STAR, "&d&lSUA BAG", List.of(
            "&7Capacidade atual: &f" + capacityLabel(current),
            "&7VIP: &f50 baús &8| &6SuperVIP: &f50 baús",
            "&7Ajudante, MOD e Dono: &finfinito",
            "&7A Bag coleta automaticamente enquanto estiver no inventário"
        )));
        inv.setItem(26, named(Material.BARRIER, "&cFechar", List.of("&7Fechar a loja")));
        player.openInventory(inv);
    }

    private void buyCapacity(Player player, int capacity) {
        int index = -1;
        for (int i = 0; i < CAPACITIES.length; i++) if (CAPACITIES[i] == capacity) index = i;
        if (index < 0) return;
        int current = effectiveCapacity(player);
        if (current < 0 || current >= capacity) {
            player.sendMessage(prefix() + color("&cSua Bag já tem capacidade igual ou superior."));
            openShopMenu(player);
            return;
        }
        long price = PRICES[index];
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if (economy == null || economy.balance(player.getUniqueId()) < price) {
            player.sendMessage(prefix() + color("&cSaldo insuficiente. Você precisa de &a" + money(price) + "&c."));
            return;
        }
        String base = base(player.getUniqueId());
        int old = data.getInt(base + ".capacity", 0);
        data.set(base + ".capacity", capacity);
        if (!save()) {
            data.set(base + ".capacity", old);
            player.sendMessage(prefix() + color("&cNão foi possível salvar sua Bag. Compra cancelada."));
            return;
        }
        if (!economy.withdrawBalance(player.getUniqueId(), price)) {
            data.set(base + ".capacity", old);
            save();
            player.sendMessage(prefix() + color("&cNão foi possível cobrar o valor. Compra cancelada."));
            return;
        }
        giveBagToken(player);
        player.sendMessage(prefix() + color("&aBag desbloqueada com capacidade de &f" + capacity + " baús&a!"));
        openShopMenu(player);
    }

    /** Entrega o item da Bag para os kits Dono, Ajudante e MOD. */
    public void giveKitBag(Player player) {
        if (player == null) return;
        String role = plugin.getProgressionManager() == null ? "" : plugin.getProgressionManager().staffRole(player);
        boolean owner = plugin.getProgressionManager() != null && plugin.getProgressionManager().isServerOwner(player);
        if (!owner && role.isEmpty()) return;
        grantBagCapacity(player, -1);
    }

    /** Entrega uma Bag com a capacidade liberada pelo kit ou cargo. */
    public void giveRankBag(Player player, int capacity) {
        if (player == null || capacity <= 0) return;
        grantBagCapacity(player, capacity);
    }

    private void grantBagCapacity(Player player, int capacity) {
        String path = base(player.getUniqueId()) + ".capacity";
        int oldCapacity = data.getInt(path, 0);
        int newCapacity = capacity < 0 || oldCapacity < 0 ? -1 : Math.max(oldCapacity, capacity);
        data.set(path, newCapacity);
        if (!save()) {
            data.set(path, oldCapacity);
            plugin.getLogger().warning("Não foi possível salvar a capacidade da Bag de " + player.getName());
            return;
        }
        giveBagToken(player);
    }

    private void giveBagToken(Player player) {
        String issuedPath = base(player.getUniqueId()) + ".bag-token-issued";
        if (hasBagToken(player)) {
            data.set(issuedPath, true);
            save();
            return;
        }
        if (data.getBoolean(issuedPath, false)) return;
        ItemStack bag = new ItemStack(Material.CHEST);
        ItemMeta meta = bag.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&6&lBAG PESSOAL"));
            meta.setLore(List.of(
                color("&7Armazenamento automático pessoal"),
                color("&7Deixe este item no inventário para coletar"),
                color("&eClique direito para abrir"),
                color("&8Vinculada à sua conta")
            ));
            meta.getPersistentDataContainer().set(bagKey, PersistentDataType.BYTE, (byte) 1);
            meta.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, player.getUniqueId().toString());
            bag.setItemMeta(meta);
        }
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(bag);
        for (ItemStack left : leftovers.values()) player.getWorld().dropItemNaturally(player.getLocation(), left);
        data.set(issuedPath, true);
        save();
    }

    private boolean isBagToken(ItemStack item) {
        if (item == null || item.getType() != Material.CHEST || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(bagKey, PersistentDataType.BYTE);
    }

    private boolean isOwnedBagToken(ItemStack item, Player player) {
        if (!isBagToken(item)) return false;
        String owner = item.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        return player.getUniqueId().toString().equals(owner);
    }

    private boolean hasBagToken(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (isOwnedBagToken(item, player)) return true;
        }
        return isOwnedBagToken(player.getInventory().getItemInOffHand(), player);
    }

    private boolean hasVip(Player player) {
        if (player.hasPermission("ciriland.rank.vip") || player.hasPermission("ciriland.rank.supervip")) return true;
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if (economy == null) return false;
        String rank = economy.storedRank(player);
        return rank.equals("vip") || rank.equals("supervip");
    }

    private boolean hasSuperVip(Player player) {
        if (player.hasPermission("ciriland.rank.supervip")) return true;
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        return economy != null && economy.storedRank(player).equals("supervip");
    }

    private int effectiveCapacity(Player player) {
        int stored = data.getInt(base(player.getUniqueId()) + ".capacity", 0);
        if (stored < 0) return -1;
        String role = plugin.getProgressionManager() == null ? "" : plugin.getProgressionManager().staffRole(player);
        boolean owner = plugin.getProgressionManager() != null && plugin.getProgressionManager().isServerOwner(player);
        if (owner || !role.isEmpty()) return -1;
        if (hasSuperVip(player)) return Math.max(50, Math.min(50, stored));
        if (hasVip(player)) return Math.max(50, Math.min(50, stored));
        return Math.min(20, stored);
    }

    private int capacitySlots(Player player) {
        int capacity = effectiveCapacity(player);
        return capacity < 0 ? Integer.MAX_VALUE : Math.max(0, capacity * 27);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (hasSuperVip(player) || hasVip(player)) {
            int rankCapacity = 50;
            String path = base(player.getUniqueId()) + ".capacity";
            if (data.getInt(path, 0) >= 0) {
                data.set(path, rankCapacity);
                save();
                giveBagToken(player);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBagRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack hand = event.getItem();
        if (!isBagToken(hand)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!isOwnedBagToken(hand, player)) {
            player.sendMessage(prefix() + color("&cEsta Bag pertence a outro jogador."));
            return;
        }
        if (effectiveCapacity(player) == 0) {
            player.sendMessage(prefix() + color("&cCompre sua Bag em &f/loja &cpara liberar o armazenamento."));
            return;
        }
        openStorage(player, 0);
    }

    @EventHandler(ignoreCancelled = true)
    public void collectBlockDrops(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (!hasBagToken(player) || effectiveCapacity(player) == 0) return;
        if (plugin.getClaimsManager() != null
            && !plugin.getClaimsManager().canEarnProgressAt(player, event.getBlock().getLocation())) return;
        String category = categoryFor(event.getBlockState().getType());
        List<ItemStack> stored = loadItems(player.getUniqueId());
        int limit = capacitySlots(player);
        for (var iterator = event.getItems().iterator(); iterator.hasNext();) {
            Item drop = iterator.next();
            ItemStack before = drop.getItemStack();
            ItemStack leftover = insert(stored, before, limit);
            int moved = before.getAmount() - (leftover == null ? 0 : leftover.getAmount());
            if (moved > 0) {
                addCollected(player.getUniqueId(), category, moved);
                if (leftover == null) {
                    drop.remove();
                    iterator.remove();
                } else {
                    drop.setItemStack(leftover);
                }
            }
        }
        saveItems(player.getUniqueId(), stored);
    }

    @EventHandler
    public void collectMobDrops(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player) return;
        Player killer = event.getEntity().getKiller();
        if (killer == null || !hasBagToken(killer) || effectiveCapacity(killer) == 0) return;
        List<ItemStack> stored = loadItems(killer.getUniqueId());
        int limit = capacitySlots(killer);
        List<ItemStack> drops = event.getDrops();
        for (var iterator = drops.listIterator(); iterator.hasNext();) {
            ItemStack before = iterator.next();
            ItemStack leftover = insert(stored, before, limit);
            int moved = before.getAmount() - (leftover == null ? 0 : leftover.getAmount());
            if (moved > 0) {
                addCollected(killer.getUniqueId(), "MOBS", moved);
                if (leftover == null) iterator.remove();
                else iterator.set(leftover);
            }
        }
        saveItems(killer.getUniqueId(), stored);
    }

    private String categoryFor(Material material) {
        String name = material.name();
        if (isCrop(name)) return "FAZENDA";
        if (isLog(name)) return "MADEIRA";
        if (name.endsWith("_ORE") || name.equals("STONE") || name.equals("DEEPSLATE")
            || name.equals("COBBLED_DEEPSLATE") || name.equals("NETHERRACK") || name.equals("TUFF")) return "MINERAÇÃO";
        return "BLOCOS";
    }

    private boolean isLog(String name) {
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM") || name.endsWith("_HYPHAE");
    }

    private boolean isCrop(String name) {
        return name.equals("WHEAT") || name.equals("CARROTS") || name.equals("POTATOES")
            || name.equals("BEETROOTS") || name.equals("NETHER_WART") || name.equals("COCOA")
            || name.equals("SWEET_BERRY_BUSH") || name.equals("PUMPKIN") || name.equals("MELON")
            || name.equals("SUGAR_CANE") || name.equals("CACTUS");
    }

    private ItemStack insert(List<ItemStack> stored, ItemStack incoming, int capacity) {
        if (incoming == null || incoming.getType().isAir() || capacity <= 0) return incoming == null ? null : incoming.clone();
        ItemStack remaining = incoming.clone();
        for (ItemStack current : stored) {
            if (current == null || !current.isSimilar(remaining) || current.getAmount() >= current.getMaxStackSize()) continue;
            int moved = Math.min(remaining.getAmount(), current.getMaxStackSize() - current.getAmount());
            current.setAmount(current.getAmount() + moved);
            remaining.setAmount(remaining.getAmount() - moved);
            if (remaining.getAmount() <= 0) return null;
        }
        while (remaining.getAmount() > 0 && stored.size() < capacity) {
            int amount = Math.min(remaining.getAmount(), remaining.getMaxStackSize());
            ItemStack piece = remaining.clone();
            piece.setAmount(amount);
            stored.add(piece);
            remaining.setAmount(remaining.getAmount() - amount);
        }
        return remaining.getAmount() <= 0 ? null : remaining;
    }

    private List<ItemStack> loadItems(UUID id) {
        List<ItemStack> result = new ArrayList<>();
        for (Object value : data.getList(base(id) + ".items", List.of())) {
            if (value instanceof ItemStack item && !item.getType().isAir()) result.add(item.clone());
        }
        return result;
    }

    private void saveItems(UUID id, List<ItemStack> items) {
        data.set(base(id) + ".items", items);
        save();
    }

    private void addCollected(UUID id, String category, int amount) {
        String path = base(id) + ".collected." + category;
        data.set(path, data.getLong(path, 0L) + amount);
    }

    private void openStorage(Player player, int requestedPage) {
        List<ItemStack> items = loadItems(player.getUniqueId());
        int maxPage = Math.max(0, (items.size() - 1) / 45);
        int page = Math.max(0, Math.min(requestedPage, maxPage));
        pageByPlayer.put(player.getUniqueId(), page);
        Inventory inv = Bukkit.createInventory(null, 54, STORAGE_TITLE);
        int from = page * 45;
        int to = Math.min(items.size(), from + 45);
        for (int i = from; i < to; i++) inv.setItem(i - from, items.get(i).clone());
        int capacity = effectiveCapacity(player);
        inv.setItem(49, named(Material.BOOK, "&d&lBAG PESSOAL", List.of(
            "&7Página: &f" + (page + 1) + "&7/&f" + (maxPage + 1),
            "&7Stacks guardadas: &f" + items.size(),
            "&7Capacidade: &f" + capacityLabel(capacity),
            "&7Itens coletados automaticamente"
        )));
        inv.setItem(45, named(Material.ARROW, "&ePágina anterior", List.of("&7Voltar")));
        inv.setItem(53, named(Material.ARROW, "&ePróxima página", List.of("&7Avançar")));
        player.openInventory(inv);
    }

    @EventHandler
    public void onBagMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!title.equals(SHOP_TITLE) && !title.equals(STORAGE_TITLE)) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) return;
        if (title.equals(SHOP_TITLE)) {
            if (slot == 26) {
                player.closeInventory();
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
            for (String line : clicked.getItemMeta().getLore()) {
                if (line.startsWith(ACTION_PREFIX + "BUY:")) {
                    try { buyCapacity(player, Integer.parseInt(line.substring((ACTION_PREFIX + "BUY:").length()))); }
                    catch (NumberFormatException ignored) { }
                    return;
                }
            }
            return;
        }
        int page = pageByPlayer.getOrDefault(player.getUniqueId(), 0);
        if (slot == 45) { openStorage(player, page - 1); return; }
        if (slot == 53) { openStorage(player, page + 1); return; }
        if (slot >= 45) return;
        int index = page * 45 + slot;
        List<ItemStack> items = loadItems(player.getUniqueId());
        if (index >= items.size()) return;
        ItemStack stored = items.get(index);
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stored.clone());
        if (leftovers.isEmpty()) {
            items.remove(index);
        } else {
            items.set(index, leftovers.values().iterator().next());
        }
        saveItems(player.getUniqueId(), items);
        openStorage(player, page);
    }

    @EventHandler
    public void onBagMenuDrag(InventoryDragEvent event) {
        String title = event.getView().getTitle();
        if (title.equals(SHOP_TITLE) || title.equals(STORAGE_TITLE)) event.setCancelled(true);
    }

    private String base(UUID id) { return "players." + id; }

    private String capacityLabel(int capacity) {
        return capacity < 0 ? "Ilimitada" : capacity + " baús";
    }

    private String money(long value) {
        return String.format(java.util.Locale.US, "%,d", value).replace(',', '.');
    }

    private boolean save() {
        try { data.save(file); return true; }
        catch (Exception ex) {
            plugin.getLogger().severe("Falha ao salvar bags.yml: " + ex.getMessage());
            return false;
        }
    }

    private String prefix() {
        return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private static ItemStack named(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(name));
            meta.setLore(lore.stream().map(BagManager::color).toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
