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
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

public final class EconomyMarketKits implements Listener {
    private final CirilandCore plugin;
    private final File economyFile, marketFile;
    private YamlConfiguration economy, market;
    private static final String SHOP = color("&8✦ &5Ciriland &8- &dLoja");
    private static final String MARKET = color("&8✦ &5Ciriland &8- &dMercado");
    private static final String SELL = color("&8✦ &5Ciriland &8- &dVender itens");
    private static final String TAG = color("&0CIRILAND_");

    public EconomyMarketKits(CirilandCore plugin) {
        this.plugin = plugin;
        economyFile = new File(plugin.getDataFolder(), "economy.yml");
        marketFile = new File(plugin.getDataFolder(), "market.yml");
        economy = YamlConfiguration.loadConfiguration(economyFile);
        market = YamlConfiguration.loadConfiguration(marketFile);
        initializePrices();
    }

    public boolean command(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("money") || name.equals("saldo")) {
            if (!(sender instanceof Player p)) return true;
            p.sendMessage(prefix() + "&aSeu saldo: &e" + balance(p.getUniqueId()) + " moedas.");
            return true;
        }
        if (name.equals("pay")) {
            if (!(sender instanceof Player p)) return true;
            if (args.length != 2) { p.sendMessage(prefix() + "&cUse /pay <jogador> <valor>."); return true; }
            Player target = Bukkit.getPlayerExact(args[0]);
            double amount;
            try { amount = Double.parseDouble(args[1]); } catch (NumberFormatException ex) { amount = -1; }
            if (target == null || !Double.isFinite(amount) || amount <= 0 || amount > 100000000
                || target.equals(p) || balance(p.getUniqueId()) < amount) {
                p.sendMessage(prefix() + "&cTransferência inválida, jogador offline ou saldo insuficiente.");
                return true;
            }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - amount);
            setBalance(target.getUniqueId(), balance(target.getUniqueId()) + amount);
            if (!saveChecked(economy, economyFile)) {
                setBalance(p.getUniqueId(), balance(p.getUniqueId()) + amount);
                setBalance(target.getUniqueId(), balance(target.getUniqueId()) - amount);
                p.sendMessage(prefix() + "&cNão foi possível salvar a transferência.");
                return true;
            }
            p.sendMessage(prefix() + "&aVocê enviou &e" + amount + " moedas &apara &f" + target.getName() + ".");
            target.sendMessage(prefix() + "&aVocê recebeu &e" + amount + " moedas &ade &f" + p.getName() + ".");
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
            p.sendMessage(prefix() + "&6&lTOP ECONOMIA");
            for (int i=0; i<Math.min(10, lines.size()); i++) {
                String[] parts=lines.get(i).split("\\|",2);
                String nick=Bukkit.getOfflinePlayer(UUID.fromString(parts[0])).getName();
                p.sendMessage(prefix() + "&e#" + (i+1) + " &f" + (nick==null?"Jogador":nick) + " &7- &a" + parts[1]);
            }
            return true;
        }
        if (name.equals("loja")) {
            if (sender instanceof Player p) openShop(p, 0);
            return true;
        }
        if (name.equals("sell") || name.equals("vender")) {
            if (sender instanceof Player p) openSell(p);
            return true;
        }
        if (name.equals("mercado")) {
            if (!(sender instanceof Player p)) return true;
            if (args.length >= 2 && args[0].equalsIgnoreCase("vender")) {
                try { createListing(p, Double.parseDouble(args[1])); }
                catch (NumberFormatException ex) { p.sendMessage(prefix() + "&cUse /mercado vender <preço>."); }
            } else if (args.length >= 1 && args[0].equalsIgnoreCase("meus")) {
                openMarket(p, true);
            } else openMarket(p, false);
            return true;
        }
        if (name.equals("kit")) {
            if (sender instanceof Player p) giveKit(p, args);
            return true;
        }
        return false;
    }


    private void initializePrices() {
        boolean changed = false;
        for (Material m : Material.values()) {
            if (!m.isItem() || m.isAir()) continue;
            if (!plugin.getConfig().contains("shop.prices." + m.name())) {
                plugin.getConfig().set("shop.prices." + m.name(), defaultPrice(m)); changed = true;
            }
            if (!plugin.getConfig().contains("sell-prices." + m.name())) {
                plugin.getConfig().set("sell-prices." + m.name(), Math.max(0.1, defaultPrice(m) * 0.35)); changed = true;
            }
        }
        if (changed) plugin.saveConfig();
    }

    private double defaultPrice(Material m) {
        String n = m.name();
        if (n.contains("NETHERITE") || n.contains("ELYTRA") || n.contains("DRAGON_EGG") || n.contains("TOTEM") || n.contains("BEACON") || n.contains("ENCHANTED_GOLDEN_APPLE")) return 25000;
        if (n.contains("DIAMOND") || n.contains("EMERALD") || n.contains("ANCIENT_DEBRIS") || n.contains("SHULKER") || n.contains("TRIDENT") || n.contains("HEAVY_CORE")) return 2500;
        if (n.contains("GOLD") || n.contains("IRON") || n.contains("EXPERIENCE") || n.contains("ENDER")) return 350;
        if (n.contains("SPAWN_EGG") || n.contains("COMMAND") || n.contains("BARRIER") || n.contains("BEDROCK")) return 50000;
        if (n.contains("LOG") || n.contains("PLANK") || n.contains("STONE") || n.contains("WOOD")) return 12;
        if (n.contains("BEEF") || n.contains("PORK") || n.contains("CHICKEN") || n.contains("BREAD") || n.contains("CARROT") || n.contains("POTATO")) return 18;
        if (n.contains("SWORD") || n.contains("PICKAXE") || n.contains("AXE") || n.contains("HELMET") || n.contains("CHESTPLATE") || n.contains("LEGGINGS") || n.contains("BOOTS")) return 900;
        if (m == Material.ENCHANTED_BOOK) return 5000;
        return 35;
    }

    private double shopPrice(Material m) {
        return Math.max(0.01, plugin.getConfig().getDouble("shop.prices." + m.name(), defaultPrice(m)));
    }
    private double sellPrice(Material m) {
        return Math.max(0, plugin.getConfig().getDouble("sell-prices." + m.name(), Math.max(0.1, defaultPrice(m) * 0.35)));
    }

    private void openShop(Player p, int page) {
        List<Material> all = new ArrayList<>();
        for (Material m : Material.values()) if (m.isItem() && !m.isAir()) all.add(m);
        all.sort((x,y) -> x.name().compareTo(y.name()));
        int pages = Math.max(1, (all.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Inventory inv = Bukkit.createInventory(null, 54, SHOP + " &8(" + (page + 1) + "/" + pages + ")");
        int end = Math.min(all.size(), (page + 1) * 45);
        for (int i = page * 45; i < end; i++) {
            Material m = all.get(i);
            ItemStack item = new ItemStack(m);
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(color("&f" + m.name().replace('_', ' ').toLowerCase()));
            meta.setLore(List.of(color("&7Preço: &e" + shopPrice(m) + " moedas"), color("&aClique para comprar"), TAG + "CATALOG:" + m.name()));
            item.setItemMeta(meta);
            inv.setItem(i - page * 45, item);
        }
        if (page > 0) inv.setItem(45, named(Material.ARROW, "&ePágina anterior", List.of("&7Voltar")));
        inv.setItem(49, named(Material.BOOK, "&dCatálogo", List.of("&7" + all.size() + " itens disponíveis")));
        if (page + 1 < pages) inv.setItem(53, named(Material.ARROW, "&ePróxima página", List.of("&7Avançar")));
        p.openInventory(inv);
    }

    private void openSell(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, SELL);
        ItemStack[] contents = p.getInventory().getStorageContents();
        int shown = 0;
        for (int slot = 0; slot < contents.length && shown < 45; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType().isAir()) continue;
            ItemStack display = stack.clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(color("&7Valor da pilha: &e" + (sellPrice(stack.getType()) * stack.getAmount()) + " moedas"));
            lore.add(color("&aClique para vender a pilha"));
            lore.add(TAG + "SELL:" + slot);
            meta.setLore(lore); display.setItemMeta(meta);
            inv.setItem(shown++, display);
        }
        if (shown == 0) inv.setItem(22, named(Material.BARRIER, "&cInventário vazio", List.of("&7Não há itens para vender.")));
        p.openInventory(inv);
    }

    private void sellSlot(Player p, int slot) {
        ItemStack[] contents = p.getInventory().getStorageContents();
        if (slot < 0 || slot >= contents.length) return;
        ItemStack stack = contents[slot];
        if (stack == null || stack.getType().isAir()) return;
        double unit = sellPrice(stack.getType());
        if (unit <= 0) { p.sendMessage(prefix() + "&cEste item não pode ser vendido."); return; }
        ItemStack backup = stack.clone();
        double total = unit * backup.getAmount();
        p.getInventory().setItem(slot, null);
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) + total);
        if (!saveChecked(economy, economyFile)) {
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - total);
            p.getInventory().setItem(slot, backup);
            p.sendMessage(prefix() + "&cFalha ao salvar. Item devolvido."); return;
        }
        p.sendMessage(prefix() + "&aVenda concluída: &e" + total + " moedas.");
        openSell(p);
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
        if (price <= 0 || price > 100000000) { p.sendMessage(prefix() + "&cPreço inválido."); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(prefix() + "&cSegure o item que deseja anunciar."); return; }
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
            p.sendMessage(prefix() + "&cNão foi possível salvar o anúncio. Seu item foi devolvido.");
            return;
        }
        p.sendMessage(prefix() + "&aAnúncio publicado no mercado por &e" + price + " moedas&a.");
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();
        if (title.equals(SELL)) {
            e.setCancelled(true);
            ItemStack item = e.getCurrentItem();
            if (e.getRawSlot() < 0 || e.getRawSlot() >= e.getView().getTopInventory().getSize() || item == null || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return;
            String sellTag = item.getItemMeta().getLore().stream().filter(x -> x.startsWith(TAG + "SELL:")).findFirst().orElse("");
            if (sellTag.startsWith(TAG + "SELL:")) try { sellSlot(p, Integer.parseInt(sellTag.substring((TAG + "SELL:").length()))); } catch (NumberFormatException ignored) {}
            return;
        }
        if (!title.startsWith(SHOP) && !title.equals(MARKET)) return;
        e.setCancelled(true);
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
        String tag = clicked.getItemMeta().getLore().stream().filter(s -> s.startsWith(TAG)).findFirst().orElse("");
        if (title.startsWith(SHOP) && (e.getRawSlot() == 45 || e.getRawSlot() == 53)) {
            int current = 0;
            try { int open = title.lastIndexOf('('), slash = title.lastIndexOf('/'); current = Integer.parseInt(title.substring(open + 1, slash).trim()) - 1; } catch (Exception ignored) {}
            openShop(p, Math.max(0, current + (e.getRawSlot() == 53 ? 1 : -1)));
        } else if (title.startsWith(SHOP) && tag.startsWith(TAG + "CATALOG:")) {
            Material mat = Material.matchMaterial(tag.substring((TAG + "CATALOG:").length()));
            if (mat == null || !mat.isItem()) return;
            double price = shopPrice(mat);
            ItemStack purchase = new ItemStack(mat);
            if (balance(p.getUniqueId()) < price) { p.sendMessage(prefix() + "&cSaldo insuficiente."); return; }
            if (!canFit(p, purchase)) { p.sendMessage(prefix() + "&cInventário cheio."); return; }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - price);
            if (!saveChecked(economy, economyFile)) { setBalance(p.getUniqueId(), balance(p.getUniqueId()) + price); p.sendMessage(prefix() + "&cFalha ao salvar a compra."); return; }
            p.getInventory().addItem(purchase);
            p.sendMessage(prefix() + "&aCompra realizada por &e" + price + " moedas&a.");
        } else if (title.equals(SHOP) && tag.startsWith(TAG + "SHOP:")) {
            String key = tag.substring((TAG + "SHOP:").length());
            String path = "shop.items." + key;
            Material mat = Material.matchMaterial(plugin.getConfig().getString(path + ".material", "STONE"));
            int amount = plugin.getConfig().getInt(path + ".amount", 1);
            double price = plugin.getConfig().getDouble(path + ".price", 10);
            if (mat == null || balance(p.getUniqueId()) < price) { p.sendMessage(prefix() + "&cSaldo insuficiente."); return; }
            ItemStack purchase = new ItemStack(mat, Math.max(1, Math.min(amount, mat.getMaxStackSize())));
            if (!canFit(p, purchase)) { p.sendMessage(prefix() + "&cNão há espaço suficiente no inventário."); return; }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - price);
            if (!saveChecked(economy, economyFile)) {
                setBalance(p.getUniqueId(), balance(p.getUniqueId()) + price);
                p.sendMessage(prefix() + "&cFalha ao salvar a compra.");
                return;
            }
            p.getInventory().addItem(purchase);
            p.sendMessage(prefix() + "&aCompra realizada!");
        } else if (title.equals(MARKET) && tag.startsWith(TAG + "MARKET:")) {
            String id = tag.substring((TAG + "MARKET:").length());
            String path = "listings." + id;
            if (!market.contains(path)) return;
            UUID seller;
            try { seller = UUID.fromString(market.getString(path + ".seller")); } catch (Exception ex) { return; }
            double price = market.getDouble(path + ".price");
            ItemStack item = market.getItemStack(path + ".item");
            if (seller.equals(p.getUniqueId()) || item == null || balance(p.getUniqueId()) < price || !canFit(p, item)) {
                p.sendMessage(prefix() + "&cNão foi possível comprar este anúncio."); return;
            }
            // Remove o anúncio e persiste antes de transferir saldo/item para impedir recompra após crash.
            market.set(path, null);
            if (!saveChecked(market, marketFile)) {
                market.set(path + ".seller", seller.toString());
                market.set(path + ".price", price);
                market.set(path + ".item", item);
                p.sendMessage(prefix() + "&cFalha ao concluir a compra. Tente novamente.");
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
                p.sendMessage(prefix() + "&cFalha ao salvar a economia. A compra foi cancelada.");
                return;
            }
            p.getInventory().addItem(item);
            p.sendMessage(prefix() + "&aItem comprado com sucesso!");
            openMarket(p, false);
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent e) {
        String title = e.getView().getTitle();
        if (title.equals(SELL) || title.startsWith(SHOP) || title.equals(MARKET)) e.setCancelled(true);
    }

    private void giveKit(Player p, String[] args) {
        if (args.length == 0) { p.sendMessage(prefix() + "&eKits: inicial, comida, protecao, vip, supervip, mvp, admin, dono"); return; }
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
        if (permission == null) { p.sendMessage(prefix() + "&cKit não encontrado."); return; }
        if (!p.hasPermission(permission)) { p.sendMessage(prefix() + "&cVocê não tem acesso a esse kit."); return; }
        long cooldown = plugin.getConfig().getLong("kits.cooldown-seconds", 86400);
        String cooldownPath = "kit-cooldowns." + p.getUniqueId() + "." + kit;
        long now = System.currentTimeMillis() / 1000L;
        long next = economy.getLong(cooldownPath, 0);
        if (now < next) {
            long remaining = next - now;
            p.sendMessage(prefix() + "&cAguarde " + (remaining / 3600) + "h " + ((remaining % 3600) / 60) + "m para pegar este kit novamente.");
            return;
        }
        switch (kit) {
            case "inicial" -> { give(p, Material.STONE_SWORD, 1); give(p, Material.STONE_PICKAXE, 1); give(p, Material.STONE_AXE, 1); give(p, Material.BREAD, 16); }
            case "comida" -> { give(p, Material.COOKED_BEEF, 32); give(p, Material.GOLDEN_CARROT, 16); }
            case "protecao" -> { ItemStack shovel = named(Material.GOLDEN_SHOVEL, "&6Pá de Proteção", List.of("&7Clique esquerdo: posição 1", "&7Clique direito: posição 2")); shovel = new ItemStack(Material.GOLDEN_SHOVEL); ItemMeta m=shovel.getItemMeta(); m.setDisplayName(color("&6Pá de Proteção")); m.setLore(List.of(color("&7Clique esquerdo: posição 1"),color("&7Clique direito: posição 2"))); shovel.setItemMeta(m); p.getInventory().addItem(shovel); }
            case "vip" -> { give(p, Material.IRON_INGOT, 32); give(p, Material.GOLDEN_APPLE, 2); give(p, Material.DIAMOND, 4); }
            case "supervip" -> { give(p, Material.GOLD_INGOT, 32); give(p, Material.GOLDEN_APPLE, 4); give(p, Material.DIAMOND, 8); give(p, Material.ENDER_PEARL, 8); }
            case "mvp" -> { give(p, Material.DIAMOND, 16); give(p, Material.EXPERIENCE_BOTTLE, 32); give(p, Material.ENCHANTED_GOLDEN_APPLE, 1); }
            case "admin" -> { give(p, Material.DIAMOND_BLOCK, 8); give(p, Material.NETHERITE_INGOT, 2); }
            case "dono" -> { give(p, Material.NETHERITE_BLOCK, 4); give(p, Material.BEACON, 1); }
        }
        economy.set(cooldownPath, now + cooldown);
        save(economy, economyFile);
        p.sendMessage(prefix() + "&aKit &f" + kit + " &arecebido!");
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
