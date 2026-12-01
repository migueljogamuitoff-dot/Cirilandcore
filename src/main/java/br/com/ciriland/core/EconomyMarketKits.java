package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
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
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

public final class EconomyMarketKits implements Listener {
    private final CirilandCore plugin;
    private final File economyFile, marketFile;
    private YamlConfiguration economy, market;
    private static final String SHOP = color("&8✦ &5The World SMP &8- &dLoja");
    private static final String MARKET = color("&8✦ &5The World SMP &8- &dMercado");
    private static final String KIT_TITLE = color("&8✦ &5The World SMP &8- &dCentral de Kits");
    private final NamespacedKey claimShovelKey;
    private static final String TAG = color("&0CIRILAND_");

    public EconomyMarketKits(CirilandCore plugin) {
        this.plugin = plugin;
        this.claimShovelKey = new NamespacedKey(plugin, "claim_selection_tool");
        economyFile = new File(plugin.getDataFolder(), "economy.yml");
        marketFile = new File(plugin.getDataFolder(), "market.yml");
        economy = YamlConfiguration.loadConfiguration(economyFile);
        market = YamlConfiguration.loadConfiguration(marketFile);
    }

    public boolean command(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("money") || name.equals("saldo")) {
            if (!(sender instanceof Player p)) return true;
            p.sendMessage(prefix() + color("&aSeu saldo: &e") + balance(p.getUniqueId()) + " moedas.");
            return true;
        }
        if (name.equals("pay")) {
            if (!(sender instanceof Player p)) return true;
            if (args.length != 2) { p.sendMessage(prefix() + color("&cUse /pay <jogador> <valor>.")); return true; }
            Player target = Bukkit.getPlayerExact(args[0]);
            double amount;
            try { amount = Double.parseDouble(args[1]); } catch (NumberFormatException ex) { amount = -1; }
            if (target == null || !Double.isFinite(amount) || amount <= 0 || amount > 100000000
                || target.equals(p) || balance(p.getUniqueId()) < amount) {
                p.sendMessage(prefix() + color("&cTransferência inválida, jogador offline ou saldo insuficiente."));
                return true;
            }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - amount);
            setBalance(target.getUniqueId(), balance(target.getUniqueId()) + amount);
            if (!saveChecked(economy, economyFile)) {
                setBalance(p.getUniqueId(), balance(p.getUniqueId()) + amount);
                setBalance(target.getUniqueId(), balance(target.getUniqueId()) - amount);
                p.sendMessage(prefix() + color("&cNão foi possível salvar a transferência."));
                return true;
            }
            p.sendMessage(prefix() + color("&aVocê enviou &e") + amount + " moedas &apara &f" + target.getName() + ".");
            target.sendMessage(prefix() + color("&aVocê recebeu &e") + amount + " moedas &ade &f" + p.getName() + ".");
            return true;
        }
        if (name.equals("baltop")) {
            if (!(sender instanceof Player p)) return true;
            List<String> lines = new ArrayList<>();
            if (economy.getConfigurationSection("balances") != null) {
                for (String id : economy.getConfigurationSection("balances").getKeys(false)) {
                    try { lines.add(id + "|" + economy.getDouble("balances." + id)); } catch (Exception ignored) { }
                }
            }
            lines.sort((a,b) -> Double.compare(Double.parseDouble(b.substring(b.indexOf('|')+1)), Double.parseDouble(a.substring(a.indexOf('|')+1))));
            p.sendMessage(prefix() + color("&6&lTOP ECONOMIA"));
            for (int i=0; i<Math.min(10, lines.size()); i++) {
                String[] parts=lines.get(i).split("\\|",2);
                String nick=Bukkit.getOfflinePlayer(UUID.fromString(parts[0])).getName();
                p.sendMessage(prefix() + color("&e#") + (i+1) + " &f" + (nick==null?"Jogador":nick) + " &7- &a" + parts[1]);
            }
            return true;
        }
        if (name.equals("loja")) {
            if (sender instanceof Player p) openShop(p);
            return true;
        }
        if (name.equals("sell") || name.equals("vender")) {
            if (sender instanceof Player p) sellHand(p);
            return true;
        }
        if (name.equals("mercado")) {
            if (!(sender instanceof Player p)) return true;
            if (args.length >= 2 && args[0].equalsIgnoreCase("vender")) {
                try { createListing(p, Double.parseDouble(args[1])); }
                catch (NumberFormatException ex) { p.sendMessage(prefix() + color("&cUse /mercado vender <preço>.")); }
            } else if (args.length >= 1 && args[0].equalsIgnoreCase("meus")) {
                openMarket(p, true);
            } else openMarket(p, false);
            return true;
        }
        if (name.equals("kit")) {
            if (sender instanceof Player p) {
                if (args.length == 0) openKitMenu(p);
                else giveKit(p, args);
            }
            return true;
        }
        return false;
    }

    private void openShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, SHOP);
        int slot = 10;
        org.bukkit.configuration.ConfigurationSection shopItems = plugin.getConfig().getConfigurationSection("shop.items");
        if (shopItems == null) {
            p.sendMessage(prefix() + color("&cA loja ainda não foi configurada."));
            return;
        }
        for (String key : shopItems.getKeys(false)) {
            Material mat = Material.matchMaterial(plugin.getConfig().getString("shop.items." + key + ".material", "STONE"));
            if (mat == null) continue;
            int amount = plugin.getConfig().getInt("shop.items." + key + ".amount", 1);
            double price = plugin.getConfig().getDouble("shop.items." + key + ".price", 10);
            ItemStack item = new ItemStack(mat, Math.max(1, Math.min(amount, mat.getMaxStackSize())));
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(color("&f" + key.replace('_', ' ')));
            meta.setLore(List.of(color("&7Preço: &e" + price + " moedas"), TAG + "SHOP:" + key));
            item.setItemMeta(meta);
            inv.setItem(slot++, item);
            if (slot == 17 || slot == 26 || slot == 35 || slot == 44) slot += 2;
            if (slot >= 53) break;
        }
        decorateFrame(inv);
        inv.setItem(4, named(Material.NETHER_STAR, "&d&lTHE WORLD SMP", List.of("&7Compre itens usando suas moedas")));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Clique para fechar a loja")));
        p.openInventory(inv);
    }

    private void sellHand(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(prefix() + color("&cSegure o item que deseja vender.")); return; }
        String key = hand.getType().name();
        double unit = plugin.getConfig().getDouble("sell-prices." + key, 0);
        if (unit <= 0) { p.sendMessage(prefix() + color("&cEsse item não pode ser vendido.")); return; }
        int amount = hand.getAmount();
        double total = unit * amount;
        ItemStack sold = hand.clone();
        p.getInventory().setItemInMainHand(null);
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) + total);
        if (!saveChecked(economy, economyFile)) {
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - total);
            p.getInventory().setItemInMainHand(sold);
            p.sendMessage(prefix() + color("&cFalha ao salvar a venda. Seus itens foram devolvidos."));
            return;
        }
        p.sendMessage(prefix() + color("&aVocê vendeu &f") + amount + "x " + key + " &apor &e" + total + " moedas.");
    }

    private void openMarket(Player p, boolean own) {
        Inventory inv = Bukkit.createInventory(null, 54, MARKET);
        int slot = 0;
        for (String id : market.getConfigurationSection("listings") == null ? List.<String>of() : market.getConfigurationSection("listings").getKeys(false)) {
            String path = "listings." + id;
            UUID seller;
            try { seller = UUID.fromString(market.getString(path + ".seller")); } catch (Exception ex) { continue; }
            if (own && !seller.equals(p.getUniqueId())) continue;
            if (!own && seller.equals(p.getUniqueId())) continue;
            ItemStack item = market.getItemStack(path + ".item");
            if (item == null) continue;
            ItemStack display = item.clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(color("&7Vendedor: &f" + Bukkit.getOfflinePlayer(seller).getName()));
            lore.add(color("&7Preço: &e" + market.getDouble(path + ".price") + " moedas"));
            lore.add(TAG + "MARKET:" + id);
            meta.setLore(lore); display.setItemMeta(meta);
            if (slot < 54) inv.setItem(slot++, display);
        }
        if (slot == 0) inv.setItem(22, named(Material.BARRIER, "&cNenhum anúncio encontrado", List.of("&7Use /mercado vender <preço>.")));
        p.openInventory(inv);
    }

    private void createListing(Player p, double price) {
        if (price <= 0 || price > 100000000) { p.sendMessage(prefix() + color("&cPreço inválido.")); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(prefix() + color("&cSegure o item que deseja anunciar.")); return; }
        String id = UUID.randomUUID().toString();
        ItemStack offered = hand.clone();
        // Remove primeiro do inventário para evitar duplicação em queda durante a gravação.
        p.getInventory().setItemInMainHand(null);
        market.set("listings." + id + ".seller", p.getUniqueId().toString());
        market.set("listings." + id + ".price", price);
        market.set("listings." + id + ".item", offered);
        if (!saveChecked(market, marketFile)) {
            market.set("listings." + id, null);
            p.getInventory().setItemInMainHand(offered);
            p.sendMessage(prefix() + color("&cNão foi possível salvar o anúncio. Seu item foi devolvido."));
            return;
        }
        p.sendMessage(prefix() + color("&aAnúncio publicado no mercado por &e") + price + " moedas&a.");
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();
        if (!title.equals(SHOP) && !title.equals(MARKET) && !title.equals(KIT_TITLE)) return;
        e.setCancelled(true);
        if (title.equals(SHOP) && e.getRawSlot() == 53) {
            p.closeInventory();
            return;
        }
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
        String tag = clicked.getItemMeta().getLore().stream().filter(s -> s.startsWith(TAG)).findFirst().orElse("");
        if (title.equals(KIT_TITLE) && tag.startsWith(TAG + "KIT:")) {
            String kit = tag.substring((TAG + "KIT:").length());
            giveKit(p, new String[]{kit});
            return;
        }
        if (title.equals(SHOP) && tag.startsWith(TAG + "SHOP:")) {
            String key = tag.substring((TAG + "SHOP:").length());
            String path = "shop.items." + key;
            Material mat = Material.matchMaterial(plugin.getConfig().getString(path + ".material", "STONE"));
            int amount = plugin.getConfig().getInt(path + ".amount", 1);
            double price = plugin.getConfig().getDouble(path + ".price", 10);
            if (mat == null || balance(p.getUniqueId()) < price) { p.sendMessage(prefix() + color("&cSaldo insuficiente.")); return; }
            ItemStack purchase = new ItemStack(mat, Math.max(1, Math.min(amount, mat.getMaxStackSize())));
            if (!canFit(p, purchase)) { p.sendMessage(prefix() + color("&cNão há espaço suficiente no inventário.")); return; }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - price);
            if (!saveChecked(economy, economyFile)) {
                setBalance(p.getUniqueId(), balance(p.getUniqueId()) + price);
                p.sendMessage(prefix() + color("&cFalha ao salvar a compra."));
                return;
            }
            p.getInventory().addItem(purchase);
            p.sendMessage(prefix() + color("&aCompra realizada!"));
        } else if (title.equals(MARKET) && tag.startsWith(TAG + "MARKET:")) {
            String id = tag.substring((TAG + "MARKET:").length());
            String path = "listings." + id;
            if (!market.contains(path)) return;
            UUID seller;
            try { seller = UUID.fromString(market.getString(path + ".seller")); } catch (Exception ex) { return; }
            double price = market.getDouble(path + ".price");
            ItemStack item = market.getItemStack(path + ".item");
            if (seller.equals(p.getUniqueId()) || item == null || balance(p.getUniqueId()) < price || !canFit(p, item)) {
                p.sendMessage(prefix() + color("&cNão foi possível comprar este anúncio.")); return;
            }
            // Remove o anúncio e persiste antes de transferir saldo/item para impedir recompra após crash.
            market.set(path, null);
            if (!saveChecked(market, marketFile)) {
                market.set(path + ".seller", seller.toString());
                market.set(path + ".price", price);
                market.set(path + ".item", item);
                p.sendMessage(prefix() + color("&cFalha ao concluir a compra. Tente novamente."));
                return;
            }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - price);
            setBalance(seller, balance(seller) + price);
            if (!saveChecked(economy, economyFile)) {
                setBalance(p.getUniqueId(), balance(p.getUniqueId()) + price);
                setBalance(seller, balance(seller) - price);
                saveChecked(economy, economyFile);
                market.set(path + ".seller", seller.toString());
                market.set(path + ".price", price);
                market.set(path + ".item", item);
                saveChecked(market, marketFile);
                p.sendMessage(prefix() + color("&cFalha ao salvar a economia. A compra foi cancelada."));
                return;
            }
            p.getInventory().addItem(item);
            p.sendMessage(prefix() + color("&aItem comprado com sucesso!"));
            openMarket(p, false);
        }
    }

    private void giveKit(Player p, String[] args) {
        if (args.length == 0) { openKitMenu(p); return; }
        String kit = args[0].toLowerCase();
        String permission = switch (kit) {
            case "inicial", "comida", "protecao" -> "ciriland.kit." + kit;
            case "vip" -> "ciriland.rank.vip";
            case "supervip" -> "ciriland.rank.supervip";
            case "mvp" -> "ciriland.rank.mvp";
            case "admin" -> "ciriland.kit.admin";
            case "dono" -> "ciriland.kit.dono";
            default -> null;
        };
        if (permission == null) { p.sendMessage(prefix() + color("&cKit não encontrado.")); return; }
        if (!p.hasPermission(permission)) { p.sendMessage(prefix() + color("&cVocê não tem acesso a esse kit.")); return; }
        long cooldown = plugin.getConfig().getLong("kits.cooldown-seconds", 86400);
        String cooldownPath = "kit-cooldowns." + p.getUniqueId() + "." + kit;
        long now = System.currentTimeMillis() / 1000L;
        long next = economy.getLong(cooldownPath, 0);
        if (now < next) {
            long remaining = next - now;
            p.sendMessage(prefix() + color("&cAguarde ") + (remaining / 3600) + "h " + ((remaining % 3600) / 60) + "m para pegar este kit novamente.");
            return;
        }
        switch (kit) {
            case "inicial" -> { give(p, Material.STONE_SWORD, 1); give(p, Material.STONE_PICKAXE, 1); give(p, Material.STONE_AXE, 1); give(p, Material.BREAD, 16); }
            case "comida" -> { give(p, Material.COOKED_BEEF, 32); give(p, Material.GOLDEN_CARROT, 16); }
            case "protecao" -> { p.getInventory().addItem(createProtectionShovel()); }
            case "vip" -> { give(p, Material.IRON_INGOT, 32); give(p, Material.GOLDEN_APPLE, 2); give(p, Material.DIAMOND, 4); }
            case "supervip" -> { give(p, Material.GOLD_INGOT, 32); give(p, Material.GOLDEN_APPLE, 4); give(p, Material.DIAMOND, 8); give(p, Material.ENDER_PEARL, 8); }
            case "mvp" -> { give(p, Material.DIAMOND, 16); give(p, Material.EXPERIENCE_BOTTLE, 32); give(p, Material.ENCHANTED_GOLDEN_APPLE, 1); }
            case "admin" -> { give(p, Material.DIAMOND_BLOCK, 8); give(p, Material.NETHERITE_INGOT, 2); }
            case "dono" -> { give(p, Material.NETHERITE_BLOCK, 4); give(p, Material.BEACON, 1); }
        }
        economy.set(cooldownPath, now + cooldown);
        save(economy, economyFile);
        p.sendMessage(prefix() + color("&aKit &f") + kit + " &arecebido!");
    }

    private void openKitMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, KIT_TITLE);
        inv.setItem(10, kitIcon(Material.CHEST, "inicial", "&aKit Inicial", "&7Ferramentas básicas e pão"));
        inv.setItem(11, kitIcon(Material.COOKED_BEEF, "comida", "&6Kit Comida", "&7Alimentos para sua jornada"));
        inv.setItem(12, kitIcon(Material.GOLDEN_SHOVEL, "protecao", "&bKit Proteção", "&7Pá especial para selecionar terrenos"));
        inv.setItem(14, kitIcon(Material.IRON_INGOT, "vip", "&eKit VIP", "&7Recompensas VIP"));
        inv.setItem(15, kitIcon(Material.GOLD_INGOT, "supervip", "&6Kit SuperVIP", "&7Recompensas SuperVIP"));
        inv.setItem(16, kitIcon(Material.DIAMOND, "mvp", "&bKit MVP", "&7Recompensas MVP"));
        inv.setItem(22, kitIcon(Material.NETHERITE_BLOCK, "admin", "&cKit Admin", "&7Acesso administrativo"));
        inv.setItem(26, kitIcon(Material.BEACON, "dono", "&dKit Dono", "&7Kit exclusivo do dono"));
        decorateFrame(inv);
        p.openInventory(inv);
    }

    private void decorateFrame(Inventory inv) {
        ItemStack pane = named(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of());
        int size = inv.getSize();
        int columns = 9;
        for (int slot = 0; slot < size; slot++) {
            int row = slot / columns, col = slot % columns;
            boolean edge = row == 0 || col == 0 || col == 8 || slot >= size - columns;
            if (edge && inv.getItem(slot) == null) inv.setItem(slot, pane.clone());
        }
    }

    private ItemStack kitIcon(Material material, String kit, String name, String description) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setLore(List.of(color(description), color("&7Clique para resgatar"), TAG + "KIT:" + kit));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createProtectionShovel() {
        ItemStack shovel = new ItemStack(Material.GOLDEN_SHOVEL);
        ItemMeta meta = shovel.getItemMeta();
        meta.setDisplayName(color("&b&lPÁ DE PROTEÇÃO"));
        meta.setLore(List.of(
            color("&8THE WORLD SMP • FERRAMENTA DE TERRENO"),
            color("&7Clique esquerdo: &fmarcar Ponto 1"),
            color("&7Clique direito: &fmarcar Ponto 2"),
            color("&eDepois use &f/terreno criar"),
            color("&8Pode renomear na bigorna sem perder a função")
        ));
        meta.getPersistentDataContainer().set(claimShovelKey, PersistentDataType.STRING, "ciriland_claim_tool_v1");
        shovel.setItemMeta(meta);
        return shovel;
    }

    private boolean canFit(Player p, ItemStack item) {
        int remaining = item.getAmount();
        for (ItemStack content : p.getInventory().getStorageContents()) {
            if (content == null || content.getType().isAir()) {
                remaining -= item.getMaxStackSize();
            } else if (content.isSimilar(item)) {
                remaining -= Math.max(0, content.getMaxStackSize() - content.getAmount());
            }
            if (remaining <= 0) return true;
        }
        return remaining <= 0;
    }
    private void give(Player p, Material m, int amount) {
        ItemStack item = new ItemStack(m, amount);
        java.util.Map<Integer, ItemStack> leftovers = p.getInventory().addItem(item);
        for (ItemStack leftover : leftovers.values()) p.getWorld().dropItemNaturally(p.getLocation(), leftover);
    }
    private ItemStack named(Material m, String name, List<String> lore) { ItemStack i=new ItemStack(m); ItemMeta meta=i.getItemMeta(); meta.setDisplayName(color(name)); meta.setLore(lore.stream().map(EconomyMarketKits::color).toList()); i.setItemMeta(meta); return i; }
    double balance(UUID id) { return economy.getDouble("balances." + id, 0); }
    private void addBalance(UUID id, double amount) { economy.set("balances." + id, Math.max(0, balance(id) + amount)); save(economy, economyFile); }
    private void setBalance(UUID id, double amount) { economy.set("balances." + id, Math.max(0, amount)); }
    private boolean saveChecked(YamlConfiguration y, File f) {
        try { y.save(f); return true; }
        catch (Exception ex) { plugin.getLogger().severe("Falha ao salvar " + f.getName() + ": " + ex.getMessage()); return false; }
    }
    private void save(YamlConfiguration y, File f) { saveChecked(y, f); }
    private String prefix() { return color(plugin.getConfig().getString("messages.prefix", "&8[&5Ciriland&8] &r")); }
    private static String color(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }
}
