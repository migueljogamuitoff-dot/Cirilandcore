package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class AuctionHouseManager implements Listener {
    private final CirilandCore plugin;
    private final EconomyMarketKits economy;
    private final File marketFile;
    private final YamlConfiguration market;
    private final NamespacedKey protectedToolKey;
    private final NamespacedKey rentalItemKey;
    private final NamespacedKey workShovelKey;

    private static final String MAIN = color("&8✦ &5THE WORLD SMP &8- &dMercado");
    private static final String CATEGORIES = color("&8✦ &5THE WORLD SMP &8- &dComprar");
    private static final String BUY_LISTINGS = color("&8✦ &5THE WORLD SMP &8- &aVitrine");
    private static final String MY_LISTINGS = color("&8✦ &5THE WORLD SMP &8- &eSeus itens");
    private static final String HIDDEN = color("&0TWSMP_AH:");
    private static final String[] CATS = {
        "ARMOR", "TOOLS", "PVP", "BLOCKS", "MISC", "FOOD", "RESOURCES", "DECOR"
    };
    private final Map<UUID, String> selectedCategory = new java.util.HashMap<>();
    private final Map<UUID, Integer> selectedPage = new java.util.HashMap<>();
    private final Map<UUID, Boolean> ownPage = new java.util.HashMap<>();

    public AuctionHouseManager(CirilandCore plugin, EconomyMarketKits economy) {
        this.plugin = plugin;
        this.economy = economy;
        this.marketFile = new File(plugin.getDataFolder(), "market.yml");
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        this.market = YamlConfiguration.loadConfiguration(marketFile);
        this.protectedToolKey = new NamespacedKey(plugin, "claim_selection_tool");
        this.rentalItemKey = new NamespacedKey(plugin, "rental_item_id");
        this.workShovelKey = new NamespacedKey(plugin, "work_selection_tool");
        expireListings();
        Bukkit.getScheduler().runTaskTimer(plugin, this::expireListings, 1200L, 1200L);
    }

    public boolean command(Player player, String[] args) {
        if (args.length == 0) {
            openMain(player);
            return true;
        }

        String sub = args[0].toLowerCase(java.util.Locale.ROOT);
        switch (sub) {
            case "comprar", "buy" -> openCategories(player);
            case "meus", "anuncios", "anúncios", "my" -> openListings(player, true, 0);
            case "coletar", "collect" -> deliverReturns(player);
            case "vender", "sell" -> {
                if (args.length < 2) {
                    player.sendMessage(prefix() + color("&cUse /ah sell <preço> segurando o item."));
                    return true;
                }
                double price = parsePrice(args[1]);
                if (!Double.isFinite(price) || price <= 0 || price > 100000000) {
                    player.sendMessage(prefix() + color("&cPreço inválido. Exemplos: 250, 5k ou 1.5m."));
                    return true;
                }
                createListing(player, price);
            }
            case "ajuda", "help" -> {
                player.sendMessage(prefix() + color("&e/ah &7- abre o mercado"));
                player.sendMessage(prefix() + color("&e/ah sell <preço> &7- anuncia o item da mão"));
                player.sendMessage(prefix() + color("&e/ah meus &7- gerencia seus anúncios"));
            }
            default -> openMain(player);
        }
        return true;
    }

    private void openMain(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, MAIN);
        frame(inv);
        inv.setItem(11, icon(Material.EMERALD, "&a&lCOMPRAR ITENS",
            List.of("&7Veja anúncios de todos os jogadores", "&7Organizados em categorias", "&eClique para abrir"), "BUY"));
        inv.setItem(15, icon(Material.CHEST, "&e&lSEUS ITENS",
            List.of("&7Veja seus anúncios ativos", "&7Retire um anúncio e recupere o item", "&eClique para gerenciar"), "MINE"));
        inv.setItem(22, icon(Material.GOLD_INGOT, "&6&lCOMO VENDER",
            List.of("&7Segure o item que deseja anunciar", "&f/ah sell <preço>", "&7Exemplo: &e/ah sell 2.5k"), "HELP"));
        player.openInventory(inv);
    }

    private void openCategories(Player player) {
        Inventory inv = Bukkit.createInventory(null, 45, CATEGORIES);
        frame(inv);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&lTHE WORLD MARKET",
            List.of("&7Encontre equipamentos, materiais e raridades", "&7Saldo: &a" + money(economy.balance(player.getUniqueId()))), "HEADER"));
        Material[] icons = {
            Material.DIAMOND_CHESTPLATE, Material.DIAMOND_PICKAXE, Material.NETHERITE_SWORD,
            Material.BRICKS, Material.ENDER_PEARL, Material.COOKED_BEEF, Material.DIAMOND, Material.LANTERN
        };
        String[] names = {
            "&bArmaduras", "&eUtensílios", "&cItens de PvP", "&aBlocos",
            "&dMiscelânea", "&6Comida", "&fRecursos", "&eDecoração"
        };
        int[] slots = {10,12,14,16,19,21,23,25};
        for (int i = 0; i < CATS.length; i++) {
            inv.setItem(slots[i], icon(icons[i], names[i],
                List.of("&7Anúncios desta categoria", "&eClique para visualizar"), "CAT:" + CATS[i]));
        }
        inv.setItem(40, icon(Material.ARROW, "&eVoltar", List.of("&7Voltar ao menu do mercado"), "BACK"));
        player.openInventory(inv);
    }

    private void openListings(Player player, boolean own, int page) {
        String category = own ? "ALL" : selectedCategory.getOrDefault(player.getUniqueId(), "ALL");
        List<String> ids = listingIds(player, own, category);
        int pages = Math.max(1, (ids.size() + 44) / 45);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        selectedPage.put(player.getUniqueId(), safePage);
        ownPage.put(player.getUniqueId(), own);

        Inventory inv = Bukkit.createInventory(null, 54, own ? MY_LISTINGS : BUY_LISTINGS);
        int start = safePage * 45;
        int end = Math.min(ids.size(), start + 45);
        int slot = 0;
        for (int i = start; i < end; i++) {
            String id = ids.get(i);
            String path = "listings." + id;
            ItemStack stored = market.getItemStack(path + ".item");
            if (stored == null || stored.getType().isAir()) continue;
            UUID seller;
            try { seller = UUID.fromString(market.getString(path + ".seller", "")); }
            catch (IllegalArgumentException ex) { continue; }

            ItemStack display = stored.clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = meta != null && meta.hasLore()
                ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            OfflinePlayer offline = Bukkit.getOfflinePlayer(seller);
            String sellerName = offline.getName() == null ? "Jogador" : offline.getName();
            lore.add(color("&8&m--------------------"));
            lore.add(color("&7Vendedor: &f" + sellerName));
            lore.add(color("&7Preço total: &e" + money(market.getDouble(path + ".price")) + " moedas"));
            long remaining = Math.max(0L, market.getLong(path + ".expiresAt", System.currentTimeMillis() + 86400000L) - System.currentTimeMillis());
            lore.add(color("&7Expira em: &f" + (remaining / 3600000L) + "h " + ((remaining % 3600000L) / 60000L) + "min"));
            if (own) {
                lore.add(color("&cClique para cancelar e recuperar"));
                lore.add(HIDDEN + "CANCEL:" + id);
            } else {
                lore.add(color("&aClique esquerdo para comprar"));
                lore.add(HIDDEN + "BUY:" + id);
            }
            if (meta == null) meta = display.getItemMeta();
            meta.setLore(lore);
            display.setItemMeta(meta);
            inv.setItem(slot++, display);
        }

        if (slot == 0) {
            inv.setItem(22, icon(Material.BARRIER,
                own ? "&cVocê ainda não tem anúncios" : "&cNenhum anúncio nesta categoria",
                own ? List.of("&7Segure um item e use &f/ah sell <preço>") : List.of("&7Escolha outra categoria ou volte depois."),
                "EMPTY"));
        }
        inv.setItem(45, icon(Material.ARROW, "&ePágina anterior", List.of("&7Voltar uma página"), "PREV"));
        inv.setItem(49, icon(Material.BOOK, "&d&l" + (own ? "SEUS ITENS" : categoryName(category)),
            List.of("&7Página: &f" + (safePage + 1) + "&7/&f" + pages,
                "&7Anúncios: &f" + ids.size(),
                "&7Saldo: &a" + money(economy.balance(player.getUniqueId()))),
            own ? "MAIN" : "CATEGORIES"));
        inv.setItem(53, icon(Material.ARROW, "&ePróxima página", List.of("&7Avançar uma página"), "NEXT"));
        player.openInventory(inv);
    }

    private List<String> listingIds(Player player, boolean own, String category) {
        ConfigurationSection section = market.getConfigurationSection("listings");
        if (section == null) return new ArrayList<>();
        List<String> ids = new ArrayList<>(section.getKeys(false));
        ids.removeIf(id -> {
            String path = "listings." + id;
            UUID seller;
            try { seller = UUID.fromString(market.getString(path + ".seller", "")); }
            catch (IllegalArgumentException ex) { return true; }
            if (own != seller.equals(player.getUniqueId())) return true;
            ItemStack item = market.getItemStack(path + ".item");
            return item == null || item.getType().isAir()
                || (!category.equals("ALL") && !categoryOf(item).equals(category));
        });
        ids.sort(Comparator.comparingLong((String id) -> market.getLong("listings." + id + ".createdAt", 0L)).reversed());
        return ids;
    }

    private void createListing(Player player, double price) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            player.sendMessage(prefix() + color("&cSegure o item que deseja anunciar."));
            return;
        }
        if (hand.hasItemMeta() && hand.getItemMeta().getPersistentDataContainer()
            .has(protectedToolKey, PersistentDataType.STRING)) {
            player.sendMessage(prefix() + color("&cA pá de proteção não pode ser anunciada."));
            return;
        }
        if (hand.hasItemMeta() && hand.getItemMeta().getPersistentDataContainer()
            .has(rentalItemKey, PersistentDataType.STRING)) {
            player.sendMessage(prefix() + color("&cItens alugados não podem ser revendidos no mercado."));
            return;
        }
        if (hand.hasItemMeta() && hand.getItemMeta().getPersistentDataContainer()
            .has(workShovelKey, PersistentDataType.STRING)) {
            player.sendMessage(prefix() + color("&cA Pá de Obra não pode ser anunciada."));
            return;
        }
        int limit = listingLimit(player);
        int activeCount = listingIds(player, true, "ALL").size();
        if (activeCount >= limit) {
            player.sendMessage(prefix() + color("&cVocê atingiu o limite de &e" + limit + " anúncios ativos."));
            return;
        }

        String id = UUID.randomUUID().toString();
        ItemStack offered = hand.clone();
        String path = "listings." + id;
        player.getInventory().setItemInMainHand(null);
        market.set(path + ".seller", player.getUniqueId().toString());
        market.set(path + ".price", price);
        market.set(path + ".item", offered);
        long createdAt = System.currentTimeMillis();
        market.set(path + ".createdAt", createdAt);
        market.set(path + ".expiresAt", createdAt + 86400000L);
        if (!saveMarket()) {
            market.set(path, null);
            player.getInventory().setItemInMainHand(offered);
            player.sendMessage(prefix() + color("&cNão foi possível salvar o anúncio. Seu item foi devolvido."));
            return;
        }
        player.sendMessage(prefix() + color("&aAnúncio publicado por &e" + money(price) + " moedas&a."));
        player.sendMessage(prefix() + color("&7Ele já está visível em &f/ah &7→ &eSeus itens&7."));
        openListings(player, true, 0);
    }

    private void buyListing(Player buyer, String id) {
        String path = "listings." + id;
        if (!market.contains(path)) {
            buyer.sendMessage(prefix() + color("&cEste anúncio não está mais disponível."));
            return;
        }
        UUID seller;
        try { seller = UUID.fromString(market.getString(path + ".seller", "")); }
        catch (IllegalArgumentException ex) { return; }
        double price = market.getDouble(path + ".price", -1);
        ItemStack item = market.getItemStack(path + ".item");
        if (seller.equals(buyer.getUniqueId())) {
            buyer.sendMessage(prefix() + color("&cVocê não pode comprar seu próprio anúncio."));
            return;
        }
        if (item == null || item.getType().isAir() || !Double.isFinite(price) || price <= 0) {
            buyer.sendMessage(prefix() + color("&cEste anúncio está inválido."));
            return;
        }
        if (economy.balance(buyer.getUniqueId()) < price) {
            buyer.sendMessage(prefix() + color("&cSaldo insuficiente. Preço: &e" + money(price)));
            return;
        }
        if (!canFit(buyer, item)) {
            buyer.sendMessage(prefix() + color("&cLibere espaço no inventário antes de comprar."));
            return;
        }

        market.set(path, null);
        if (!saveMarket()) {
            restoreListing(id, seller, price, item);
            buyer.sendMessage(prefix() + color("&cNão foi possível reservar o anúncio. Tente novamente."));
            return;
        }
        if (!economy.transferBalance(buyer.getUniqueId(), seller, price)) {
            restoreListing(id, seller, price, item);
            buyer.sendMessage(prefix() + color("&cA transferência falhou. O anúncio foi restaurado."));
            return;
        }
        Map<Integer, ItemStack> overflow = buyer.getInventory().addItem(item.clone());
        if (!overflow.isEmpty()) {
            // A capacidade foi conferida antes; esta proteção adicional evita perder o item.
            for (ItemStack extra : overflow.values()) buyer.getWorld().dropItemNaturally(buyer.getLocation(), extra);
        }
        buyer.sendMessage(prefix() + color("&aCompra concluída! &7O vendedor recebeu &e" + money(price) + " moedas&a."));
        openListings(buyer, false, selectedPage.getOrDefault(buyer.getUniqueId(), 0));
    }

    private void cancelListing(Player seller, String id) {
        String path = "listings." + id;
        if (!market.contains(path)
            || !seller.getUniqueId().toString().equals(market.getString(path + ".seller"))) return;
        ItemStack item = market.getItemStack(path + ".item");
        if (item == null || item.getType().isAir()) return;
        if (!canFit(seller, item)) {
            seller.sendMessage(prefix() + color("&cLibere espaço no inventário para recuperar este item."));
            return;
        }
        double price = market.getDouble(path + ".price");
        market.set(path, null);
        if (!saveMarket()) {
            restoreListing(id, seller.getUniqueId(), price, item);
            seller.sendMessage(prefix() + color("&cNão foi possível cancelar. Tente novamente."));
            return;
        }
        seller.getInventory().addItem(item.clone());
        seller.sendMessage(prefix() + color("&eAnúncio cancelado. &aO item foi devolvido."));
        openListings(seller, true, selectedPage.getOrDefault(seller.getUniqueId(), 0));
    }

    private void restoreListing(String id, UUID seller, double price, ItemStack item) {
        String path = "listings." + id;
        market.set(path + ".seller", seller.toString());
        market.set(path + ".price", price);
        market.set(path + ".item", item);
        if (!market.contains(path + ".createdAt")) market.set(path + ".createdAt", System.currentTimeMillis());
        saveMarket();
    }

    private int listingLimit(Player player) {
        if (player.getName().equalsIgnoreCase("Cirilo01") || player.isOp()
            || player.hasPermission("ciriland.admin") || player.hasPermission("ciriland.rank.dono")) return 100;
        String rank=economy.storedRank(player);
        if (player.hasPermission("ciriland.rank.supervip") || rank.equals("supervip")) return 30;
        if (player.hasPermission("ciriland.rank.vip") || rank.equals("vip")) return 20;
        return 5;
    }

    private boolean canFit(Player player, ItemStack item) {
        int remaining = item.getAmount();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack == null || stack.getType().isAir()) remaining -= item.getMaxStackSize();
            else if (stack.isSimilar(item)) remaining -= Math.max(0, stack.getMaxStackSize() - stack.getAmount());
            if (remaining <= 0) return true;
        }
        return false;
    }

    private double parsePrice(String raw) {
        try {
            String value = raw.toLowerCase(java.util.Locale.ROOT).replace(",", ".").trim();
            double multiplier = 1;
            if (value.endsWith("k")) { multiplier = 1000; value = value.substring(0, value.length() - 1); }
            else if (value.endsWith("m")) { multiplier = 1000000; value = value.substring(0, value.length() - 1); }
            return Double.parseDouble(value) * multiplier;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private String categoryOf(ItemStack item) {
        Material m = item.getType();
        String n = m.name();
        if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS")
            || n.endsWith("_BOOTS") || n.equals("ELYTRA") || n.equals("TURTLE_HELMET")) return "ARMOR";
        if (n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL")
            || n.endsWith("_HOE") || n.equals("SHEARS") || n.equals("FISHING_ROD")
            || n.equals("FLINT_AND_STEEL") || n.equals("BRUSH") || n.equals("LEAD")
            || n.equals("COMPASS") || n.equals("CLOCK")) return "TOOLS";
        if (n.endsWith("_SWORD") || n.equals("BOW") || n.equals("CROSSBOW")
            || n.equals("TRIDENT") || n.equals("MACE") || n.equals("SHIELD") || n.endsWith("_SPEAR")) return "PVP";
        if (m.isEdible()) return "FOOD";
        if (n.equals("ENDER_PEARL") || n.equals("ENDER_EYE") || n.equals("ENDER_CHEST")
            || n.equals("SHULKER_SHELL") || n.equals("TOTEM_OF_UNDYING") || n.equals("BUNDLE")
            || n.equals("SPAWN_EGG") || n.equals("NETHER_STAR") || n.equals("BEACON")) return "MISC";
        if (n.contains("WOOL") || n.contains("CARPET") || n.contains("BANNER") || n.contains("CANDLE")
            || n.contains("FLOWER") || n.contains("GLASS") || n.contains("LANTERN") || n.contains("POT")
            || n.equals("PAINTING") || n.equals("ITEM_FRAME") || n.equals("GLOW_ITEM_FRAME")) return "DECOR";
        if (m.isBlock()) return "BLOCKS";
        if (n.endsWith("_INGOT") || n.endsWith("_NUGGET") || n.endsWith("_ORE")
            || n.startsWith("RAW_") || n.equals("DIAMOND") || n.equals("EMERALD")
            || n.equals("REDSTONE") || n.equals("LAPIS_LAZULI") || n.equals("COAL")
            || n.equals("QUARTZ") || n.equals("AMETHYST_SHARD") || n.equals("ANCIENT_DEBRIS")) return "RESOURCES";
        return "MISC";
    }

    private String categoryName(String category) {
        return switch (category) {
            case "ARMOR" -> "Armaduras";
            case "TOOLS" -> "Utensílios";
            case "PVP" -> "Itens de PvP";
            case "BLOCKS" -> "Blocos";
            case "MISC" -> "Miscelânea";
            case "FOOD" -> "Comida";
            case "RESOURCES" -> "Recursos";
            case "DECOR" -> "Decoração";
            default -> "Todos";
        };
    }

    private ItemStack icon(Material material, String name, List<String> lore, String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        List<String> lines = new ArrayList<>();
        for (String line : lore) lines.add(color(line));
        lines.add(HIDDEN + action);
        meta.setLore(lines);
        item.setItemMeta(meta);
        return item;
    }

    private void frame(Inventory inv) {
        ItemStack pane = icon(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), "FRAME");
        for (int i = 0; i < inv.getSize(); i++) {
            int row = i / 9, col = i % 9;
            int rows = inv.getSize() / 9;
            if ((row == 0 || row == rows - 1 || col == 0 || col == 8) && inv.getItem(i) == null)
                inv.setItem(i, pane.clone());
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!title.equals(MAIN) && !title.equals(CATEGORIES)
            && !title.equals(BUY_LISTINGS) && !title.equals(MY_LISTINGS)) return;
        event.setCancelled(true);
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= event.getView().getTopInventory().getSize()) return;
        ItemStack clicked = event.getCurrentItem();
        String action = readAction(clicked);

        if (title.equals(MAIN)) {
            if (action.equals("BUY")) openCategories(player);
            else if (action.equals("MINE")) openListings(player, true, 0);
            else if (action.equals("HELP")) player.sendMessage(prefix() + color("&eAnuncie segurando um item: &f/ah sell <preço>"));
            return;
        }

        if (title.equals(CATEGORIES)) {
            if (action.startsWith("CAT:")) {
                selectedCategory.put(player.getUniqueId(), action.substring(4));
                openListings(player, false, 0);
            } else if (action.equals("BACK")) openMain(player);
            return;
        }

        boolean own = title.equals(MY_LISTINGS);
        int page = selectedPage.getOrDefault(player.getUniqueId(), 0);
        if (raw == 45) { openListings(player, own, page - 1); return; }
        if (raw == 49) { if (own) openMain(player); else openCategories(player); return; }
        if (raw == 53) { openListings(player, own, page + 1); return; }
        if (own && action.startsWith("CANCEL:")) cancelListing(player, action.substring(7));
        else if (!own && action.startsWith("BUY:")) {
            if (!event.isLeftClick()) {
                player.sendMessage(prefix() + color("&7Clique esquerdo para comprar este anúncio."));
                return;
            }
            buyListing(player, action.substring(4));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        String title = event.getView().getTitle();
        if (title.equals(MAIN) || title.equals(CATEGORIES)
            || title.equals(BUY_LISTINGS) || title.equals(MY_LISTINGS)) event.setCancelled(true);
    }

    private String readAction(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return "";
        return item.getItemMeta().getLore().stream().filter(line -> line.startsWith(HIDDEN))
            .map(line -> line.substring(HIDDEN.length())).findFirst().orElse("");
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> deliverReturns(event.getPlayer()));
    }

    private void expireListings() {
        ConfigurationSection section = market.getConfigurationSection("listings");
        if (section == null) return;
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (String id : new ArrayList<>(section.getKeys(false))) {
            String path = "listings." + id;
            long created = market.getLong(path + ".createdAt", now);
            long expires = market.getLong(path + ".expiresAt", created + 86400000L);
            if (!market.contains(path + ".expiresAt")) {
                market.set(path + ".createdAt", created);
                market.set(path + ".expiresAt", expires);
                changed = true;
            }
            if (now < expires) continue;
            ItemStack item = market.getItemStack(path + ".item");
            String rawSeller = market.getString(path + ".seller", "");
            if (item != null && !item.getType().isAir()) {
                try {
                    UUID seller = UUID.fromString(rawSeller);
                    List<ItemStack> returned = new ArrayList<>(market.getList("returns." + seller, List.of()).stream()
                        .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
                    returned.add(item.clone());
                    market.set("returns." + seller, returned);
                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning("Anúncio expirado com UUID de vendedor inválido: " + id);
                }
            }
            market.set(path, null);
            changed = true;
        }
        if (changed) saveMarket();
        for (Player online : Bukkit.getOnlinePlayers()) deliverReturns(online);
    }

    private void deliverReturns(Player player) {
        String key = "returns." + player.getUniqueId();
        List<?> raw = market.getList(key);
        if (raw == null || raw.isEmpty()) return;
        org.bukkit.inventory.Inventory simulation = Bukkit.createInventory(null, 36);
        ItemStack[] originalContents = player.getInventory().getStorageContents();
        ItemStack[] simulatedContents = new ItemStack[originalContents.length];
        for (int i = 0; i < originalContents.length; i++)
            simulatedContents[i] = originalContents[i] == null ? null : originalContents[i].clone();
        simulation.setStorageContents(simulatedContents);

        List<ItemStack> remaining = new ArrayList<>();
        int deliveredStacks = 0;
        for (Object value : raw) {
            if (!(value instanceof ItemStack item) || item.getType().isAir()) continue;
            Map<Integer, ItemStack> overflow = simulation.addItem(item.clone());
            if (overflow.isEmpty()) deliveredStacks++;
            else remaining.addAll(overflow.values());
        }
        if (remaining.isEmpty()) market.set(key, null);
        else market.set(key, remaining);
        if (!saveMarket()) return;
        player.getInventory().setStorageContents(simulation.getStorageContents());
        if (deliveredStacks > 0)
            player.sendMessage(prefix() + color("&aVocê recebeu &f" + deliveredStacks + " &apilha(s) de anúncios expirados. Use &f/ah coletar &ase precisar retirar o restante."));
    }

    private boolean saveMarket() {
        try { market.save(marketFile); return true; }
        catch (Exception ex) {
            plugin.getLogger().severe("Não foi possível salvar market.yml: " + ex.getMessage());
            return false;
        }
    }

    private String prefix() {
        return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private String money(double value) {
        return String.format(java.util.Locale.US, "%.2f", value);
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
