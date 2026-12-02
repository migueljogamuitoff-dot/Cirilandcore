package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.block.Block;
import org.bukkit.Location;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class RentalManager implements Listener {
    private final CirilandCore plugin;
    private final EconomyMarketKits economy;
    private final ClaimsManager claims;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey rentalItemKey;
    private final NamespacedKey menuKey;

    private static final String MAIN = color("&8✦ &5THE WORLD SMP &8- &dAluguel");
    private static final String ITEMS = color("&8✦ &5Aluguel &8- &eItens");
    private static final String PROPERTIES = color("&8✦ &5Aluguel &8- &aCasas e terrenos");
    private static final String MINE = color("&8✦ &5Aluguel &8- &dMeus anúncios");
    private static final String DURATION = color("&8✦ &5Aluguel &8- &eEscolha a duração");
    private static final String HIDDEN = color("&0TWS_RENT_");

    private static final long[] DURATIONS = {
        15L * 60_000L, 30L * 60_000L, 60L * 60_000L, 6L * 60L * 60_000L,
        12L * 60L * 60_000L, 24L * 60L * 60_000L, 3L * 24L * 60L * 60_000L,
        7L * 24L * 60L * 60_000L
    };
    private static final String[] DURATION_LABELS = {
        "15 minutos", "30 minutos", "1 hora", "6 horas",
        "12 horas", "1 dia", "3 dias", "7 dias"
    };
    private final java.util.Map<UUID, String> pending = new java.util.HashMap<>();
    private final Set<String> trackedRentalBlocks = new HashSet<>();

    public RentalManager(CirilandCore plugin, EconomyMarketKits economy, ClaimsManager claims) {
        this.plugin = plugin;
        this.economy = economy;
        this.claims = claims;
        this.file = new File(plugin.getDataFolder(), "rentals.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.rentalItemKey = new NamespacedKey(plugin, "rental_item_id");
        this.menuKey = new NamespacedKey(plugin, "rental_menu_action");
        loadTrackedRentalBlocks();
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            updateRentalClocks();
            expireRentals();
        }, 20L, 20L);
    }

    public boolean command(Player player, String[] args) {
        if (args.length == 0) { openMain(player); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "vender", "item", "anunciar" -> listHeldItem(player, args);
            case "terreno", "casa" -> listProperty(player, args);
            case "meus" -> openMine(player);
            case "prazo" -> showRentalDeadlines(player);
            case "devolver" -> returnRental(player, args);
            case "ajuda" -> help(player);
            default -> openMain(player);
        }
        return true;
    }

    private void help(Player p) {
        p.sendMessage(msg("&d&lALUGUEL"));
        p.sendMessage(msg("&e/aluguel &7- abre o menu"));
        p.sendMessage(msg("&e/aluguel item <preçoPorHora> &7- anuncia o item da mão"));
        p.sendMessage(msg("&e/aluguel terreno <preçoPorHora> &7- anuncia seu terreno atual"));
        p.sendMessage(msg("&e/aluguel meus &7- gerencia seus anúncios"));
        p.sendMessage(msg("&e/aluguel prazo &7- mostra o tempo restante dos seus aluguéis"));
        p.sendMessage(msg("&e/aluguel devolver <id> &7- encerra um aluguel ativo"));
    }

    private void listHeldItem(Player player, String[] args) {
        if (args.length < 2) { player.sendMessage(msg("&cSegure o item e use /aluguel vender <valor>.")); return; }
        ItemStack hand = player.getInventory().getItemInMainHand();
        boolean bagItem = plugin.getBagManager() != null && plugin.getBagManager().isOwnedBagToken(hand, player);
        if (hand == null || hand.getType().isAir() || isRentalItem(hand)
            || !isRentableItem(hand.getType())
            || (!bagItem && hand.hasItemMeta() && !hand.getItemMeta().getPersistentDataContainer().getKeys().isEmpty())) {
            player.sendMessage(msg("&cAlugue somente ferramentas, armas, armaduras, equipamentos duráveis e Bags pessoais."));
            return;
        }
        double rate = parseRate(player, args[1]);
        if (rate <= 0) return;
        UUID id = UUID.randomUUID();
        String path = "item-listings." + id;
        ItemStack escrow = hand.clone();
        player.getInventory().setItemInMainHand(null);
        data.set(path + ".active", true);
        data.set(path + ".owner", player.getUniqueId().toString());
        data.set(path + ".owner-name", player.getName());
        data.set(path + ".rate", rate);
        data.set(path + ".item", escrow);
        data.set(path + ".createdAt", System.currentTimeMillis());
        if (!save()) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(escrow);
            for (ItemStack extra : overflow.values()) player.getWorld().dropItemNaturally(player.getLocation(), extra);
            data.set(path, null);
            player.sendMessage(msg("&cNão foi possível salvar o anúncio; seu item foi devolvido."));
            return;
        }
        player.sendMessage(msg("&aItem anunciado para aluguel por &e" + money(rate) + " moedas por hora&a."));
        openMine(player);
    }

    private void listProperty(Player player, String[] args) {
        if (args.length < 2) { player.sendMessage(msg("&cUse /aluguel terreno <preçoPorHora>.")); return; }
        double rate = parseRate(player, args[1]);
        if (rate <= 0) return;
        String claimId = claims.claimIdAt(player.getLocation());
        if (claimId == null || !claims.isClaimOwner(player, claimId)) {
            player.sendMessage(msg("&cFique dentro do seu próprio terreno para anunciá-lo."));
            return;
        }
        String path = "property-listings." + claimId;
        if (data.getBoolean(path + ".active", false) || hasActivePropertyRental(claimId)) {
            player.sendMessage(msg("&cEsse terreno já está anunciado ou alugado."));
            return;
        }
        data.set(path + ".active", true);
        data.set(path + ".claim", claimId);
        data.set(path + ".owner", player.getUniqueId().toString());
        data.set(path + ".owner-name", player.getName());
        data.set(path + ".rate", rate);
        data.set(path + ".world", player.getWorld().getName());
        data.set(path + ".createdAt", System.currentTimeMillis());
        if (save()) {
            player.sendMessage(msg("&aSeu terreno foi anunciado por &e" + money(rate) + " moedas por hora&a."));
            openMine(player);
        } else {
            data.set(path + ".active", false);
            player.sendMessage(msg("&cNão foi possível salvar o anúncio do terreno."));
        }
    }

    private double parseRate(Player player, String raw) {
        try {
            double rate = Double.parseDouble(raw.replace(",", "."));
            if (!Double.isFinite(rate) || rate < 1 || rate > 1_000_000) throw new NumberFormatException();
            return rate;
        } catch (NumberFormatException ex) {
            player.sendMessage(msg("&cPreço por hora inválido. Use um valor entre 1 e 1.000.000."));
            return -1;
        }
    }

    private void openMain(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, MAIN);
        inv.setItem(4, named(Material.CLOCK, "&d&lCENTRAL DE ALUGUEL", List.of(
            "&7Alugue equipamentos por tempo limitado",
            "&7ou alugue casas e terrenos de outros jogadores."
        )));
        inv.setItem(11, actionIcon(Material.DIAMOND_PICKAXE, "&e&lITENS PARA ALUGAR",
            "&7Ferramentas, armaduras e itens anunciados", "OPEN_ITEMS"));
        inv.setItem(13, actionIcon(Material.OAK_DOOR, "&a&lCASAS E TERRENOS",
            "&7Explore propriedades disponíveis para alugar", "OPEN_PROPERTIES"));
        inv.setItem(15, actionIcon(Material.WRITABLE_BOOK, "&d&lMEUS ANÚNCIOS",
            "&7Gerencie seus itens e propriedades", "OPEN_MINE"));
        inv.setItem(20, actionIcon(Material.CLOCK, "&b&lMEUS ALUGUÉIS",
            "&7Veja os prazos e devolva seus aluguéis", "OPEN_RENTALS"));
        inv.setItem(22, actionIcon(Material.BARRIER, "&cFechar", "&7Fechar o menu", "CLOSE"));
        frame(inv);
        inv.setItem(4, named(Material.CLOCK, "&d&lCENTRAL DE ALUGUEL",
            List.of("&7Alugue equipamentos e propriedades", "&7Duração: 15 min, horas ou dias.")));
        inv.setItem(11, actionIcon(Material.DIAMOND_PICKAXE, "&e&lITENS PARA ALUGAR", "&7Ver itens disponíveis", "OPEN_ITEMS"));
        inv.setItem(13, actionIcon(Material.OAK_DOOR, "&a&lCASAS E TERRENOS", "&7Ver propriedades disponíveis", "OPEN_PROPERTIES"));
        inv.setItem(15, actionIcon(Material.WRITABLE_BOOK, "&d&lMEUS ANÚNCIOS", "&7Gerenciar meus anúncios", "OPEN_MINE"));
        inv.setItem(20, actionIcon(Material.CLOCK, "&b&lMEUS ALUGUÉIS", "&7Ver prazos e devolver", "OPEN_RENTALS"));
        inv.setItem(22, actionIcon(Material.BARRIER, "&cFechar", "&7Fechar o menu", "CLOSE"));
        p.openInventory(inv);
    }

    private void openItemListings(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, ITEMS);
        ConfigurationSection section = data.getConfigurationSection("item-listings");
        int slot = 0;
        if (section != null) {
            for (String id : section.getKeys(false)) {
                String path = "item-listings." + id;
                if (!data.getBoolean(path + ".active", false) || slot >= 45) continue;
                ItemStack item = data.getItemStack(path + ".item");
                if (item == null) continue;
                ItemStack display = item.clone();
                ItemMeta meta = display.getItemMeta();
                List<String> lore = meta != null && meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add(color("&7Dono: &f" + data.getString(path + ".owner-name", "Jogador")));
                lore.add(color("&7Preço: &e" + money(data.getDouble(path + ".rate")) + " moedas/hora"));
                lore.add(color("&aClique para escolher a duração"));
                lore.add(HIDDEN + "ITEM:" + id);
                if (meta != null) { meta.setLore(lore); display.setItemMeta(meta); }
                inv.setItem(slot++, display);
            }
        }
        if (slot == 0) inv.setItem(22, named(Material.BARRIER, "&cNenhum item anunciado", List.of("&7Volte mais tarde.")));
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        frame(inv);
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        p.openInventory(inv);
    }

    private void openPropertyListings(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, PROPERTIES);
        ConfigurationSection section = data.getConfigurationSection("property-listings");
        int slot = 0;
        if (section != null) for (String id : section.getKeys(false)) {
            String path = "property-listings." + id;
            if (!data.getBoolean(path + ".active", false) || slot >= 45) continue;
            String claim = data.getString(path + ".claim", id);
            if (hasActivePropertyRental(claim)) continue;
            ItemStack display = named(Material.OAK_DOOR, "&a&lTerreno de " + data.getString(path + ".owner-name", "Jogador"),
                List.of("&7Mundo: &f" + data.getString(path + ".world", "world"),
                    "&7Dono: &f" + data.getString(path + ".owner-name", "Jogador"),
                    "&7Preço: &e" + money(data.getDouble(path + ".rate")) + " moedas/hora",
                    "&eClique para alugar"));
            ItemMeta meta = display.getItemMeta();
            meta.setLore(append(meta.getLore(), HIDDEN + "PROPERTY:" + claim));
            display.setItemMeta(meta);
            inv.setItem(slot++, display);
        }
        if (slot == 0) inv.setItem(22, named(Material.BARRIER, "&cNenhuma propriedade anunciada", List.of("&7Volte mais tarde.")));
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        frame(inv);
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        p.openInventory(inv);
    }

    private void openActiveRentals(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, MINE);
        int slot = 0;
        ConfigurationSection items = data.getConfigurationSection("active-items");
        if (items != null) for (String id : items.getKeys(false)) {
            String path = "active-items." + id;
            if (!p.getUniqueId().toString().equals(data.getString(path + ".renter")) || slot >= 45) continue;
            ItemStack item = data.getItemStack(path + ".item");
            if (item == null) continue;
            long remain = Math.max(0L, data.getLong(path + ".endsAt") - System.currentTimeMillis());
            ItemStack display = named(item.getType(), "&e&lItem alugado",
                List.of("&7Dono: &f" + data.getString(path + ".owner-name", "Jogador"),
                    "&7Tempo restante: &f" + formatRemaining(remain),
                    "&7ID: &f" + id.substring(0, 8), "&aClique para devolver agora"));
            ItemMeta meta = display.getItemMeta();
            meta.setLore(append(meta.getLore(), HIDDEN + "RETURN:" + id));
            display.setItemMeta(meta);
            inv.setItem(slot++, display);
        }
        ConfigurationSection properties = data.getConfigurationSection("active-properties");
        if (properties != null) for (String id : properties.getKeys(false)) {
            String path = "active-properties." + id;
            if (!p.getUniqueId().toString().equals(data.getString(path + ".renter")) || slot >= 45) continue;
            long remain = Math.max(0L, data.getLong(path + ".endsAt") - System.currentTimeMillis());
            ItemStack display = named(Material.OAK_DOOR, "&a&lTerreno alugado",
                List.of("&7Tempo restante: &f" + formatRemaining(remain),
                    "&7ID: &f" + id.substring(0, 8), "&aClique para encerrar o acesso"));
            ItemMeta meta = display.getItemMeta();
            meta.setLore(append(meta.getLore(), HIDDEN + "RETURN:" + id));
            display.setItemMeta(meta);
            inv.setItem(slot++, display);
        }
        if (slot == 0) inv.setItem(22, named(Material.BARRIER, "&cNenhum aluguel ativo", List.of("&7Quando alugar algo, aparecerá aqui.")));
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        frame(inv);
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        p.openInventory(inv);
    }

    private String formatRemaining(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long days = seconds / 86400L;
        long hours = (seconds % 86400L) / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "min";
        if (minutes > 0) return minutes + "min " + secs + "s";
        return secs + "s";
    }

    private void openMine(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, MINE);
        ConfigurationSection items = data.getConfigurationSection("item-listings");
        int slot = 0;
        if (items != null) for (String id : items.getKeys(false)) {
            String path = "item-listings." + id;
            if (!data.getBoolean(path + ".active", false) || !p.getUniqueId().toString().equals(data.getString(path + ".owner")) || slot >= 45) continue;
            ItemStack item = data.getItemStack(path + ".item");
            if (item == null) continue;
            ItemStack display = item.clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = meta != null && meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(color("&7Preço: &e" + money(data.getDouble(path + ".rate")) + " moedas/hora"));
            lore.add(color("&cClique para cancelar e recuperar o item"));
            lore.add(HIDDEN + "CANCEL_ITEM:" + id);
            if (meta != null) { meta.setLore(lore); display.setItemMeta(meta); }
            inv.setItem(slot++, display);
        }
        ConfigurationSection properties = data.getConfigurationSection("property-listings");
        if (properties != null) for (String id : properties.getKeys(false)) {
            String path = "property-listings." + id;
            if (!data.getBoolean(path + ".active", false) || !p.getUniqueId().toString().equals(data.getString(path + ".owner")) || slot >= 45) continue;
            ItemStack display = named(Material.OAK_DOOR, "&a&lMeu terreno anunciado",
                List.of("&7Preço: &e" + money(data.getDouble(path + ".rate")) + " moedas/hora",
                    "&cClique para retirar o anúncio"));
            ItemMeta meta = display.getItemMeta();
            meta.setLore(append(meta.getLore(), HIDDEN + "CANCEL_PROPERTY:" + id));
            display.setItemMeta(meta);
            inv.setItem(slot++, display);
        }
        if (slot == 0) inv.setItem(22, named(Material.BARRIER, "&cVocê não tem anúncios ativos", List.of("&7Use /aluguel item ou /aluguel terreno.")));
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        frame(inv);
        inv.setItem(49, actionIcon(Material.ARROW, "&eVoltar", "&7Menu principal", "BACK_MAIN"));
        p.openInventory(inv);
    }

    private void openDuration(Player p, String type, String id) {
        pending.put(p.getUniqueId(), type + ":" + id);
        Inventory inv = Bukkit.createInventory(null, 27, DURATION);
        inv.setItem(4, named(Material.CLOCK, "&e&lDURAÇÃO DO ALUGUEL", List.of("&7O valor total será cobrado ao confirmar.")));
        int[] slots = {10,11,12,13,14,15,16,21};
        for (int i=0;i<DURATIONS.length;i++) {
            double hours = Math.max(0.25, DURATIONS[i] / 3_600_000.0);
            double rate = type.equals("ITEM") ? data.getDouble("item-listings." + id + ".rate")
                : data.getDouble("property-listings." + id + ".rate");
            inv.setItem(slots[i], actionIcon(Material.CLOCK, "&e" + DURATION_LABELS[i],
                "&7Total: &a" + money(rate * hours) + " moedas", "DURATION:" + i));
        }
        inv.setItem(22, actionIcon(Material.ARROW, "&cVoltar", "&7Cancelar escolha", "BACK_LIST"));
        frame(inv);
        inv.setItem(4, named(Material.CLOCK, "&e&lDURAÇÃO DO ALUGUEL", List.of("&7Escolha o período desejado.")));
        inv.setItem(22, actionIcon(Material.ARROW, "&cVoltar", "&7Cancelar escolha", "BACK_LIST"));
        p.openInventory(inv);
    }

    private void rentSelected(Player renter, String type, String id, int durationIndex) {
        if (durationIndex < 0 || durationIndex >= DURATIONS.length) return;
        long duration = DURATIONS[durationIndex];
        double hours = Math.max(0.25, duration / 3_600_000.0);
        String path = (type.equals("ITEM") ? "item-listings." : "property-listings.") + id;
        if (!data.getBoolean(path + ".active", false)) {
            renter.sendMessage(msg("&cEsse anúncio não está mais disponível."));
            return;
        }
        UUID owner;
        try { owner = UUID.fromString(data.getString(path + ".owner", "")); }
        catch (IllegalArgumentException ex) { return; }
        if (owner.equals(renter.getUniqueId())) {
            renter.sendMessage(msg("&cVocê não pode alugar seu próprio anúncio."));
            return;
        }
        double cost = data.getDouble(path + ".rate") * hours;
        if (economy.balance(renter.getUniqueId()) < cost) {
            renter.sendMessage(msg("&cSaldo insuficiente. Total: &e" + money(cost) + " moedas."));
            return;
        }
        long endsAt = System.currentTimeMillis() + duration;
        if (type.equals("ITEM")) {
            ItemStack item = data.getItemStack(path + ".item");
            if (item == null || !canFit(renter, item)) {
                renter.sendMessage(msg("&cNão há espaço suficiente no inventário."));
                return;
            }
            if (!economy.transferBalance(renter.getUniqueId(), owner, cost)) {
                renter.sendMessage(msg("&cFalha ao cobrar o aluguel."));
                return;
            }
            String ownerName = data.getString(path + ".owner-name", "Jogador");
            double rate = data.getDouble(path + ".rate");
            data.set(path, null);
            String active = "active-items." + id;
            data.set(active + ".renter", renter.getUniqueId().toString());
            data.set(active + ".owner", owner.toString());
            data.set(active + ".owner-name", ownerName);
            data.set(active + ".rate", rate);
            data.set(active + ".renter-name", renter.getName());
            data.set(active + ".item", item.clone());
            data.set(active + ".startedAt", System.currentTimeMillis());
            data.set(active + ".startedAt", System.currentTimeMillis());
            data.set(active + ".endsAt", endsAt);
            if (!save()) {
                data.set(active, null);
                restoreItemListing(id, item, owner, ownerName, rate);
                economy.transferBalance(owner, renter.getUniqueId(), cost);
                renter.sendMessage(msg("&cFalha ao registrar o aluguel. O pagamento foi devolvido."));
                return;
            }
            ItemStack rentedCopy = item.clone();
            if (plugin.getBagManager() != null && plugin.getBagManager().isBagToken(item))
                plugin.getBagManager().prepareRentalBag(rentedCopy, id.toString(), owner, renter.getUniqueId());
            Map<Integer, ItemStack> overflow = renter.getInventory().addItem(markRented(rentedCopy, id.toString()));
            for (ItemStack extra : overflow.values()) renter.getWorld().dropItemNaturally(renter.getLocation(), extra);
            renter.sendMessage(msg("&aAluguel iniciado por &f" + DURATION_LABELS[durationIndex] + "&a. ID: &f" + id.substring(0, 8) + "&a. Devolução automática ao vencer."));
            Player onlineOwner = Bukkit.getPlayer(owner);
            if (onlineOwner != null) onlineOwner.sendMessage(msg("&aSeu item foi alugado por &f" + renter.getName() + "&a."));
        } else {
            String claimId = data.getString(path + ".claim", id);
            boolean alreadyMember = claims.isClaimMember(renter.getUniqueId(), claimId);
            if (!claims.addRentalMember(claimId, renter.getUniqueId())) {
                renter.sendMessage(msg("&cNão foi possível liberar o terreno para o aluguel."));
                return;
            }
            if (!economy.transferBalance(renter.getUniqueId(), owner, cost)) {
                claims.removeRentalMember(claimId, renter.getUniqueId(), alreadyMember);
                renter.sendMessage(msg("&cFalha ao cobrar o aluguel."));
                return;
            }
            data.set(path + ".active", false);
            String active = "active-properties." + id;
            data.set(active + ".renter", renter.getUniqueId().toString());
            data.set(active + ".owner", owner.toString());
            data.set(active + ".claim", claimId);
            data.set(active + ".wasMember", alreadyMember);
            data.set(active + ".endsAt", endsAt);
            if (!save()) {
                data.set(active, null);
                data.set(path + ".active", true);
                claims.removeRentalMember(claimId, renter.getUniqueId(), alreadyMember);
                economy.transferBalance(owner, renter.getUniqueId(), cost);
                renter.sendMessage(msg("&cFalha ao registrar o aluguel. O pagamento foi devolvido."));
                return;
            }
            renter.sendMessage(msg("&aTerreno alugado por &f" + DURATION_LABELS[durationIndex] + "&a. ID: &f" + id.substring(0, 8) + "&a. O acesso termina automaticamente."));
        }
        renter.closeInventory();
    }

    private ItemStack markRented(ItemStack original, String id) {
        ItemStack copy = original.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(rentalItemKey, PersistentDataType.STRING, id);
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(color("&8[ALUGADO] Não pode ser vendido ou guardado em baús"));
            lore.add(color("&e⌛ Tempo restante: &f" + formatRemaining(
                Math.max(0L, data.getLong("active-items." + id + ".endsAt") - System.currentTimeMillis()))));
            meta.setLore(lore);
            copy.setItemMeta(meta);
        }
        return copy;
    }

    private boolean isRentableItem(Material material) {
        String n = material.name();
        boolean protectedBlock = n.equals("BEDROCK") || n.equals("BARRIER") || n.contains("COMMAND_BLOCK")
            || n.equals("STRUCTURE_BLOCK") || n.equals("STRUCTURE_VOID") || n.equals("JIGSAW")
            || n.equals("SPAWNER") || n.equals("TRIAL_SPAWNER") || n.endsWith("_PORTAL");
        return (material.isBlock() && !protectedBlock)
            || n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL")
            || n.endsWith("_HOE") || n.endsWith("_SWORD") || n.endsWith("_HELMET")
            || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
            || n.equals("BOW") || n.equals("CROSSBOW") || n.equals("SHIELD")
            || n.equals("ELYTRA") || n.equals("MACE") || n.equals("FISHING_ROD")
            || n.equals("SHEARS") || n.equals("FLINT_AND_STEEL") || n.equals("SPYGLASS");
    }

    private boolean isRentalItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(rentalItemKey, PersistentDataType.STRING);
    }

    private String rentalItemId(ItemStack item) {
        return item.getItemMeta().getPersistentDataContainer().get(rentalItemKey, PersistentDataType.STRING);
    }

    private void returnRental(Player player, String[] args) {
        if (args.length < 2) { player.sendMessage(msg("&cUse /aluguel devolver <id>. Veja os IDs em /aluguel meus.")); return; }
        String requested = args[1];
        String itemId = findActiveItemRental(player.getUniqueId(), requested);
        if (itemId != null) {
            finishItemRental(itemId, player);
            player.sendMessage(msg("&aItem devolvido e aluguel encerrado."));
            return;
        }
        String propertyId = findActivePropertyRental(player.getUniqueId(), requested);
        if (propertyId != null) {
            finishPropertyRental(propertyId);
            player.sendMessage(msg("&aAcesso ao terreno encerrado."));
            return;
        }
        player.sendMessage(msg("&cAluguel ativo não encontrado."));
    }

    private String findActiveItemRental(UUID renter, String requested) {
        ConfigurationSection section = data.getConfigurationSection("active-items");
        if (section == null) return null;
        for (String id : section.getKeys(false)) if (id.startsWith(requested)
            && renter.toString().equals(data.getString("active-items." + id + ".renter"))) return id;
        return null;
    }

    private String findActivePropertyRental(UUID renter, String requested) {
        ConfigurationSection section = data.getConfigurationSection("active-properties");
        if (section == null) return null;
        for (String id : section.getKeys(false)) if (id.startsWith(requested)
            && renter.toString().equals(data.getString("active-properties." + id + ".renter"))) return id;
        return null;
    }

    private boolean hasActivePropertyRental(String claim) {
        ConfigurationSection section = data.getConfigurationSection("active-properties");
        if (section == null) return false;
        for (String id : section.getKeys(false)) if (claim.equals(data.getString("active-properties." + id + ".claim"))) return true;
        return false;
    }

    private void expireRentals() {
        long now = System.currentTimeMillis();
        ConfigurationSection items = data.getConfigurationSection("active-items");
        if (items != null) for (String id : new ArrayList<>(items.getKeys(false))) {
            if (now >= data.getLong("active-items." + id + ".endsAt")) {
                UUID renter;
                try { renter = UUID.fromString(data.getString("active-items." + id + ".renter")); }
                catch (Exception ex) { continue; }
                Player online = Bukkit.getPlayer(renter);
                if (online != null) {
                    finishItemRental(id, online);
                } else {
                    String path = "active-items." + id;
                    removePlacedRentalBlocks(id);
                    ItemStack original = data.getItemStack(path + ".item");
                    if (original != null && plugin.getBagManager() != null
                        && plugin.getBagManager().isBagToken(original)
                        && !data.getBoolean(path + ".bag-delivery-finished", false)) {
                        plugin.getBagManager().finishBagRental(id, renter);
                        data.set(path + ".bag-delivery-finished", true);
                    }
                    if (!data.getBoolean(path + ".owner-returned", false)) {
                        UUID owner;
                        try { owner = UUID.fromString(data.getString(path + ".owner", "")); }
                        catch (IllegalArgumentException ex) { owner = null; }
                        if (owner != null && original != null) deliverToOwner(owner, original);
                        data.set(path + ".owner-returned", true);
                    }
                    data.set(path + ".expired", true);
                    save();
                }
            }
        }
        ConfigurationSection properties = data.getConfigurationSection("active-properties");
        if (properties != null) for (String id : new ArrayList<>(properties.getKeys(false))) {
            if (now < data.getLong("active-properties." + id + ".endsAt")) continue;
            finishPropertyRental(id);
        }
        save();
    }

    private void finishItemRental(String id, Player renter) {
        String path = "active-items." + id;
        if (!data.contains(path)) return;
        if (renter != null) removeRentalCopies(renter, id);
        removePlacedRentalBlocks(id);
        ItemStack original = data.getItemStack(path + ".item");
        UUID renterId = null;
        try { renterId = UUID.fromString(data.getString(path + ".renter", "")); }
        catch (Exception ignored) { }
        if (original != null && plugin.getBagManager() != null
            && plugin.getBagManager().isBagToken(original) && renterId != null
            && !data.getBoolean(path + ".bag-delivery-finished", false)) {
            plugin.getBagManager().finishBagRental(id, renterId);
            data.set(path + ".bag-delivery-finished", true);
        }
        boolean ownerAlreadyReturned = data.getBoolean(path + ".owner-returned", false);
        UUID owner;
        try { owner = UUID.fromString(data.getString(path + ".owner")); }
        catch (Exception ex) { data.set(path, null); save(); return; }
        data.set(path, null);
        if (original != null && !ownerAlreadyReturned) deliverToOwner(owner, original);
        save();
        if (renter != null) renter.sendMessage(msg("&eO aluguel expirou. O item foi removido e devolvido ao dono."));
    }

    private void finishPropertyRental(String id) {
        String path = "active-properties." + id;
        if (!data.contains(path)) return;
        UUID renter;
        try { renter = UUID.fromString(data.getString(path + ".renter")); }
        catch (Exception ex) { data.set(path, null); return; }
        String claimId = data.getString(path + ".claim");
        boolean wasMember = data.getBoolean(path + ".wasMember", false);
        claims.removeRentalMember(claimId, renter, wasMember);
        Player online = Bukkit.getPlayer(renter);
        if (online != null) online.sendMessage(msg("&eO tempo do aluguel do terreno terminou."));
        data.set(path, null);
        save();
    }

    private void removeRentalCopies(Player player, String id) {
        for (int slot=0; slot<player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (isRentalItem(item) && id.equals(rentalItemId(item))) player.getInventory().setItem(slot, null);
        }
        for (int slot=0; slot<player.getEnderChest().getSize(); slot++) {
            ItemStack item = player.getEnderChest().getItem(slot);
            if (isRentalItem(item) && id.equals(rentalItemId(item))) player.getEnderChest().setItem(slot, null);
        }
    }

    private void deliverToOwner(UUID owner, ItemStack item) {
        Player online = Bukkit.getPlayer(owner);
        if (online != null) {
            Map<Integer, ItemStack> overflow = online.getInventory().addItem(item.clone());
            for (ItemStack extra : overflow.values()) online.getWorld().dropItemNaturally(online.getLocation(), extra);
        } else {
            List<ItemStack> mail = data.getList("mailbox." + owner) == null ? new ArrayList<>()
                : new ArrayList<>(data.getList("mailbox." + owner).stream().filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
            mail.add(item.clone());
            data.set("mailbox." + owner, mail);
        }
    }

    private void collectMailbox(Player player) {
        List<?> raw = data.getList("mailbox." + player.getUniqueId());
        if (raw == null || raw.isEmpty()) return;
        List<ItemStack> remaining = new ArrayList<>();
        for (Object value : raw) {
            if (!(value instanceof ItemStack item)) continue;
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(item.clone());
            remaining.addAll(overflow.values());
        }
        if (remaining.isEmpty()) data.set("mailbox." + player.getUniqueId(), null);
        else data.set("mailbox." + player.getUniqueId(), remaining);
        if (save()) player.sendMessage(msg("&aVocê recebeu itens de aluguel devolvidos."));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        collectMailbox(player);
        ConfigurationSection rentals = data.getConfigurationSection("active-items");
        if (rentals != null) for (String id : new ArrayList<>(rentals.getKeys(false))) {
            String path = "active-items." + id;
            if (player.getUniqueId().toString().equals(data.getString(path + ".renter"))
                && (data.getBoolean(path + ".expired") || System.currentTimeMillis() >= data.getLong(path + ".endsAt"))) {
                finishItemRental(id, player);
                player.sendMessage(msg("&eSeu aluguel expirou. O item foi devolvido ao dono."));
            }
        }
    }

    private void loadTrackedRentalBlocks() {
        ConfigurationSection rentals = data.getConfigurationSection("placed-blocks");
        if (rentals == null) return;
        for (String id : rentals.getKeys(false)) {
            ConfigurationSection blocks = data.getConfigurationSection("placed-blocks." + id);
            if (blocks == null) continue;
            for (String key : blocks.getKeys(false)) {
                String path = "placed-blocks." + id + "." + key;
                trackedRentalBlocks.add(blockKey(data.getString(path + ".world", ""),
                    data.getInt(path + ".x"), data.getInt(path + ".y"), data.getInt(path + ".z")));
            }
        }
    }

    private String blockKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    private boolean isTrackedRentalBlock(Location location) {
        if (location == null || location.getWorld() == null) return false;
        return trackedRentalBlocks.contains(blockKey(location.getWorld().getName(),
            location.getBlockX(), location.getBlockY(), location.getBlockZ()));
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onRentedBlockPlace(BlockPlaceEvent event) {
        ItemStack placedFrom = event.getItemInHand();
        if (!isRentalItem(placedFrom)) return;
        String id = rentalItemId(placedFrom);
        String active = "active-items." + id;
        if (!data.contains(active)) return;
        Block block = event.getBlockPlaced();
        if (!block.getType().isBlock()) return;
        String key = UUID.randomUUID().toString();
        String path = "placed-blocks." + id + "." + key;
        data.set(path + ".world", block.getWorld().getName());
        data.set(path + ".x", block.getX());
        data.set(path + ".y", block.getY());
        data.set(path + ".z", block.getZ());
        data.set(path + ".material", block.getType().name());
        trackedRentalBlocks.add(blockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
        if (!save()) plugin.getLogger().severe("Não foi possível registrar bloco alugado em " + path);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRentedBlockBreak(BlockBreakEvent event) {
        if (!isTrackedRentalBlock(event.getBlock().getLocation())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage(msg("&cEsse bloco pertence a um aluguel. Ele será retirado quando o prazo terminar."));
    }

    @EventHandler(ignoreCancelled = true)
    public void protectRentedBlocksFromExplosions(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> isTrackedRentalBlock(block.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void protectRentedBlocksFromBlockExplosions(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> isTrackedRentalBlock(block.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void protectRentedBlocksFromPistons(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> isTrackedRentalBlock(block.getLocation())))
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void protectRentedBlocksFromPistonRetraction(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> isTrackedRentalBlock(block.getLocation())))
            event.setCancelled(true);
    }

    private void removePlacedRentalBlocks(String id) {
        String root = "placed-blocks." + id;
        ConfigurationSection section = data.getConfigurationSection(root);
        if (section == null) return;
        for (String key : new ArrayList<>(section.getKeys(false))) {
            String path = root + "." + key;
            String worldName = data.getString(path + ".world", "");
            org.bukkit.World world = Bukkit.getWorld(worldName);
            int x = data.getInt(path + ".x"), y = data.getInt(path + ".y"), z = data.getInt(path + ".z");
            String materialName = data.getString(path + ".material", "");
            if (world != null && Material.matchMaterial(materialName) != null) {
                Block block = world.getBlockAt(x, y, z);
                if (block.getType().name().equals(materialName)) block.setType(Material.AIR, false);
            }
            trackedRentalBlocks.remove(blockKey(worldName, x, y, z));
        }
        data.set(root, null);
    }

    private void updateRentalClocks() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (ItemStack item : player.getInventory().getContents()) updateRentalClock(item, now);
            updateRentalActionBar(player, now);
        }
    }

    private void updateRentalActionBar(Player player, long now) {
        String selectedKind = null;
        long selectedEnd = Long.MAX_VALUE;
        String id = player.getUniqueId().toString();
        ConfigurationSection items = data.getConfigurationSection("active-items");
        if (items != null) for (String key : items.getKeys(false)) {
            String path = "active-items." + key;
            if (!id.equals(data.getString(path + ".renter"))) continue;
            long end = data.getLong(path + ".endsAt");
            if (end < selectedEnd) { selectedEnd=end; selectedKind="Item"; }
        }
        ConfigurationSection properties = data.getConfigurationSection("active-properties");
        if (properties != null) for (String key : properties.getKeys(false)) {
            String path = "active-properties." + key;
            if (!id.equals(data.getString(path + ".renter"))) continue;
            long end = data.getLong(path + ".endsAt");
            if (end < selectedEnd) { selectedEnd=end; selectedKind="Terreno"; }
        }
        if (selectedKind == null) return;
        if (plugin.getTpaManager() != null && plugin.getTpaManager().isCountingDown(player.getUniqueId())) return;
        long remaining = Math.max(0L, selectedEnd - now);
        if (remaining > 24L * 60L * 60L * 1000L) return;
        player.sendActionBar(LegacyComponentSerializer.legacyAmpersand().deserialize(
            "&8⌛ &7Aluguel &8• &f" + selectedKind + " &8• &e" + formatRemaining(remaining)));
    }

    private void showRentalDeadlines(Player player) {
        String id = player.getUniqueId().toString();
        long now = System.currentTimeMillis();
        boolean found = false;
        ConfigurationSection items = data.getConfigurationSection("active-items");
        if (items != null) for (String key : items.getKeys(false)) {
            String path = "active-items." + key;
            if (!id.equals(data.getString(path + ".renter"))) continue;
            long remaining = Math.max(0L, data.getLong(path + ".endsAt") - now);
            player.sendMessage(msg("&eItem &8• &f" + formatRemaining(remaining)));
            found = true;
        }
        ConfigurationSection properties = data.getConfigurationSection("active-properties");
        if (properties != null) for (String key : properties.getKeys(false)) {
            String path = "active-properties." + key;
            if (!id.equals(data.getString(path + ".renter"))) continue;
            long remaining = Math.max(0L, data.getLong(path + ".endsAt") - now);
            player.sendMessage(msg("&aTerreno &8• &f" + formatRemaining(remaining)));
            found = true;
        }
        if (!found) player.sendMessage(msg("&7Você não possui aluguéis ativos."));
    }

    public void shutdown() {
        // Os temporizadores de aluguel usam a Action Bar; não há BossBars.
    }

    @EventHandler
    public void onRentalViewerQuit(PlayerQuitEvent event) {
        // Nenhuma barra persistente precisa ser removida.
    }

    private void updateRentalClock(ItemStack item, long now) {
        if (!isRentalItem(item)) return;
        String id = rentalItemId(item);
        String path = "active-items." + id;
        if (!data.contains(path)) return;
        long remaining = Math.max(0L, data.getLong(path + ".endsAt") - now);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.removeIf(line -> ChatColor.stripColor(line).startsWith("⌛ Tempo restante:"));
        lore.add(color("&e⌛ Tempo restante: &f" + formatRemaining(remaining)));
        meta.setLore(lore);
        item.setItemMeta(meta);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isRentalItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(msg("&cItens alugados não podem ser jogados fora."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isRentalItem);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        if (!isRentalItem(current) && !isRentalItem(cursor)) return;
        InventoryType topType = event.getView().getTopInventory().getType();
        if (topType != InventoryType.CRAFTING && topType != InventoryType.PLAYER) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player)
                player.sendMessage(msg("&cItens alugados não podem ser guardados em baús ou containers."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!isRentalItem(event.getOldCursor())) return;
        InventoryType topType = event.getView().getTopInventory().getType();
        if (topType != InventoryType.CRAFTING && topType != InventoryType.PLAYER) event.setCancelled(true);
    }

    private boolean canFit(Player player, ItemStack item) {
        int remaining = item.getAmount();
        for (ItemStack content : player.getInventory().getStorageContents()) {
            if (content == null || content.getType().isAir()) remaining -= item.getMaxStackSize();
            else if (content.isSimilar(item)) remaining -= Math.max(0, content.getMaxStackSize() - content.getAmount());
            if (remaining <= 0) return true;
        }
        return remaining <= 0;
    }

    private ItemStack actionIcon(Material material, String name, String description, String action) {
        ItemStack item = named(material, name, List.of(description));
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(menuKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack named(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setLore(lore.stream().map(RentalManager::color).toList());
        item.setItemMeta(meta);
        return item;
    }

    private List<String> append(List<String> original, String line) {
        List<String> result = original == null ? new ArrayList<>() : new ArrayList<>(original);
        result.add(line);
        return result;
    }

    private void frame(Inventory inv) {
        ItemStack pane = named(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of());
        int rows = inv.getSize() / 9;
        for (int slot=0;slot<inv.getSize();slot++) {
            int row=slot/9, col=slot%9;
            if ((row==0 || row==rows-1 || col==0 || col==8) && inv.getItem(slot)==null) inv.setItem(slot,pane);
        }
    }

    @EventHandler
    public void onMenu(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!title.equals(MAIN) && !title.equals(ITEMS) && !title.equals(PROPERTIES)
            && !title.equals(MINE) && !title.equals(DURATION)) return;
        event.setCancelled(true);
        int raw=event.getRawSlot();
        if (raw<0 || raw>=event.getView().getTopInventory().getSize()) return;
        ItemStack clicked=event.getCurrentItem();
        if (clicked==null || !clicked.hasItemMeta()) return;
        ItemMeta meta=clicked.getItemMeta();
        String action=meta.getPersistentDataContainer().get(menuKey, PersistentDataType.STRING);
        if (action==null && meta.hasLore()) action=meta.getLore().stream()
            .filter(line -> line.startsWith(HIDDEN)).map(line -> line.substring(HIDDEN.length())).findFirst().orElse("");
        if (action==null) return;

        if (action.equals("OPEN_RENTALS")) { openActiveRentals(player); return; }
        if (action.startsWith("RETURN:")) { returnRental(player, new String[]{"devolver", action.substring(7)}); return; }
        if (action.equals("OPEN_ITEMS")) { openItemListings(player); return; }
        if (action.equals("OPEN_PROPERTIES")) { openPropertyListings(player); return; }
        if (action.equals("OPEN_MINE")) { openMine(player); return; }
        if (action.equals("BACK_MAIN")) { openMain(player); return; }
        if (action.equals("CLOSE")) { player.closeInventory(); return; }
        if (action.equals("BACK_LIST")) {
            String pendingAction=pending.getOrDefault(player.getUniqueId(), "ITEM:");
            if (pendingAction.startsWith("ITEM:")) openItemListings(player); else openPropertyListings(player);
            return;
        }
        if (action.startsWith("ITEM:")) { openDuration(player, "ITEM", action.substring(5)); return; }
        if (action.startsWith("PROPERTY:")) { openDuration(player, "PROPERTY", action.substring(9)); return; }
        if (action.startsWith("CANCEL_ITEM:")) { cancelItemListing(player, action.substring(12)); return; }
        if (action.startsWith("CANCEL_PROPERTY:")) { cancelPropertyListing(player, action.substring(16)); return; }
        if (action.startsWith("DURATION:")) {
            String selected=pending.remove(player.getUniqueId());
            if (selected==null) return;
            String[] parts=selected.split(":",2);
            rentSelected(player, parts[0], parts[1], Integer.parseInt(action.substring(9)));
        }
    }

    private void cancelItemListing(Player owner, String id) {
        String path="item-listings."+id;
        if (!data.getBoolean(path+".active",false) || !owner.getUniqueId().toString().equals(data.getString(path+".owner"))) return;
        ItemStack item=data.getItemStack(path+".item");
        String ownerId = data.getString(path+".owner");
        String ownerName = data.getString(path+".owner-name", owner.getName());
        double rate = data.getDouble(path+".rate", 1);
        data.set(path,null);
        if (!save()) {
            data.set(path+".active", true);
            data.set(path+".owner", ownerId);
            data.set(path+".owner-name", ownerName);
            data.set(path+".rate", rate);
            data.set(path+".item", item);
            owner.sendMessage(msg("&cNão foi possível cancelar o anúncio."));
            return;
        }
        if (item!=null) {
            Map<Integer,ItemStack> overflow=owner.getInventory().addItem(item);
            for (ItemStack extra:overflow.values()) owner.getWorld().dropItemNaturally(owner.getLocation(),extra);
        }
        owner.sendMessage(msg("&aAnúncio cancelado; item devolvido."));
        openMine(owner);
    }

    private void cancelPropertyListing(Player owner, String claimId) {
        String path="property-listings."+claimId;
        if (!data.getBoolean(path+".active",false) || !owner.getUniqueId().toString().equals(data.getString(path+".owner"))) return;
        String ownerId = data.getString(path+".owner");
        String ownerName = data.getString(path+".owner-name", owner.getName());
        String world = data.getString(path+".world", owner.getWorld().getName());
        double rate = data.getDouble(path+".rate", 1);
        long createdAt = data.getLong(path+".createdAt", System.currentTimeMillis());
        data.set(path,null);
        if (save()) owner.sendMessage(msg("&aAnúncio de propriedade removido."));
        else {
            data.set(path+".active", true);
            data.set(path+".claim", claimId);
            data.set(path+".owner", ownerId);
            data.set(path+".owner-name", ownerName);
            data.set(path+".world", world);
            data.set(path+".rate", rate);
            data.set(path+".createdAt", createdAt);
            owner.sendMessage(msg("&cNão foi possível remover o anúncio."));
        }
        openMine(owner);
    }

    private void restoreItemListing(String id, ItemStack item, UUID owner, String ownerName, double rate) {
        String path="item-listings."+id;
        data.set(path+".active",true);
        data.set(path+".owner",owner.toString());
        data.set(path+".owner-name",ownerName);
        data.set(path+".rate",rate);
        data.set(path+".item",item);
    }

    private boolean save() {
        try { data.save(file); return true; }
        catch (Exception ex) { plugin.getLogger().severe("Falha ao salvar rentals.yml: "+ex.getMessage()); return false; }
    }

    private String msg(String text) {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix","&8[&5The World SMP&8] &r")+text);
    }
    private static String color(String text) { return ChatColor.translateAlternateColorCodes('&',text==null?"":text); }
    private String money(double amount) { return String.format(Locale.US,"%.2f",amount); }
}
