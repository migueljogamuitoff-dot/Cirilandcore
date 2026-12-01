package br.com.ciriland.core;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.scheduler.BukkitTask;

public final class WorkOrderManager implements Listener {
    private final CirilandCore plugin;
    private final ClaimsManager claims;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey shovelKey;
    private final Map<UUID, Selection> selections = new HashMap<>();
    private final Map<UUID, BukkitTask> previews = new HashMap<>();

    private static final class Selection {
        final UUID builder;
        final String claimId;
        Location first;
        Location second;
        Selection(UUID builder, String claimId) {
            this.builder = builder;
            this.claimId = claimId;
        }
    }

    public WorkOrderManager(CirilandCore plugin, ClaimsManager claims) {
        this.plugin = plugin;
        this.claims = claims;
        this.file = new File(plugin.getDataFolder(), "work-orders.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.shovelKey = new NamespacedKey(plugin, "work_selection_tool");
    }

    public boolean command(Player player, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("ajuda")) {
            help(player);
            return true;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "criar", "contratar" -> begin(player, args);
            case "confirmar" -> confirm(player);
            case "encerrar", "cancelar" -> endAsOwner(player, args);
            case "sair" -> leaveAsBuilder(player);
            case "status" -> status(player);
            default -> help(player);
        }
        return true;
    }

    private void help(Player player) {
        player.sendMessage(msg("&d&lSISTEMA DE OBRAS"));
        player.sendMessage(msg("&e/obra criar <jogador> &7- marca uma área no seu terreno e prepara o contrato"));
        player.sendMessage(msg("&e/obra confirmar &7- confirma os dois pontos da área"));
        player.sendMessage(msg("&e/obra encerrar <jogador> &7- encerra o trabalho"));
        player.sendMessage(msg("&e/obra sair &7- o contratado encerra sua participação"));
        player.sendMessage(msg("&e/obra status &7- mostra o contrato ativo"));
        player.sendMessage(msg("&7Pá de Obra: esquerdo = P1 | direito = P2"));
    }

    private void begin(Player owner, String[] args) {
        if (args.length < 2) {
            owner.sendMessage(msg("&cUse /obra criar <jogador>."));
            return;
        }
        Player builder = Bukkit.getPlayerExact(args[1]);
        if (builder == null || builder.equals(owner)) {
            owner.sendMessage(msg("&cO contratado precisa estar online e ser outro jogador."));
            return;
        }
        if (isContractor(builder)) {
            owner.sendMessage(msg("&cEsse jogador já possui uma obra ativa."));
            return;
        }
        String claimId = claims.claimIdAt(owner.getLocation());
        if (claimId == null || !claims.isClaimOwner(owner, claimId)) {
            owner.sendMessage(msg("&cEntre no seu próprio terreno para iniciar uma obra."));
            return;
        }
        Selection selection = new Selection(builder.getUniqueId(), claimId);
        selections.put(owner.getUniqueId(), selection);
        java.util.Map<Integer, ItemStack> leftovers = owner.getInventory().addItem(createShovel());
        for (ItemStack leftover : leftovers.values()) owner.getWorld().dropItemNaturally(owner.getLocation(), leftover);
        refreshPreview(owner);
        owner.sendMessage(msg("&aPá de Obra entregue para marcar a área de &f" + builder.getName() + "&a."));
        owner.sendMessage(msg("&7Clique esquerdo no primeiro canto e direito no segundo. Depois use &f/obra confirmar&7."));
    }

    private void confirm(Player owner) {
        Selection selection = selections.get(owner.getUniqueId());
        if (selection == null || selection.first == null || selection.second == null) {
            owner.sendMessage(msg("&cMarque os dois pontos com a Pá de Obra primeiro."));
            return;
        }
        if (!selection.first.getWorld().equals(selection.second.getWorld())
            || !claims.isAreaInsideClaim(owner, selection.claimId, selection.first, selection.second)) {
            owner.sendMessage(msg("&cA área inteira precisa ficar dentro do seu terreno."));
            return;
        }
        String key = "contracts." + selection.builder;
        if (data.getBoolean(key + ".active", false)) {
            owner.sendMessage(msg("&cEsse jogador já está em outra obra."));
            return;
        }
        int minX = Math.min(selection.first.getBlockX(), selection.second.getBlockX());
        int maxX = Math.max(selection.first.getBlockX(), selection.second.getBlockX());
        int minZ = Math.min(selection.first.getBlockZ(), selection.second.getBlockZ());
        int maxZ = Math.max(selection.first.getBlockZ(), selection.second.getBlockZ());
        long area = (long) (maxX - minX + 1) * (maxZ - minZ + 1);
        long maxArea = plugin.getConfig().getLong("work.max-area", 2500L);
        if (area > maxArea) {
            owner.sendMessage(msg("&cÁrea grande demais. Limite do sistema de obras: &f" + maxArea + " blocos&c."));
            return;
        }

        data.set(key + ".active", true);
        data.set(key + ".owner", owner.getUniqueId().toString());
        data.set(key + ".owner-name", owner.getName());
        data.set(key + ".builder-name", Bukkit.getOfflinePlayer(selection.builder).getName());
        data.set(key + ".claim", selection.claimId);
        data.set(key + ".world", selection.first.getWorld().getName());
        data.set(key + ".minX", minX);
        data.set(key + ".maxX", maxX);
        data.set(key + ".minZ", minZ);
        data.set(key + ".maxZ", maxZ);
        data.set(key + ".createdAt", System.currentTimeMillis());
        if (!save()) {
            data.set(key, null);
            owner.sendMessage(msg("&cNão foi possível salvar o contrato."));
            return;
        }

        Player builder = Bukkit.getPlayer(selection.builder);
        if (builder != null) {
            builder.sendMessage(msg("&aVocê foi contratado por &f" + owner.getName() + "&a para construir na área marcada."));
            builder.sendMessage(msg("&cFora da área você não poderá quebrar ou colocar blocos. Baús e containers são bloqueados."));
        }
        removeShovel(owner);
        selections.remove(owner.getUniqueId());
        cancelPreview(owner.getUniqueId());
        owner.sendMessage(msg("&aObra criada! &7O jogador &f" + (builder == null ? "contratado" : builder.getName()) + " &7só pode construir dentro da marcação."));
    }

