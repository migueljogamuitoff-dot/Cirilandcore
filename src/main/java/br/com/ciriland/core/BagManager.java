package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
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
    private final NamespacedKey rentalBagKey;
    private final Map<UUID, Integer> pageByPlayer = new java.util.HashMap<>();
    private final java.util.Set<UUID> guidedPlayers = new java.util.HashSet<>();

    private static final int[] CAPACITIES = {1, 5, 10, 15, 20};
    private static final long[] PRICES = {2_000_000L, 22_000_000L, 48_000_000L, 74_000_000L, 100_000_000L};
    private static final int[] SHOP_SLOTS = {10, 12, 14, 16, 22};

    public BagManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bags.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.bagKey = new NamespacedKey(plugin, "player_bag");
        this.ownerKey = new NamespacedKey(plugin, "player_bag_owner");
        this.rentalBagKey = new NamespacedKey(plugin, "rental_bag_id");
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateDeliveryGuides, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!loadPending(online.getUniqueId()).isEmpty()) tryDeliverPending(online);
            }
        }, 1200L, 1200L);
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
            "&7Guarde e retire itens manualmente; também coleta drops automaticamente"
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
        data.set(base + ".bag-disabled", false);
        data.set(base + ".bag-token-issued", false);
        giveBagToken(player);
        player.sendMessage(prefix() + color("&aBag desbloqueada com capacidade de &f" + capacity + " baús&a!"));
        sendBagCommands(player);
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
        if (data.getBoolean(base(player.getUniqueId()) + ".bag-disabled", false)) return;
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
                color("&7Mochila pessoal: guarde e retire itens"),
                color("&7Também coleta drops automaticamente"),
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

    public boolean isBagToken(ItemStack item) {
        if (item == null || item.getType() != Material.CHEST || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(bagKey, PersistentDataType.BYTE);
    }

    public boolean isOwnedBagToken(ItemStack item, Player player) {
        if (!isBagToken(item)) return false;
        String owner = item.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        return player.getUniqueId().toString().equals(owner);
    }

    private String rentalId(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (!isOwnedBagToken(item, player)) continue;
            String id = item.getItemMeta().getPersistentDataContainer().get(rentalBagKey, PersistentDataType.STRING);
            if (id != null && !id.isBlank()) return id;
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (isOwnedBagToken(offhand, player))
            return offhand.getItemMeta().getPersistentDataContainer().get(rentalBagKey, PersistentDataType.STRING);
        return null;
    }

    private String storagePath(Player player) {
        String rental = rentalId(player);
        return rental == null ? base(player.getUniqueId()) : "rentals." + rental;
    }

    /** Prepara a Bag alugada para armazenar separadamente os drops do locatário. */
    public void prepareRentalBag(ItemStack item, String rental, UUID owner, UUID renter) {
        if (!isBagToken(item) || rental == null || owner == null || renter == null) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, renter.toString());
        meta.getPersistentDataContainer().set(rentalBagKey, PersistentDataType.STRING, rental);
        item.setItemMeta(meta);
        int capacity = data.getInt(base(owner) + ".capacity", 1);
        data.set("rentals." + rental + ".capacity", capacity < 0 ? -1 : Math.max(1, capacity));
        data.set("rentals." + rental + ".renter", renter.toString());
        data.set("rentals." + rental + ".owner", owner.toString());
        save();
    }

    /** Move a Bag alugada encerrada para a fila de entrega persistente do locatário. */
    public void finishBagRental(String rental, UUID renter) {
        if (rental == null || renter == null) return;
        String path = "rentals." + rental;
        List<ItemStack> collected = loadItemsAt(path + ".items");
        if (!collected.isEmpty()) {
            String queue = "pending-deliveries." + renter + ".items";
            List<ItemStack> pending = loadItemsAt(queue);
            for (ItemStack item : collected) pending.add(item.clone());
            data.set(queue, pending);
        }
        data.set(path, null);
        save();
        Player online = Bukkit.getPlayer(renter);
        if (online != null) tryDeliverPending(online);
    }

    private void sendBagCommands(Player player) {
        player.sendMessage(prefix() + color("&6&lCONFIGURAÇÕES DA BAG"));
        player.sendMessage(color("&e/bag off &7- guarda/remove a Bag do inventário e pausa a coleta."));
        player.sendMessage(color("&e/bag on &7- coloca a Bag no inventário e reativa a coleta."));
        player.sendMessage(color("&e/bag particle off &7- esconde a trilha até os baús de entrega."));
        player.sendMessage(color("&e/bag particle on &7- mostra novamente a trilha de partículas."));
    }

    private boolean hasBagToken(Player player) {
        if (data.getBoolean(base(player.getUniqueId()) + ".bag-disabled", false)) return false;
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
        String rental = rentalId(player);
        if (rental != null) return data.getInt("rentals." + rental + ".capacity", 1);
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
        tryDeliverPending(player);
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
        String storage = storagePath(player);
        String category = categoryFor(event.getBlockState().getType());
        List<ItemStack> stored = loadItemsAt(storage + ".items");
        int limit = capacitySlots(player);
        for (var iterator = event.getItems().iterator(); iterator.hasNext();) {
            Item drop = iterator.next();
            ItemStack before = drop.getItemStack();
            ItemStack leftover = insert(stored, before, limit);
            int moved = before.getAmount() - (leftover == null ? 0 : leftover.getAmount());
            if (moved > 0) {
                addCollected(storage, category, moved);
                if (leftover == null) {
                    drop.remove();
                    iterator.remove();
                } else {
                    drop.setItemStack(leftover);
                }
            }
        }
        saveItemsAt(storage + ".items", stored);
    }

    @EventHandler
    public void collectMobDrops(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player) return;
        Player killer = event.getEntity().getKiller();
        if (killer == null || !hasBagToken(killer) || effectiveCapacity(killer) == 0) return;
        String storage = storagePath(killer);
        List<ItemStack> stored = loadItemsAt(storage + ".items");
        int limit = capacitySlots(killer);
        List<ItemStack> drops = event.getDrops();
        for (var iterator = drops.listIterator(); iterator.hasNext();) {
            ItemStack before = iterator.next();
            ItemStack leftover = insert(stored, before, limit);
            int moved = before.getAmount() - (leftover == null ? 0 : leftover.getAmount());
            if (moved > 0) {
                addCollected(storage, "MOBS", moved);
                if (leftover == null) iterator.remove();
                else iterator.set(leftover);
            }
        }
        saveItemsAt(storage + ".items", stored);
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

    private List<ItemStack> loadItemsAt(String path) {
        List<ItemStack> result = new ArrayList<>();
        for (Object value : data.getList(path, List.of())) {
            if (value instanceof ItemStack item && !item.getType().isAir()) result.add(item.clone());
        }
        return result;
    }

    private void saveItemsAt(String path, List<ItemStack> items) {
        data.set(path, items);
        save();
    }

    private void addCollected(String storage, String category, int amount) {
        String path = storage + ".collected." + category;
        data.set(path, data.getLong(path, 0L) + amount);
    }

    /** Comandos de ativação da Bag e das partículas de localização. */
    public boolean command(Player player, String[] args) {
        String base = base(player.getUniqueId());
        if (args.length == 0) { sendBagCommands(player); return true; }
        if (args[0].equalsIgnoreCase("off")) {
            data.set(base + ".bag-disabled", true);
            removeOwnBagToken(player);
            save();
            player.closeInventory();
            player.sendMessage(prefix() + color("&eSua Bag foi guardada e a coleta automática foi pausada. Use &f/bag on &epara reativar."));
            return true;
        }
        if (args[0].equalsIgnoreCase("on")) {
            data.set(base + ".bag-disabled", false);
            data.set(base + ".bag-token-issued", false);
            save();
            giveBagToken(player);
            player.sendMessage(prefix() + color("&aSua Bag foi ativada novamente."));
            sendBagCommands(player);
            return true;
        }
        if (args[0].equalsIgnoreCase("particle") && args.length >= 2) {
            if (args[1].equalsIgnoreCase("off")) {
                data.set(base + ".particle-enabled", false);
                save();
                player.sendMessage(prefix() + color("&eTrilha de partículas da Bag desativada."));
                return true;
            }
            if (args[1].equalsIgnoreCase("on")) {
                data.set(base + ".particle-enabled", true);
                save();
                player.sendMessage(prefix() + color("&aTrilha de partículas da Bag ativada."));
                return true;
            }
        }
        sendBagCommands(player);
        return true;
    }

    private void removeOwnBagToken(Player player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (!isOwnedBagToken(item, player)) continue;
            if (item.getItemMeta().getPersistentDataContainer().has(rentalBagKey, PersistentDataType.STRING)) continue;
            player.getInventory().setItem(slot, null);
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (isOwnedBagToken(offhand, player)
            && !offhand.getItemMeta().getPersistentDataContainer().has(rentalBagKey, PersistentDataType.STRING))
            player.getInventory().setItemInOffHand(null);
    }

    private List<ItemStack> loadPending(UUID owner) {
        return loadItemsAt("pending-deliveries." + owner + ".items");
    }

    /** Procura baús existentes e, se necessário, coloca novos baús livres no centro do terreno do jogador. */
    private void tryDeliverPending(Player player) {
        UUID owner = player.getUniqueId();
        String queuePath = "pending-deliveries." + owner + ".items";
        List<ItemStack> pending = loadPending(owner);
        if (pending.isEmpty()) return;
        ClaimsManager claims = plugin.getClaimsManager();
        Location center = claims == null ? null : claims.getOwnedClaimCenter(owner);
        if (center == null || center.getWorld() == null) {
            if (!data.getBoolean("pending-deliveries." + owner + ".notice", false)) {
                player.sendMessage(prefix() + color("&eSua entrega está guardada com segurança. Crie um terreno para o sistema colocar os baús de entrega."));
                data.set("pending-deliveries." + owner + ".notice", true);
                save();
            }
            return;
        }

        center.getWorld().getChunkAt(center.getBlockX() >> 4, center.getBlockZ() >> 4);
        List<ItemStack> remaining = new ArrayList<>();
        for (ItemStack item : pending) remaining.add(item.clone());

        // Primeiro usa os baús existentes do próprio terreno.
        for (Location chestLocation : claims.getOwnedClaimChestLocations(owner)) {
            if (remaining.isEmpty()) break;
            Block block = chestLocation.getBlock();
            if (!(block.getState() instanceof Chest chest)) continue;
            Inventory inventory = chest.getBlockInventory();
            List<ItemStack> next = new ArrayList<>();
            for (ItemStack item : remaining) next.addAll(inventory.addItem(item.clone()).values());
            remaining = next;
        }

        // O que não couber recebe baús novos, sem substituir blocos ou construções.
        int created = 0;
        while (!remaining.isEmpty()) {
            Location spot = findFreeDeliverySpot(owner);
            if (spot == null) break;
            Block block = spot.getBlock();
            if (!block.getType().isAir()) break;
            block.setType(Material.CHEST, false); // bypass controlado: só dentro da claim do próprio dono
            if (!(block.getState() instanceof Chest chest)) {
                block.setType(Material.AIR, false);
                break;
            }
            Inventory inventory = chest.getBlockInventory();
            List<ItemStack> next = new ArrayList<>();
            for (ItemStack item : remaining) next.addAll(inventory.addItem(item.clone()).values());
            int beforeAmount = remaining.stream().mapToInt(ItemStack::getAmount).sum();
            int afterAmount = next.stream().mapToInt(ItemStack::getAmount).sum();
            if (afterAmount >= beforeAmount) {
                block.setType(Material.AIR, false);
                break;
            }
            trackDeliveryChest(owner, spot);
            created++;
            remaining = next;
            spot.getWorld().save();
        }

        data.set(queuePath, remaining.isEmpty() ? null : remaining);
        data.set("pending-deliveries." + owner + ".notice", false);
        save();
        if (remaining.isEmpty()) {
            if (created > 0) {
                player.sendMessage(prefix() + color("&aEntrega concluída: &f" + created + " baú(s) novo(s) &aforam colocados no centro do seu terreno."));
                player.sendMessage(prefix() + color("&eEntre no terreno e siga a trilha de partículas. Use &f/bag particle off &epara ocultá-la."));
            } else {
                player.sendMessage(prefix() + color("&aSeus itens foram entregues nos baús que você já possui no terreno."));
            }
        } else {
            player.sendMessage(prefix() + color("&eParte da entrega continua guardada. Não havia espaço seguro suficiente; o sistema tentará novamente sem perder os itens."));
        }
    }

    private Location findFreeDeliverySpot(UUID owner) {
        ClaimsManager claims = plugin.getClaimsManager();
        Location center = claims == null ? null : claims.getOwnedClaimCenter(owner);
        if (center == null || center.getWorld() == null) return null;
        World world = center.getWorld();
        int cx = center.getBlockX(), cz = center.getBlockZ();
        for (int radius = 0; radius <= 32; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int side : new int[]{-1, 1}) {
                    int dz = radius * side;
                    Location found = deliverySpotAt(owner, world, cx + dx, cz + dz);
                    if (found != null) return found;
                }
            }
            for (int dz = -radius + 1; dz < radius; dz++) {
                for (int side : new int[]{-1, 1}) {
                    int dx = radius * side;
                    Location found = deliverySpotAt(owner, world, cx + dx, cz + dz);
                    if (found != null) return found;
                }
            }
            if (radius == 0) {
                Location found = deliverySpotAt(owner, world, cx, cz);
                if (found != null) return found;
            }
        }
        return null;
    }

    private Location deliverySpotAt(UUID owner, World world, int x, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;
        int y = world.getHighestBlockYAt(x, z) + 1;
        if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) return null;
        Location location = new Location(world, x, y, z);
        ClaimsManager claims = plugin.getClaimsManager();
        if (claims == null || !claims.isOwnedClaimLocation(owner, location)) return null;
        Block floor = world.getBlockAt(x, y - 1, z);
        Block place = world.getBlockAt(x, y, z);
        Block above = world.getBlockAt(x, y + 1, z);
        if (!floor.getType().isSolid() || floor.isLiquid() || !place.getType().isAir() || !above.getType().isAir()) return null;
        return location;
    }

    private void trackDeliveryChest(UUID owner, Location location) {
        List<String> tracked = new ArrayList<>(data.getStringList("delivery-chests." + owner));
        String key = location.getWorld().getName() + "|" + location.getBlockX() + "|" + location.getBlockY() + "|" + location.getBlockZ();
        if (!tracked.contains(key)) tracked.add(key);
        data.set("delivery-chests." + owner, tracked);
        save();
    }

    private List<Location> deliveryChestLocations(UUID owner) {
        List<String> tracked = new ArrayList<>(data.getStringList("delivery-chests." + owner));
        List<String> valid = new ArrayList<>();
        List<Location> result = new ArrayList<>();
        for (String key : tracked) {
            String[] parts = key.split("\\|", 4);
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            try {
                Location loc = new Location(world, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) { valid.add(key); continue; }
                if (!(loc.getBlock().getState() instanceof Chest chest)) continue;
                if (chest.getBlockInventory().isEmpty()) continue;
                valid.add(key);
                result.add(loc);
            } catch (NumberFormatException ignored) { }
        }
        if (!valid.equals(tracked)) { data.set("delivery-chests." + owner, valid); save(); }
        return result;
    }

    private void updateDeliveryGuides() {
        ClaimsManager claims = plugin.getClaimsManager();
        if (claims == null) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (!claims.isOwnedClaimLocation(id, player.getLocation())) {
                guidedPlayers.remove(id);
                continue;
            }
            List<Location> targets = deliveryChestLocations(id);
            if (targets.isEmpty()) { guidedPlayers.remove(id); continue; }
            if (guidedPlayers.add(id)) {
                player.sendMessage(prefix() + color("&6Você tem itens em baús de entrega neste terreno. Siga as partículas até eles."));
                player.sendMessage(color("&e/bag particle off &7para ocultar a trilha; &e/bag particle on &7para mostrar novamente."));
                player.sendMessage(color("&e/bag off &7guarda sua Bag; &e/bag on &7ativa novamente."));
            }
            if (!data.getBoolean(base(id) + ".particle-enabled", true)) continue;
            Location from = player.getLocation().clone().add(0, 0.8, 0);
            for (Location target : targets) {
                Location to = target.clone().add(0.5, 0.8, 0.5);
                double distance = from.distance(to);
                int steps = Math.max(2, Math.min(36, (int) (distance * 1.5)));
                for (int step = 1; step <= steps; step++) {
                    double t = step / (double) steps;
                    Location point = from.clone().add(
                        (to.getX() - from.getX()) * t,
                        (to.getY() - from.getY()) * t,
                        (to.getZ() - from.getZ()) * t);
                    player.spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    private void openStorage(Player player, int requestedPage) {
        List<ItemStack> items = loadItemsAt(storagePath(player) + ".items");
        int maxPage = Math.max(0, (items.size() - 1) / 45);
        int page = Math.max(0, Math.min(requestedPage, maxPage));
        pageByPlayer.put(player.getUniqueId(), page);
        Inventory inv = Bukkit.createInventory(null, 54, STORAGE_TITLE);
        int from = page * 45;
        int to = Math.min(items.size(), from + 45);
        for (int i = from; i < to; i++) inv.setItem(i - from, items.get(i).clone());
        int capacity = effectiveCapacity(player);
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        double estimatedSale = 0.0;
        if (economy != null) for (ItemStack stack : items) estimatedSale += economy.saleValue(stack);
        inv.setItem(48, named(Material.GOLD_INGOT, "&a&lVENDER TUDO", List.of(
            "&7Vende todos os itens permitidos da Bag",
            "&7Itens especiais/protegidos permanecem guardados",
            "&7Valor estimado: &e" + money(estimatedSale) + " moedas",
            "&eClique para vender"
        )));
        inv.setItem(49, named(Material.BOOK, "&d&lBAG PESSOAL", List.of(
            "&7Página: &f" + (page + 1) + "&7/&f" + (maxPage + 1),
            "&7Stacks guardadas: &f" + items.size(),
            "&7Capacidade: &f" + capacityLabel(capacity),
            "&7Guarde/retire itens; coleta automática ativa"
        )));
        inv.setItem(45, named(Material.ARROW, "&ePágina anterior", List.of("&7Voltar")));
        inv.setItem(53, named(Material.ARROW, "&ePróxima página", List.of("&7Avançar")));
        player.openInventory(inv);
    }

    private void sellAllStorage(Player player, int page) {
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if (economy == null) {
            player.sendMessage(prefix() + color("&cSistema de economia indisponível."));
            return;
        }
        String path = storagePath(player) + ".items";
        List<ItemStack> original = loadItemsAt(path);
        if(original.stream().anyMatch(economy::requiresSaleConfirmation)){
            economy.confirmKitSale(player,()->sellAllStorageConfirmed(player,page));
            return;
        }
        sellAllStorageConfirmed(player,page);
    }

    private void sellAllStorageConfirmed(Player player,int page) {
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if(economy==null)return;
        String path = storagePath(player) + ".items";
        List<ItemStack> original = loadItemsAt(path);
        List<ItemStack> remaining = new ArrayList<>();
        double total = 0.0;
        int units = 0;
        for (ItemStack stack : original) {
            double value = economy.saleValue(stack);
            if (value > 0.0) {
                total += value;
                units += stack.getAmount();
            } else {
                remaining.add(stack.clone());
            }
        }
        if (units == 0 || !Double.isFinite(total) || total <= 0.0) {
            player.sendMessage(prefix() + color("&cSua Bag não possui itens permitidos para venda."));
            return;
        }
        data.set(path, remaining);
        if (!save()) {
            data.set(path, original);
            save();
            player.sendMessage(prefix() + color("&cNão foi possível salvar a Bag. A venda foi cancelada."));
            return;
        }
        if (!economy.depositBalance(player.getUniqueId(), total)) {
            data.set(path, original);
            save();
            player.sendMessage(prefix() + color("&cA venda falhou. Todos os itens foram devolvidos à Bag."));
            return;
        }
        player.sendMessage(prefix() + color("&aBag vendida! &e" + money(total) + " moedas &7(" + units + " itens)."));
        openStorage(player, page);
    }

    @EventHandler
    public void onBagMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title=event.getView().getTitle();
        if(!title.equals(SHOP_TITLE)&&!title.equals(STORAGE_TITLE))return;
        int slot=event.getRawSlot();
        if(title.equals(SHOP_TITLE)){
            event.setCancelled(true);
            if(slot<0||slot>=event.getView().getTopInventory().getSize())return;
            if(slot==26){player.closeInventory();return;}
            ItemStack clicked=event.getCurrentItem();
            if(clicked==null||!clicked.hasItemMeta()||clicked.getItemMeta().getLore()==null)return;
            for(String line:clicked.getItemMeta().getLore())if(line.startsWith(ACTION_PREFIX+"BUY:")){
                try{buyCapacity(player,Integer.parseInt(line.substring((ACTION_PREFIX+"BUY:").length())));}catch(NumberFormatException ignored){}
                return;
            }
            return;
        }
        int page=pageByPlayer.getOrDefault(player.getUniqueId(),0);
        if(slot>=45&&slot<54){
            event.setCancelled(true);
            if(slot==48){
                saveStoragePage(player,event.getView().getTopInventory(),page);
                sellAllStorage(player,page);
            }else if(slot==45){
                saveStoragePage(player,event.getView().getTopInventory(),page);
                openStorage(player,page-1);
            }else if(slot==53){
                saveStoragePage(player,event.getView().getTopInventory(),page);
                openStorage(player,page+1);
            }
            return;
        }
        // Slots 0-44 são inventário real da mochila: clique, troca e shift-click nativos.
        Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline())saveStoragePage(player,event.getView().getTopInventory(),page);});
    }

    @EventHandler
    public void onBagMenuDrag(InventoryDragEvent event) {
        String title=event.getView().getTitle();
        if(title.equals(SHOP_TITLE)){event.setCancelled(true);return;}
        if(!title.equals(STORAGE_TITLE))return;
        for(int raw:event.getRawSlots())if(raw>=45&&raw<54){event.setCancelled(true);return;}
        Player player=(Player)event.getWhoClicked();
        int page=pageByPlayer.getOrDefault(player.getUniqueId(),0);
        Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline())saveStoragePage(player,event.getView().getTopInventory(),page);});
    }

    private void saveStoragePage(Player player,Inventory inventory,int page){
        String path=storagePath(player)+".items";
        List<ItemStack> items=loadItemsAt(path);
        int start=Math.max(0,page)*45;
        while(items.size()<start+45)items.add(null);
        for(int i=start;i<start+45;i++){
            ItemStack stack=inventory.getItem(i-start);
            items.set(i,stack==null||stack.getType().isAir()?null:stack.clone());
        }
        items.removeIf(stack->stack==null||stack.getType().isAir());
        saveItemsAt(path,items);
    }

    private String base(UUID id) { return "players." + id; }

    private String capacityLabel(int capacity) {
        return capacity < 0 ? "Ilimitada" : capacity + " baús";
    }

    private String money(long value) {
        return String.format(java.util.Locale.US, "%,d", value).replace(',', '.');
    }

    private String money(double value) {
        return money(Math.round(value));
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