    private void endAsOwner(Player owner, String[] args) {
        if (args.length < 2) {
            owner.sendMessage(msg("&cUse /obra encerrar <jogador>."));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        UUID builderId = target == null ? Bukkit.getOfflinePlayer(args[1]).getUniqueId() : target.getUniqueId();
        String key = "contracts." + builderId;
        if (!data.getBoolean(key + ".active", false)
            || !owner.getUniqueId().toString().equals(data.getString(key + ".owner"))) {
            owner.sendMessage(msg("&cVocê não tem uma obra ativa para esse jogador."));
            return;
        }
        data.set(key + ".active", false);
        if (save()) {
            owner.sendMessage(msg("&aContrato de obra encerrado."));
            if (target != null) target.sendMessage(msg("&cO dono encerrou sua permissão de construção."));
        }
    }

    private void leaveAsBuilder(Player builder) {
        String key = "contracts." + builder.getUniqueId();
        if (!data.getBoolean(key + ".active", false)) {
            builder.sendMessage(msg("&cVocê não tem uma obra ativa."));
            return;
        }
        data.set(key + ".active", false);
        if (save()) {
            builder.sendMessage(msg("&eVocê saiu da obra. Suas permissões de construção foram removidas."));
            UUID ownerId;
            try { ownerId = UUID.fromString(data.getString(key + ".owner", "")); }
            catch (IllegalArgumentException ex) { return; }
            Player owner = Bukkit.getPlayer(ownerId);
            if (owner != null) owner.sendMessage(msg("&eO contratado &f" + builder.getName() + " &esaiu da obra."));
        }
    }

    private void status(Player player) {
        String key = "contracts." + player.getUniqueId();
        if (data.getBoolean(key + ".active", false)) {
            player.sendMessage(msg("&d&lSUA OBRA"));
            player.sendMessage(msg("&7Contratante: &f" + data.getString(key + ".owner-name", "Jogador")));
            player.sendMessage(msg("&7Área: &f" + (data.getInt(key + ".maxX") - data.getInt(key + ".minX") + 1)
                + " x " + (data.getInt(key + ".maxZ") - data.getInt(key + ".minZ") + 1)));
            return;
        }
        String owner = player.getUniqueId().toString();
        var contracts = data.getConfigurationSection("contracts");
        boolean found = false;
        if (contracts != null) for (String id : contracts.getKeys(false)) {
            String path = "contracts." + id;
            if (!data.getBoolean(path + ".active", false) || !owner.equals(data.getString(path + ".owner"))) continue;
            player.sendMessage(msg("&aObra ativa: &f" + data.getString(path + ".builder-name", id)));
            found = true;
        }
        if (!found) player.sendMessage(msg("&7Você não possui contrato de obra ativo."));
    }

    public boolean isContractor(Player player) {
        return data.getBoolean("contracts." + player.getUniqueId() + ".active", false);
    }

    public boolean canWorkAt(Player player, Location location) {
        if (location == null || location.getWorld() == null || !isContractor(player)) return false;
        String path = "contracts." + player.getUniqueId();
        if (!location.getWorld().getName().equals(data.getString(path + ".world", ""))) return false;
        return location.getBlockX() >= data.getInt(path + ".minX")
            && location.getBlockX() <= data.getInt(path + ".maxX")
            && location.getBlockZ() >= data.getInt(path + ".minZ")
            && location.getBlockZ() <= data.getInt(path + ".maxZ");
    }

    @EventHandler
    public void selectWorkArea(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!isWorkShovel(player.getInventory().getItemInMainHand())) return;
        if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        event.setCancelled(true);
        String claimId = claims.claimIdAt(event.getClickedBlock().getLocation());
        if (claimId == null || !claims.isClaimOwner(player, claimId)) {
            player.sendMessage(msg("&cA Pá de Obra só marca áreas dentro do seu próprio terreno."));
            return;
        }
        Selection selection = selections.get(player.getUniqueId());
        if (selection == null || !selection.claimId.equals(claimId)) {
            player.sendMessage(msg("&cInicie a obra com /obra criar <jogador> primeiro."));
            return;
        }
        Location point = event.getClickedBlock().getLocation();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selection.first = point;
            player.sendMessage(msg("&aPonto 1 da obra marcado."));
        } else {
            selection.second = point;
            player.sendMessage(msg("&bPonto 2 da obra marcado."));
        }
        refreshPreview(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void blockBreak(BlockBreakEvent event) {
        if (!isContractor(event.getPlayer())) return;
        if (!canWorkAt(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(msg("&cVocê só pode quebrar blocos dentro da área da obra."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void blockPlace(BlockPlaceEvent event) {
        if (!isContractor(event.getPlayer())) return;
        if (!canWorkAt(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(msg("&cVocê só pode construir dentro da área da obra."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void containerAccess(PlayerInteractEvent event) {
        if (!isContractor(event.getPlayer()) || event.getClickedBlock() == null) return;
        BlockState state = event.getClickedBlock().getState();
        if (state instanceof Container || state.getType().name().contains("SHULKER_BOX")) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(msg("&cContratados não podem abrir baús, barris ou containers."));
        } else if (!canWorkAt(event.getPlayer(), event.getClickedBlock().getLocation())
            && event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_AIR) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void entityAccess(PlayerInteractEntityEvent event) {
        if (!isContractor(event.getPlayer())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage(msg("&cO contrato de obra permite apenas construção na área marcada."));
    }

    @EventHandler(ignoreCancelled = true)
    public void entityDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && isContractor(player)) event.setCancelled(true);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        cancelPreview(event.getPlayer().getUniqueId());
    }

    private boolean isWorkShovel(ItemStack item) {
        return item != null && item.getType() == Material.GOLDEN_SHOVEL && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(shovelKey, PersistentDataType.STRING);
    }

    private ItemStack createShovel() {
        ItemStack item = new ItemStack(Material.GOLDEN_SHOVEL);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&8[&dOBRA&8] &d&lPÁ DE TRABALHO"));
        meta.setLore(java.util.List.of(color("&7Clique esquerdo: marcar Ponto 1"),
            color("&7Clique direito: marcar Ponto 2"), color("&7Depois use /obra confirmar")));
        meta.getPersistentDataContainer().set(shovelKey, PersistentDataType.STRING, "work_area_v1");
        item.setItemMeta(meta);
        return item;
    }

    private void removeShovel(Player player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (isWorkShovel(item)) player.getInventory().setItem(slot, null);
        }
    }

    private void refreshPreview(Player player) {
        cancelPreview(player.getUniqueId());
        UUID id = player.getUniqueId();
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) { cancelPreview(id); return; }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!isWorkShovel(held)) return;
            Selection selection = selections.get(id);
            if (selection == null || selection.first == null) return;
            Location a = selection.first, b = selection.second;
            int minX = Math.min(a.getBlockX(), b == null ? a.getBlockX() : b.getBlockX());
            int maxX = Math.max(a.getBlockX(), b == null ? a.getBlockX() : b.getBlockX()) + 1;
            int minZ = Math.min(a.getBlockZ(), b == null ? a.getBlockZ() : b.getBlockZ());
            int maxZ = Math.max(a.getBlockZ(), b == null ? a.getBlockZ() : b.getBlockZ()) + 1;
            double y = player.getLocation().getY() + 0.2;
            drawEdge(player, a.getWorld(), minX, minZ, maxX, minZ, y);
            drawEdge(player, a.getWorld(), maxX, minZ, maxX, maxZ, y);
            drawEdge(player, a.getWorld(), maxX, maxZ, minX, maxZ, y);
            drawEdge(player, a.getWorld(), minX, maxZ, minX, minZ, y);
            player.sendActionBar(color(b == null ? "&dPonto 1 marcado &8• &fmarque o segundo canto" : "&dÁrea da obra selecionada &8• &f/obra confirmar"));
        }, 0L, 10L);
        previews.put(id, task);
    }

    private void drawEdge(Player player, org.bukkit.World world, double x1, double z1, double x2, double z2, double y) {
        int steps = Math.max(1, Math.min(80, (int) Math.ceil(Math.max(Math.abs(x2-x1), Math.abs(z2-z1)))));
        for (int i=0;i<=steps;i++) {
            double t=i/(double)steps;
            player.spawnParticle(Particle.HAPPY_VILLAGER, new Location(world, x1+(x2-x1)*t, y, z1+(z2-z1)*t), 1, 0, 0, 0, 0);
        }
    }

    private void cancelPreview(UUID id) {
        BukkitTask task = previews.remove(id);
        if (task != null) task.cancel();
    }

    private boolean save() {
        try { data.save(file); return true; }
        catch (Exception ex) {
            plugin.getLogger().severe("Falha ao salvar work-orders.yml: " + ex.getMessage());
            return false;
        }
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private String msg(String text) {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r") + text);
    }
}
