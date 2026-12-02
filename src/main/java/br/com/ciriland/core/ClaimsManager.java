package br.com.ciriland.core;

import java.io.File;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Monster;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityBreakDoorEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;

public final class ClaimsManager implements Listener {
    private final CirilandCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();
    private final Map<UUID, BukkitTask> previewTasks = new HashMap<>();
    private final NamespacedKey shovelKey;
    private final NamespacedKey petKey;
    private WorkOrderManager workOrders;
    private static final String TERRAIN_TITLE = color("&8Seus Terrenos");
    private static final String SETTINGS_TITLE = color("&8Configurações do Terreno");
    private static final String EXPANSION_TITLE = color("&8Expandir Terreno");
    private static final String DEPTH_SHOP_TITLE = color("&8Expansão Vertical do Terreno");
    private static final String INVITE_TITLE = color("&8Convidar Jogadores");
    private static final String MEMBERS_TITLE = color("&8Permissões do Terreno");
    private static final String VISITORS_TITLE = color("&8✦ Jogadores no Terreno");
    private static final String VISITOR_DETAIL_TITLE = color("&8✦ Gerenciar Visitante");
    private final Map<UUID, UUID> visitorTarget = new HashMap<>();
    private static final String DELETE_TITLE = color("&cConfirmar Remoção");
    private final Map<UUID, String> settingsView = new HashMap<>();
    private final Map<UUID, String> resizeClaims = new HashMap<>();
    private final Map<UUID, String> renameClaims = new java.util.concurrent.ConcurrentHashMap<>();

    public void setWorkOrderManager(WorkOrderManager manager) {
        this.workOrders = manager;
    }

    public ClaimsManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "claims.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.shovelKey = new NamespacedKey(plugin, "claim_selection_tool");
        this.petKey = new NamespacedKey(plugin, "theworld_pet");
    }

    public boolean isProtectionShovel(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_SHOVEL || !item.hasItemMeta()) return false;
        var meta = item.getItemMeta();
        if (meta.getPersistentDataContainer().has(shovelKey, PersistentDataType.STRING)) return true;
        // Migra automaticamente a pá entregue pela versão anterior do plugin.
        return meta.hasDisplayName() && meta.getDisplayName().equals(color("&6Pá de Proteção"));
    }

    public void markProtectionShovel(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_SHOVEL) return;
        var meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(shovelKey, PersistentDataType.STRING, "ciriland_claim_tool_v1");
        item.setItemMeta(meta);
    }

    public boolean command(Player p, String[] args) {
        if (args.length == 0) {
            openTerrains(p);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "criar" -> create(p);
            case "terrenos" -> openTerrains(p);
            case "nome" -> renameClaim(p, args);
            case "redimensionar" -> beginResize(p);
            case "confirmar-redimensionar" -> confirmResize(p);
            case "deletar", "apagar" -> {
                String claimId = findClaim(p.getLocation());
                if (claimId == null || !isClaimOwner(p, claimId))
                    p.sendMessage(msg("&cVocê precisa estar dentro do seu próprio terreno."));
                else confirmDelete(p, claimId);
            }
            case "info" -> info(p);
            case "players", "jogadores" -> {
                String id = findClaim(p.getLocation());
                if (id == null || !isClaimOwner(p, id)) p.sendMessage(msg("&cFique no seu terreno para gerenciar visitantes."));
                else openVisitors(p, id);
            }
            case "convidar" -> invite(p, args);
            case "aceitar" -> accept(p);
            case "sair" -> leave(p);
            default -> p.sendMessage(msg("&cUse /terreno para ver os comandos."));
        }
        return true;
    }

    private boolean isSurvival(World world) {
        return world != null && world.getName().equalsIgnoreCase(plugin.getConfig().getString("worlds.survival", "world"));
    }

    private boolean isSpecialClaimWorld(World world) {
        if (world == null) return false;
        String name = world.getName();
        return world.getEnvironment() == World.Environment.NETHER
            || world.getEnvironment() == World.Environment.THE_END
            || name.equalsIgnoreCase(plugin.getConfig().getString("worlds.nether-lobby", "nether_lobby"))
            || name.equalsIgnoreCase(plugin.getConfig().getString("worlds.end-lobby", "end_lobby"));
    }

    private boolean canUseClaimWorld(Player player, World world) {
        if (world == null || player == null) return false;
        if (isSurvival(world)) return true;
        if (!isSpecialClaimWorld(world)) return false;
        ProgressionManager progression = plugin.getProgressionManager();
        return progression != null && progression.canCreateNetherEndClaims(player);
    }

    @EventHandler
    public void select(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        ItemStack held = p.getInventory().getItemInMainHand();
        if (!isProtectionShovel(held)) return;
        if (e.getAction() != Action.LEFT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        e.setCancelled(true);
        if (!canUseClaimWorld(p, p.getWorld())) {
            p.sendMessage(msg("&cA seleção de terrenos no Nether/End é exclusiva de DONO/ADMIN. No Survival, todos podem usar."));
            return;
        }
        Block clicked = e.getClickedBlock();
        if (clicked == null) return;
        Location point = clicked.getLocation();
        UUID playerId = p.getUniqueId();
        if (resizeClaims.containsKey(playerId)) {
            if (!p.isSneaking()) {
                p.sendMessage(msg("&eAgache para marcar os novos limites do terreno."));
                return;
            }
            if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
                pos1.put(playerId, point);
                pos2.remove(playerId);
                p.sendMessage(msg("&aNovo ponto 1 marcado. Agache e clique esquerdo no segundo canto."));
                refreshPreview(p);
                return;
            }
            if (pos1.get(playerId) == null) {
                p.sendMessage(msg("&cPrimeiro agache e clique com o direito no novo ponto 1."));
                return;
            }
            pos2.put(playerId, point);
            p.sendMessage(msg("&bNovo ponto 2 marcado. Aplicando redimensionamento..."));
            refreshPreview(p);
            confirmResize(p);
            return;
        }
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1.put(playerId, point);
            p.sendMessage(msg("&a&lPONTO 1 &7marcado em &f" + coords(point)));
        } else {
            pos2.put(playerId, point);
            p.sendMessage(msg("&b&lPONTO 2 &7marcado em &f" + coords(point)));
        }
        saveSelection(p);
        refreshPreview(p);
    }

    private void saveSelection(Player p) {
        String base = "selections." + p.getUniqueId();
        Location a = pos1.get(p.getUniqueId());
        Location b = pos2.get(p.getUniqueId());
        data.set(base + ".pos1", null);
        data.set(base + ".pos2", null);
        if (a != null && a.getWorld() != null) {
            data.set(base + ".pos1.world", a.getWorld().getName());
            data.set(base + ".pos1.x", a.getBlockX());
            data.set(base + ".pos1.y", a.getBlockY());
            data.set(base + ".pos1.z", a.getBlockZ());
        }
        if (b != null && b.getWorld() != null) {
            data.set(base + ".pos2.world", b.getWorld().getName());
            data.set(base + ".pos2.x", b.getBlockX());
            data.set(base + ".pos2.y", b.getBlockY());
            data.set(base + ".pos2.z", b.getBlockZ());
        }
        try { data.save(file); } catch (Exception ex) { plugin.getLogger().warning("Não foi possível salvar a seleção de terreno: " + ex.getMessage()); }
    }

    private void loadSelection(Player p) {
        String base = "selections." + p.getUniqueId();
        for (int index = 1; index <= 2; index++) {
            String key = base + ".pos" + index;
            String worldName = data.getString(key + ".world");
            if (worldName == null) continue;
            World world = Bukkit.getWorld(worldName);
            if (world == null) continue;
            Location point = new Location(world, data.getInt(key + ".x"), data.getInt(key + ".y"), data.getInt(key + ".z"));
            if (index == 1) pos1.put(p.getUniqueId(), point); else pos2.put(p.getUniqueId(), point);
        }
    }

    @EventHandler
    public void onSelectionJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        loadSelection(p);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            // Dono e Mãe do Cirilo01 têm voo permanente em qualquer mundo e terreno.
            if (p.getName().equalsIgnoreCase("Cirilo01") || p.getName().equalsIgnoreCase("Maedocirilo01")) {
                if (p.getGameMode() != org.bukkit.GameMode.CREATIVE && p.getGameMode() != org.bukkit.GameMode.SPECTATOR)
                    p.setAllowFlight(true);
            }
            if (isProtectionShovel(p.getInventory().getItemInMainHand())) refreshPreview(p);
        }, 2L);
    }

    @EventHandler
    public void onProtectionShovelHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        ItemStack next = p.getInventory().getItem(event.getNewSlot());
        if (!isProtectionShovel(next)) {
            cancelPreview(p.getUniqueId());
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isProtectionShovel(p.getInventory().getItemInMainHand())) refreshPreview(p);
        }, 1L);
    }

    @EventHandler
    public void onProtectionShovelSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            if (isProtectionShovel(player.getInventory().getItemInMainHand())) refreshPreview(player);
            else cancelPreview(player.getUniqueId());
        }, 1L);
    }

    @EventHandler
    public void onProtectionShovelInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int hotbarButton = event.getHotbarButton();
        boolean hotbarHasShovel = hotbarButton >= 0
            && isProtectionShovel(player.getInventory().getItem(hotbarButton));
        if (!isProtectionShovel(event.getCurrentItem()) && !isProtectionShovel(event.getCursor())
            && !hotbarHasShovel) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            if (isProtectionShovel(player.getInventory().getItemInMainHand())) refreshPreview(player);
        }, 1L);
    }

    private void cancelPreview(UUID id) {
        BukkitTask task = previewTasks.remove(id);
        if (task != null) task.cancel();
    }

    private void refreshPreview(Player player) {
        UUID id = player.getUniqueId();
        BukkitTask old = previewTasks.remove(id);
        if (old != null) old.cancel();

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    BukkitTask current = previewTasks.remove(id);
                    if (current != null) current.cancel();
                    return;
                }
                Location a = pos1.get(id), b = pos2.get(id);
                if (a == null && b == null && !resizeClaims.containsKey(id)) {
                    BukkitTask current = previewTasks.remove(id);
                    if (current != null) current.cancel();
                    return;
                }
                showSelection(player);
            }
        }, 0L, 10L);
        previewTasks.put(id, task);
    }

    private void showSelection(Player p) {
        if (!isProtectionShovel(p.getInventory().getItemInMainHand())) return;
        UUID ownerId = p.getUniqueId();
        Location a = pos1.get(ownerId);
        Location b = pos2.get(ownerId);
        List<Player> viewers = new ArrayList<>();
        // Sempre pública: qualquer jogador próximo que segure a pá de proteção vê a prévia.
        for (Player online : p.getWorld().getPlayers()) {
            if (online.equals(p) || (isProtectionShovel(online.getInventory().getItemInMainHand())
                && online.getLocation().distanceSquared(p.getLocation()) <= 16384.0))
                viewers.add(online);
        }
        if (a == null && b == null) {
            String resizing = resizeClaims.get(ownerId);
            if (resizing != null) for (Player viewer : viewers) showClaimOutline(viewer, resizing);
            return;
        }

        double minX, maxX, minZ, maxZ;
        if (a != null && b != null && a.getWorld() != null && a.getWorld().equals(b.getWorld())) {
            minX = Math.min(a.getBlockX(), b.getBlockX());
            maxX = Math.max(a.getBlockX(), b.getBlockX()) + 1.0;
            minZ = Math.min(a.getBlockZ(), b.getBlockZ());
            maxZ = Math.max(a.getBlockZ(), b.getBlockZ()) + 1.0;
        } else {
            Location point = a != null ? a : b;
            minX = point.getBlockX() - 1.0;
            maxX = point.getBlockX() + 2.0;
            minZ = point.getBlockZ() - 1.0;
            maxZ = point.getBlockZ() + 2.0;
        }

        World world = (a != null ? a : b).getWorld();
        if (world == null || !world.equals(p.getWorld())) return;
        double y = p.getLocation().getY() + 0.25;

        // Envia os mesmos pontos de partícula ao dono e, se habilitado, aos jogadores próximos.
        for (Player viewer : viewers) {
            drawEdge(viewer, world, minX, minZ, maxX, minZ, y);
            drawEdge(viewer, world, maxX, minZ, maxX, maxZ, y);
            drawEdge(viewer, world, maxX, maxZ, minX, maxZ, y);
            drawEdge(viewer, world, minX, maxZ, minX, minZ, y);
        }

        // Limites verticais: a proteção vale do fundo do mundo até a altura máxima.
        double[][] corners = {{minX,minZ},{maxX,minZ},{maxX,maxZ},{minX,maxZ}};
        String resizingId = resizeClaims.get(ownerId);
        if (resizingId != null) for (Player viewer : viewers) showClaimOutline(viewer, resizingId);
        double bottom = Math.max(world.getMinHeight(), Math.min(255, Math.min(a != null ? a.getBlockY() : b.getBlockY(), b != null ? b.getBlockY() : a.getBlockY())));
        double top = Math.min(255, world.getMaxHeight() - 1);
        for (Player viewer : viewers) {
            for (double[] corner : corners) {
                for (double py = bottom; py <= top; py += 8.0)
                    particle(viewer, world, corner[0], py, corner[1]);
                particle(viewer, world, corner[0], top, corner[1]);
            }
            drawEdge(viewer, world, minX, minZ, maxX, minZ, bottom);
            drawEdge(viewer, world, maxX, minZ, maxX, maxZ, bottom);
            drawEdge(viewer, world, maxX, maxZ, minX, maxZ, bottom);
            drawEdge(viewer, world, minX, maxZ, minX, minZ, bottom);
            drawEdge(viewer, world, minX, minZ, maxX, minZ, top);
            drawEdge(viewer, world, maxX, minZ, maxX, maxZ, top);
            drawEdge(viewer, world, maxX, maxZ, minX, maxZ, top);
            drawEdge(viewer, world, minX, maxZ, minX, minZ, top);
        }

        if (a != null && b == null) {
            p.sendActionBar(color("&aPonto 1 marcado &8• &fAgora clique com o direito no segundo canto"));
        } else if (a != null && b != null) {
            long area = (long)(Math.abs(a.getBlockX() - b.getBlockX()) + 1)
                * (Math.abs(a.getBlockZ() - b.getBlockZ()) + 1);
            p.sendActionBar(color("&dÁrea selecionada: &f" + area + " blocos &8• &e/terreno criar"));
        }
    }

    private void showClaimOutline(Player player, String id) {
        String path = "claims." + id;
        World world = Bukkit.getWorld(data.getString(path + ".world", ""));
        if (world == null || !world.equals(player.getWorld())) return;
        double minX = data.getInt(path + ".minX");
        double maxX = data.getInt(path + ".maxX") + 1.0;
        double minZ = data.getInt(path + ".minZ");
        double maxZ = data.getInt(path + ".maxZ") + 1.0;
        double bottom = Math.max(world.getMinHeight(), data.getInt(path + ".minY", world.getMinHeight()));
        double top = Math.min(255, world.getMaxHeight() - 1);
        drawEdge(player, world, minX, minZ, maxX, minZ, bottom);
        drawEdge(player, world, maxX, minZ, maxX, maxZ, bottom);
        drawEdge(player, world, maxX, maxZ, minX, maxZ, bottom);
        drawEdge(player, world, minX, maxZ, minX, minZ, bottom);
        drawEdge(player, world, minX, minZ, maxX, minZ, top);
        drawEdge(player, world, maxX, minZ, maxX, maxZ, top);
        drawEdge(player, world, maxX, maxZ, minX, maxZ, top);
        drawEdge(player, world, minX, maxZ, minX, minZ, top);
        double[][] corners = {{minX,minZ},{maxX,minZ},{maxX,maxZ},{minX,maxZ}};
        for (double[] corner : corners) {
            for (double y = bottom; y <= top; y += 8.0) particle(player, world, corner[0], y, corner[1]);
            particle(player, world, corner[0], top, corner[1]);
        }
    }

    private void drawEdge(Player p, World world, double x1, double z1, double x2, double z2, double y) {
        double distance = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        int steps = Math.max(1, Math.min(100, (int)Math.ceil(distance * 2.0)));
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            particle(p, world, x1 + (x2 - x1) * t, y, z1 + (z2 - z1) * t);
        }
    }

    private void particle(Player p, World w, double x, double y, double z) {
        Location point = new Location(w, x, y, z);
        p.spawnParticle(org.bukkit.Particle.END_ROD, point, 2, 0.015, 0.015, 0.015, 0.005);
        p.spawnParticle(org.bukkit.Particle.ELECTRIC_SPARK, point, 1, 0.02, 0.02, 0.02, 0.01);
    }

    @EventHandler
    public void onSelectionQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        BukkitTask task = previewTasks.remove(id);
        if (task != null) task.cancel();
        saveSelection(event.getPlayer());
        // Mantém os dois pontos salvos para que a seleção reapareça ao reconectar.
        resizeClaims.remove(id);
        renameClaims.remove(id);
    }

    private void create(Player p) {
        if (!canUseClaimWorld(p, p.getWorld())) {
            p.sendMessage(msg("&cNo Nether e no End, somente jogadores com tag DONO/ADMIN podem criar terrenos. Os demais usam o Survival."));
            return;
        }
        int ownedBefore = ownedClaims(p).size();
        int maxClaims = plugin.getConfig().getInt("claims.max-claims-per-player", 2);
        // Reserva até dois terrenos extras para as dimensões/lobbies exclusivos do DONO/ADMIN.
        if (!isSurvival(p.getWorld()) && isSpecialClaimWorld(p.getWorld())) maxClaims += 2;
        if (ownedBefore >= maxClaims) {
            p.sendMessage(msg("&cVocê já possui o limite de &f" + maxClaims + " &cterrenos."));
            return;
        }
        Location a = pos1.get(p.getUniqueId()), b = pos2.get(p.getUniqueId());
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) {
            p.sendMessage(msg("&cUse a pá: clique esquerdo no primeiro canto e direito no segundo."));
            return;
        }
        int minX=Math.min(a.getBlockX(),b.getBlockX()), maxX=Math.max(a.getBlockX(),b.getBlockX());
        int minZ=Math.min(a.getBlockZ(),b.getBlockZ()), maxZ=Math.max(a.getBlockZ(),b.getBlockZ());
        long area=(long)(maxX-minX+1)*(maxZ-minZ+1);
        int minArea=plugin.getConfig().getInt("claims.min-area", 25);
        int maxArea=plugin.getConfig().getInt("claims.max-area", 10000);
        if (area < minArea || area > maxArea) {
            p.sendMessage(msg("&cÁrea inválida. Limite: &f"+minArea+" até "+maxArea+" blocos."));
            return;
        }
        var section = data.getConfigurationSection("claims");
        if (section != null) for (String id : section.getKeys(false)) {
            String path="claims."+id;
            if (!a.getWorld().getName().equalsIgnoreCase(data.getString(path+".world",""))) continue;
            if (overlap(minX,maxX,minZ,maxZ,data.getInt(path+".minX"),data.getInt(path+".maxX"),
                data.getInt(path+".minZ"),data.getInt(path+".maxZ"))) {
                p.sendMessage(msg("&cEssa seleção cruza um terreno já protegido."));
                return;
            }
        }
        String id=UUID.randomUUID().toString(), path="claims."+id;
        data.set(path+".owner",p.getUniqueId().toString());
        data.set(path+".world",a.getWorld().getName());
        data.set(path+".minX",minX); data.set(path+".maxX",maxX);
        data.set(path+".minZ",minZ); data.set(path+".maxZ",maxZ);
        data.set(path+".members", List.of());
        data.set(path+".name", "Terreno " + (ownedBefore + 1));
        data.set(path+".max-area", maxArea);
        data.set(path+".minY", Math.max(a.getWorld().getMinHeight(), Math.min(a.getBlockY(), b.getBlockY())));
        data.set(path+".depth-expansion", data.getInt(path+".depth-expansion",0));
        data.set(path+".maxY", Math.min(255, a.getWorld().getMaxHeight() - 1));
        data.set(path+".disable-explosions", false);
        data.set(path+".disable-mobs", false);
        data.set(path+".public", false);
        data.set(path+".disable-visitor-pickup", false);
        if (!save()) { data.set(path, null); p.sendMessage(msg("&cErro ao salvar o terreno. Tente novamente.")); return; }
        // Mantém os dois cantos selecionados: ao segurar a pá, o dono continua vendo o terreno.
        refreshPreview(p);
        p.sendMessage(msg("&a&lTERRENO CRIADO! &7Sua área está protegida."));
        p.sendMessage(msg("&7Tamanho: &f"+(maxX-minX+1)+" x "+(maxZ-minZ+1)+" &8| &7Área: &f"+area));
        renameClaims.put(p.getUniqueId(), id);
        p.sendMessage(msg("&eDigite no chat o nome do seu terreno (até 32 caracteres)."));
    }

    private void delete(Player p) {
        String id=findClaim(p.getLocation());
        if (id==null || !p.getUniqueId().toString().equals(data.getString("claims."+id+".owner"))) {
            p.sendMessage(msg("&cVocê precisa estar dentro do seu próprio terreno."));
            return;
        }
        data.set("claims."+id, null);
        if (save()) p.sendMessage(msg("&aTerreno removido com sucesso."));
        else p.sendMessage(msg("&cNão foi possível salvar a remoção."));
    }

    private void info(Player p) {
        String id=findClaim(p.getLocation());
        if (id==null) { p.sendMessage(msg("&eEsta área não possui proteção.")); return; }
        String owner=data.getString("claims."+id+".owner","");
        String nick;
        try { nick=Bukkit.getOfflinePlayer(UUID.fromString(owner)).getName(); }
        catch (Exception ex) { nick="Jogador"; }
        p.sendMessage(msg("&d&lTERRENO"));
        p.sendMessage(msg("&7Dono: &f"+(nick==null?"Jogador":nick)));
        p.sendMessage(msg("&7Membros: &f"+data.getStringList("claims."+id+".members").size()));
    }

    public boolean isInsideClaim(Location location) {
        return findClaim(location) != null;
    }

    /** Retorna o centro aproximado do terreno que pertence ao jogador. */
    public Location getOwnedClaimCenter(UUID owner) {
        if (owner == null) return null;
        var section = data.getConfigurationSection("claims");
        if (section == null) return null;
        for (String id : section.getKeys(false)) {
            String path = "claims." + id;
            if (!owner.toString().equals(data.getString(path + ".owner"))) continue;
            World world = Bukkit.getWorld(data.getString(path + ".world", ""));
            if (world == null) continue;
            int x = (data.getInt(path + ".minX") + data.getInt(path + ".maxX")) / 2;
            int z = (data.getInt(path + ".minZ") + data.getInt(path + ".maxZ")) / 2;
            int y = Math.max(world.getMinHeight() + 1, world.getHighestBlockYAt(x, z) + 1);
            return new Location(world, x, y, z);
        }
        return null;
    }

    /** Lista os baús normais já existentes no terreno do dono, somente em chunks carregados. */
    public List<Location> getOwnedClaimChestLocations(UUID owner) {
        List<Location> result = new ArrayList<>();
        if (owner == null) return result;
        for (World world : Bukkit.getWorlds()) {
            for (org.bukkit.Chunk chunk : world.getLoadedChunks()) {
                for (org.bukkit.block.BlockState state : chunk.getTileEntities()) {
                    if (!(state instanceof org.bukkit.block.Chest)) continue;
                    Location location = state.getLocation();
                    if (isOwnedClaimLocation(owner, location)) result.add(location.clone());
                }
            }
        }
        return result;
    }

    /** Confirma que a posição pertence a uma claim cujo proprietário é este UUID. */
    public boolean isOwnedClaimLocation(UUID owner, Location location) {
        if (owner == null || location == null || location.getWorld() == null) return false;
        String id = findClaim(location);
        return id != null && owner.toString().equals(data.getString("claims." + id + ".owner"));
    }

    private String findClaim(Location l) {
        if (l.getWorld()==null) return null;
        var section=data.getConfigurationSection("claims");
        if (section==null) return null;
        for (String id:section.getKeys(false)) {
            String path="claims."+id;
            if (!l.getWorld().getName().equalsIgnoreCase(data.getString(path+".world",""))) continue;
            int maxY = Math.min(255, l.getWorld().getMaxHeight() - 1);
            int surfaceY = l.getWorld().getHighestBlockYAt(l.getBlockX(), l.getBlockZ());
            int extraDepth = Math.max(0, data.getInt(path + ".depth-expansion", 0));
            int minY = Math.max(l.getWorld().getMinHeight(), 20 - extraDepth);
            if (l.getBlockX()>=data.getInt(path+".minX") && l.getBlockX()<=data.getInt(path+".maxX")
                && l.getBlockZ()>=data.getInt(path+".minZ") && l.getBlockZ()<=data.getInt(path+".maxZ")
                && l.getBlockY() >= minY && l.getBlockY() <= maxY) return id;
        }
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void restrictNaturalMobsInsideClaims(CreatureSpawnEvent event) {
        if (findClaim(event.getLocation()) == null) return;
        EntityType type = event.getEntityType();
        boolean allowedSpawnerMob = event.getSpawnReason() == SpawnReason.SPAWNER;
        // CUSTOM é reservado aqui para os pets criados pelo próprio Core.
        boolean petOrCoreEntity = event.getSpawnReason() == SpawnReason.CUSTOM;
        if (!allowedSpawnerMob && !petOrCoreEntity) event.setCancelled(true);
    }

    private void invite(Player p, String[] args) {
        if (args.length < 2) {
            String id = findClaim(p.getLocation());
            if (id == null || !isClaimOwner(p, id)) {
                p.sendMessage(msg("&cFique no seu terreno para convidar alguém."));
                return;
            }
            openInviteMenu(p, id);
            return;
        }
        String id = findClaim(p.getLocation());
        if (id == null || !isClaimOwner(p, id)) {
            p.sendMessage(msg("&cFique dentro do seu terreno para convidar."));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || target.equals(p)) {
            p.sendMessage(msg("&cJogador não encontrado ou inválido."));
            return;
        }
        sendInvite(p, target, id);
    }

    private void accept(Player p) {
        var invites = data.getConfigurationSection("invites." + p.getUniqueId());
        if (invites == null || invites.getKeys(false).isEmpty()) {
            p.sendMessage(msg("&cVocê não tem convites pendentes."));
            return;
        }
        String id = invites.getKeys(false).iterator().next();
        acceptClaimInvite(p, id);
    }

    private boolean hasPendingInvite(Player player, String id) {
        return id != null && data.getBoolean("invites." + player.getUniqueId() + "." + id, false);
    }

    private void acceptClaimInvite(Player player, String id) {
        String path = "claims." + id;
        if (!hasPendingInvite(player, id)) {
            player.sendMessage(msg("&cVocê não tem convite pendente para este terreno."));
            return;
        }
        if (!data.contains(path)) {
            data.set("invites." + player.getUniqueId() + "." + id, null);
            save();
            player.sendMessage(msg("&cEste convite expirou."));
            return;
        }
        List<String> members = data.getStringList(path + ".members");
        if (!members.contains(player.getUniqueId().toString())) members.add(player.getUniqueId().toString());
        data.set(path + ".members", members);
        List<String> guests = data.getStringList(path + ".guest-members");
        if (!guests.contains(player.getUniqueId().toString())) guests.add(player.getUniqueId().toString());
        data.set(path + ".guest-members", guests);
        data.set("invites." + player.getUniqueId() + "." + id, null);
        if (save()) {
            player.sendMessage(msg("&aVocê aceitou o convite e agora é membro do terreno &f"
                + data.getString(path + ".name", "Terreno") + "&a."));
        } else player.sendMessage(msg("&cNão foi possível aceitar o convite. Tente novamente."));
    }

    private void leave(Player p) {
        String id=findClaim(p.getLocation());
        if (id==null) { p.sendMessage(msg("&cVocê não está em um terreno.")); return; }
        List<String> members=data.getStringList("claims."+id+".members");
        if (!members.remove(p.getUniqueId().toString())) { p.sendMessage(msg("&cVocê não é membro deste terreno.")); return; }
        data.set("claims."+id+".members",members);
        List<String> guests=data.getStringList("claims."+id+".guest-members");
        guests.remove(p.getUniqueId().toString());
        data.set("claims."+id+".guest-members",guests);
        if (save()) p.sendMessage(msg("&aVocê saiu do terreno."));
    }

    public boolean canBuildAt(Player p, Location l) {
        if (hasFullClaimAccess(p)) return true;
        if (workOrders != null && workOrders.isContractor(p)) return workOrders.canWorkAt(p, l);
        String id=findClaim(l);
        if (id==null) return true;
        String uuid=p.getUniqueId().toString();
        String ownerRaw=data.getString("claims."+id+".owner","");
        if(!ownerRaw.isEmpty()&&plugin.getClanManager()!=null) {
            try {
                UUID owner=UUID.fromString(ownerRaw);
                if(plugin.getClanManager().isSameClan(p.getUniqueId(),owner))
                    return plugin.getClanManager().canBuildInClanClaim(p,owner);
            } catch(IllegalArgumentException ignored) {}
        }
        if (data.getBoolean("claims."+id+".public", false) || uuid.equals(ownerRaw)
            || data.getStringList("claims."+id+".members").contains(uuid)) return true;
        return data.getBoolean("claims." + id + ".visitor-permissions." + uuid + ".build", false);
    }

    /** Bloqueia farm de XP/tags em terrenos alheios, mesmo se o terreno for público ou o jogador tiver bypass. */
    public boolean canEarnProgressAt(Player p, Location l) {
        if (l == null || l.getWorld() == null || !isSurvival(l.getWorld())) return true;
        String id = findClaim(l);
        if (id == null) return true;
        String uuid = p.getUniqueId().toString();
        return uuid.equals(data.getString("claims." + id + ".owner"))
            || data.getStringList("claims." + id + ".members").contains(uuid);
    }

    public boolean isAreaInsideClaim(Player owner, String claimId, Location a, Location b) {
        if (claimId == null || a == null || b == null || a.getWorld() == null || b.getWorld() == null
            || !a.getWorld().equals(b.getWorld()) || !isClaimOwner(owner, claimId)) return false;
        String path = "claims." + claimId;
        if (!a.getWorld().getName().equalsIgnoreCase(data.getString(path + ".world", ""))) return false;
        int minX = Math.min(a.getBlockX(), b.getBlockX());
        int maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ());
        int maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        return minX >= data.getInt(path + ".minX") && maxX <= data.getInt(path + ".maxX")
            && minZ >= data.getInt(path + ".minZ") && maxZ <= data.getInt(path + ".maxZ");
    }

    public String claimIdAt(Location location) {
        return findClaim(location);
    }

    public boolean isClaimOwner(Player player, String id) {
        return id != null && player.getUniqueId().toString().equals(data.getString("claims." + id + ".owner"));
    }

    public boolean isClaimMember(UUID member, String id) {
        return id != null && data.getStringList("claims." + id + ".members").contains(member.toString());
    }

    public boolean canFlyAt(Player player, Location location) {
        if (player != null && (hasFullClaimAccess(player)
            || player.hasPermission("ciriland.rank.dono") || player.hasPermission("ciriland.kit.dono"))) return true;
        if (location == null || location.getWorld() == null || !isSurvival(location.getWorld())) return false;
        String id = findClaim(location);
        if (id == null) return false;
        return isClaimOwner(player, id) || isClaimMember(player.getUniqueId(), id);
    }

    public boolean addRentalMember(String id, UUID member) {
        if (id == null || !data.contains("claims." + id)) return false;
        List<String> members = data.getStringList("claims." + id + ".members");
        if (!members.contains(member.toString())) {
            members.add(member.toString());
            data.set("claims." + id + ".members", members);
            if (!save()) return false;
        }
        return true;
    }

    public void removeRentalMember(String id, UUID member, boolean wasAlreadyMember) {
        if (wasAlreadyMember || id == null || !data.contains("claims." + id)) return;
        List<String> members = data.getStringList("claims." + id + ".members");
        if (members.remove(member.toString())) {
            data.set("claims." + id + ".members", members);
            save();
        }
    }

    private boolean hasRentableFlightRank(Player player) {
        if ((player.getName().equalsIgnoreCase("Cirilo01") || player.getName().equalsIgnoreCase("Maedocirilo01")) || player.hasPermission("ciriland.admin")
            || player.hasPermission("ciriland.rank.dono") || player.hasPermission("ciriland.kit.dono")
            || player.hasPermission("ciriland.rank.vip") || player.hasPermission("ciriland.rank.supervip"))
            return true;
        if (plugin.getEconomyMarketKits() == null) return false;
        String rank = plugin.getEconomyMarketKits().storedRank(player);
        return rank.equals("vip") || rank.equals("supervip");
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlightToggle(PlayerToggleFlightEvent event) {
        if (!event.isFlying()) return;
        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE
            || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        if (!hasRentableFlightRank(player) || !canFlyAt(player, player.getLocation())) {
            event.setCancelled(true);
            player.setFlying(false);
            player.setAllowFlight(false);
            player.sendMessage(msg("&cO voo VIP só funciona no seu terreno ou em um terreno que compartilhou com você, no Survival."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void updateFlightPermission(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || (from.getWorld().equals(to.getWorld())
            && from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
            && from.getBlockZ() == to.getBlockZ())) return;
        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE
            || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        refreshFlightPermission(player, to);
    }


    private void refreshFlightPermission(Player player, Location location) {
        if (player == null || !player.isOnline()
            || player.getGameMode() == org.bukkit.GameMode.CREATIVE
            || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        ProgressionManager progression = plugin.getProgressionManager();
        boolean owner = (progression != null && progression.isServerOwner(player))
            || player.hasPermission("ciriland.rank.dono") || player.hasPermission("ciriland.kit.dono")
            || player.hasPermission("ciriland.admin") || player.hasPermission("ciriland.rank.admin")
            || player.isOp();
        boolean allowed = owner || (hasRentableFlightRank(player) && canFlyAt(player, location));
        if (allowed) {
            if (!player.getAllowFlight()) {
                player.setAllowFlight(true);
                if (!owner) player.sendActionBar(color("&aVoo liberado neste terreno"));
            }
        } else if (player.getAllowFlight()) {
            if (player.isFlying()) player.setFlying(false);
            player.setAllowFlight(false);
        }
    }

    public void refreshFlightPermission(Player player) {
        if (player != null) refreshFlightPermission(player, player.getLocation());
    }

    @EventHandler
    public void onFlightJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> refreshFlightPermission(event.getPlayer()));
    }

    private String blockLocationKey(Location l) {
        return l.getWorld().getName()+":"+l.getBlockX()+":"+l.getBlockY()+":"+l.getBlockZ();
    }

    private String findClaimColumn(Location l) {
        if(l==null||l.getWorld()==null)return null;
        var section=data.getConfigurationSection("claims");
        if(section==null)return null;
        for(String id:section.getKeys(false)){
            String path="claims."+id;
            if(!l.getWorld().getName().equalsIgnoreCase(data.getString(path+".world","")))continue;
            if(l.getBlockX()>=data.getInt(path+".minX")&&l.getBlockX()<=data.getInt(path+".maxX")
                &&l.getBlockZ()>=data.getInt(path+".minZ")&&l.getBlockZ()<=data.getInt(path+".maxZ"))return id;
        }
        return null;
    }

    private boolean canBuildInClaimColumn(Player player,String id) {
        if(id==null)return true;
        if(hasFullClaimAccess(player)||isClaimOwner(player,id)||isClaimMember(player.getUniqueId(),id))return true;
        String ownerRaw=data.getString("claims."+id+".owner","");
        if(!ownerRaw.isEmpty()&&plugin.getClanManager()!=null){
            try{
                UUID owner=UUID.fromString(ownerRaw);
                if(plugin.getClanManager().isSameClan(player.getUniqueId(),owner))
                    return plugin.getClanManager().canBuildInClanClaim(player,owner);
            }catch(IllegalArgumentException ignored){}
        }
        String uuid=player.getUniqueId().toString();
        return data.getBoolean("claims."+id+".public",false)
            ||data.getBoolean("claims."+id+".visitor-permissions."+uuid+".build",false);
    }

    @EventHandler(ignoreCancelled=true)
    public void breakBlock(BlockBreakEvent e) {
        if(!isSurvival(e.getBlock().getWorld()))return;
        Location at=e.getBlock().getLocation();
        String placedOreClaim=data.getString("placed-ores."+blockLocationKey(at),"");
        if(!placedOreClaim.isEmpty()){
            if(!canBuildInClaimColumn(e.getPlayer(),placedOreClaim))deny(e.getPlayer(),e);
            else data.set("placed-ores."+blockLocationKey(at),null);
            return;
        }
        String claim=findClaim(at);
        if(claim==null||canBuildAt(e.getPlayer(),at))return;
        // Apenas minérios naturais são mineráveis livremente dentro da proteção.
        if(isMineableOre(e.getBlock().getType()))return;
        deny(e.getPlayer(),e);
    }

    private boolean isMineableOre(Material material) {
        String name=material.name();
        return name.endsWith("_ORE") || material==Material.ANCIENT_DEBRIS;
    }

    @EventHandler(ignoreCancelled=true)
    public void protectEndermanBlocks(EntityChangeBlockEvent event) {
        if(event.getEntityType()!=EntityType.ENDERMAN || !isSurvival(event.getBlock().getWorld()))return;
        if(findClaim(event.getBlock().getLocation())!=null)event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled=true)
    public void protectZombieDoors(EntityBreakDoorEvent event) {
        if(isSurvival(event.getBlock().getWorld()) && findClaim(event.getBlock().getLocation())!=null)
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled=true)
    public void protectDoorsFromMobInteraction(EntityInteractEvent event) {
        if(!(event.getEntity() instanceof Monster) || !isSurvival(event.getBlock().getWorld()))return;
        String name=event.getBlock().getType().name();
        if((name.contains("DOOR") || name.contains("TRAPDOOR")) && findClaim(event.getBlock().getLocation())!=null)
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled=true)
    public void placeBlock(BlockPlaceEvent e) {
        if(!isSurvival(e.getBlock().getWorld()))return;
        Location at=e.getBlock().getLocation();
        String columnClaim=findClaimColumn(at);
        if(!canBuildAt(e.getPlayer(),at) && !canBuildInClaimColumn(e.getPlayer(),columnClaim)){
            deny(e.getPlayer(),e);return;
        }
        if(columnClaim!=null&&isMineableOre(e.getBlockPlaced().getType()))
            data.set("placed-ores."+blockLocationKey(at),columnClaim);
    }
    @EventHandler(ignoreCancelled=true)
    public void bucketEmpty(PlayerBucketEmptyEvent e) {
        if (isSurvival(e.getBlock().getWorld()) && !canBuildAt(e.getPlayer(),e.getBlock().getLocation())) {
            e.setCancelled(true); e.getPlayer().sendMessage(msg("&cVocê não pode usar baldes neste terreno."));
        }
    }
    @EventHandler(ignoreCancelled=true)
    public void bucketFill(PlayerBucketFillEvent e) {
        if (isSurvival(e.getBlock().getWorld()) && !canBuildAt(e.getPlayer(),e.getBlock().getLocation())) {
            e.setCancelled(true); e.getPlayer().sendMessage(msg("&cVocê não pode usar baldes neste terreno."));
        }
    }
    @EventHandler(ignoreCancelled=true)
    public void interact(PlayerInteractEvent e) {
        // Wind Charges são habilidade de mobilidade/combate: podem ser usadas dentro de terrenos
        // protegidos, sem liberar construção nem destruição de blocos.
        if (e.getItem() != null && e.getItem().getType() == Material.WIND_CHARGE) return;
        if(e.getClickedBlock()==null||!isSurvival(e.getPlayer().getWorld())) return;
        String clanClaim=findClaim(e.getClickedBlock().getLocation());
        if(clanClaim!=null&&plugin.getClanManager()!=null) {
            String ownerRaw=data.getString("claims."+clanClaim+".owner","");
            try {
                UUID owner=UUID.fromString(ownerRaw);
                if(plugin.getClanManager().isSameClan(e.getPlayer().getUniqueId(),owner)) {
                    Material type=e.getClickedBlock().getType(); String typeName=type.name();
                    String permission=e.getClickedBlock().getState() instanceof org.bukkit.block.Container
                        ?"containers":(typeName.contains("DOOR")||typeName.contains("TRAPDOOR")||typeName.contains("GATE")||typeName.contains("BUTTON")||typeName.contains("LEVER")?"doors":"interact");
                    if(!plugin.getClanManager().canUseInClanClaim(e.getPlayer(),owner,permission)) {
                        e.setCancelled(true);
                        e.getPlayer().sendMessage(msg("&cSeu cargo não tem permissão para usar isso no terreno do clã."));
                    }
                    return;
                }
            } catch(IllegalArgumentException ignored) {}
        }
        if (canInteractAt(e.getPlayer(), e.getClickedBlock().getLocation())) return;
        Material m=e.getClickedBlock().getType();
        String n=m.name();
        if (e.getClickedBlock().getState() instanceof org.bukkit.block.Container
            || n.contains("DOOR") || n.contains("TRAPDOOR") || n.contains("BUTTON")
            || n.contains("LEVER") || n.contains("GATE") || n.contains("BARREL")
            || n.contains("SHULKER_BOX") || n.equals("CRAFTING_TABLE") || n.equals("ANVIL")
            || n.equals("CHIPPED_ANVIL") || n.equals("DAMAGED_ANVIL")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(msg("&cEste terreno pertence a outro jogador."));
        }
    }
    @EventHandler(ignoreCancelled=true)
    public void interactEntity(PlayerInteractEntityEvent e) {
        if (isSurvival(e.getPlayer().getWorld()) && !canInteractAt(e.getPlayer(), e.getRightClicked().getLocation())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(msg("&cVocê não pode interagir com entidades neste terreno."));
        }
    }
    @EventHandler(ignoreCancelled=true)
    public void damageEntity(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !isSurvival(e.getEntity().getWorld())) return;
        if (canBuildAt(p,e.getEntity().getLocation())) return;
        Entity target=e.getEntity();
        if(target instanceof Monster
            && !target.getPersistentDataContainer().has(new NamespacedKey(plugin,"ciriland_spawner_mob"),PersistentDataType.BYTE))
            return;
        e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void explosion(EntityExplodeEvent e) {
        if (!isSurvival(e.getLocation().getWorld())) return;
        boolean windCharge = e.getEntity().getType() == EntityType.WIND_CHARGE;
        String sourceClaim = findClaim(e.getLocation());
        if (sourceClaim != null && data.getBoolean("claims." + sourceClaim + ".disable-explosions", false)) {
            if (!windCharge) { e.setCancelled(true); return; }
            // Mantém o impulso da Wind Charge, mas nunca deixa danificar os blocos do terreno.
            e.blockList().clear();
            e.setYield(0.0f);
            return;
        }
        e.blockList().removeIf(b -> {
            String id = findClaim(b.getLocation());
            return id != null && data.getBoolean("claims." + id + ".disable-explosions", false);
        });
        if (windCharge) { e.blockList().clear(); e.setYield(0.0f); }
    }

    @EventHandler(ignoreCancelled=true)
    public void explosionPrime(ExplosionPrimeEvent e) {
        if (!isSurvival(e.getEntity().getWorld())) return;
        if (e.getEntity().getType() == EntityType.WIND_CHARGE) return;
        String id = findClaim(e.getEntity().getLocation());
        if (id != null && data.getBoolean("claims." + id + ".disable-explosions", false)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled=true)
    public void blockExplosion(BlockExplodeEvent e) {
        if (!isSurvival(e.getBlock().getWorld())) return;
        String sourceClaim = findClaim(e.getBlock().getLocation());
        if (sourceClaim != null && data.getBoolean("claims." + sourceClaim + ".disable-explosions", false)) {
            e.setCancelled(true);
            return;
        }
        e.blockList().removeIf(b -> {
            String id = findClaim(b.getLocation());
            return id != null && data.getBoolean("claims." + id + ".disable-explosions", false);
        });
    }



    private void renameClaim(Player p, String[] args) {
        if(args.length<2){p.sendMessage(msg("&eUse /terrenos nome <nome> estando no terreno."));return;}
        String id=findClaim(p.getLocation());
        if(id==null||!isClaimOwner(p,id)){p.sendMessage(msg("&cFique no seu terreno para renomear."));return;}
        String name=String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length));
        renameClaimTo(p, id, name);
    }
    private void beginResize(Player p) {
        String id=findClaim(p.getLocation());
        if(id==null||!isClaimOwner(p,id)){p.sendMessage(msg("&cFique no seu terreno para redimensionar."));return;}
        beginResize(p, id);
    }
    private void beginResize(Player p, String id) {
        if (!isClaimOwner(p, id)) return;
        resizeClaims.put(p.getUniqueId(), id);
        pos1.remove(p.getUniqueId());
        pos2.remove(p.getUniqueId());
        p.closeInventory();
        p.sendMessage(msg("&eEditor ativado! Segure a pá, agache e clique com o direito no novo canto 1."));
        p.sendMessage(msg("&7Depois agache e clique com o esquerdo no novo canto 2. A borda antiga continuará visível."));
        refreshPreview(p);
    }
    private void confirmResize(Player p) {
        String id=resizeClaims.get(p.getUniqueId());
        Location a=pos1.get(p.getUniqueId()),b=pos2.get(p.getUniqueId());
        if(id==null||a==null||b==null||!isClaimOwner(p,id)){p.sendMessage(msg("&cAtive o redimensionamento e marque os dois cantos."));return;}
        if(a.getWorld()==null||!a.getWorld().equals(b.getWorld())||!a.getWorld().getName().equals(data.getString("claims."+id+".world",""))){p.sendMessage(msg("&cSeleção em mundo inválido."));return;}
        int minX=Math.min(a.getBlockX(),b.getBlockX()),maxX=Math.max(a.getBlockX(),b.getBlockX());
        int minZ=Math.min(a.getBlockZ(),b.getBlockZ()),maxZ=Math.max(a.getBlockZ(),b.getBlockZ());
        long area=(long)(maxX-minX+1)*(maxZ-minZ+1);
        int minimumArea = plugin.getConfig().getInt("claims.min-area", 25);
        if (area < minimumArea) {
            p.sendMessage(msg("&cA nova área precisa ter pelo menos &f" + minimumArea + " blocos."));
            return;
        }
        if(area>data.getInt("claims."+id+".max-area",plugin.getConfig().getInt("claims.max-area",1000))){p.sendMessage(msg("&cÁrea maior que sua expansão disponível."));return;}
        var section=data.getConfigurationSection("claims");
        if(section!=null)for(String other:section.getKeys(false)){
            if(other.equals(id))continue;String path="claims."+other;
            if(a.getWorld().getName().equals(data.getString(path+".world",""))&&overlap(minX,maxX,minZ,maxZ,data.getInt(path+".minX"),data.getInt(path+".maxX"),data.getInt(path+".minZ"),data.getInt(path+".maxZ"))){p.sendMessage(msg("&cA seleção cruza outro terreno."));return;}
        }
        String path="claims."+id;
        data.set(path+".minX",minX);data.set(path+".maxX",maxX);data.set(path+".minZ",minZ);data.set(path+".maxZ",maxZ);
        data.set(path+".minY",Math.max(a.getWorld().getMinHeight(),Math.min(a.getBlockY(),b.getBlockY())));
        data.set(path+".maxY",Math.min(255,a.getWorld().getMaxHeight()-1));
        if(save()){
            resizeClaims.remove(p.getUniqueId());
            p.sendMessage(msg("&aTerreno redimensionado com sucesso."));
            pos1.put(p.getUniqueId(), new Location(a.getWorld(), minX, a.getBlockY(), minZ));
            pos2.put(p.getUniqueId(), new Location(a.getWorld(), maxX, b.getBlockY(), maxZ));
            refreshPreview(p);
        }
    }


    private void frameTerrainMenu(Inventory inv) {
        ItemStack pane = menuItem(Material.GRAY_STAINED_GLASS_PANE, "&r", "&8The World SMP");
        int rows = inv.getSize() / 9;
        for (int slot = 0; slot < inv.getSize(); slot++) {
            int row = slot / 9, col = slot % 9;
            if ((row == 0 || row == rows - 1 || col == 0 || col == 8) && inv.getItem(slot) == null)
                inv.setItem(slot, pane);
        }
    }

    private ItemStack menuItem(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        List<String> lines = new ArrayList<>();
        for (String line : lore) lines.add(color(line));
        meta.setLore(lines);
        item.setItemMeta(meta);
        return item;
    }

    private String itemTag(ItemStack item, String prefix) {
        if (item == null || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return null;
        for (String line : item.getItemMeta().getLore()) {
            String marker = color("&0" + prefix);
            if (line.startsWith(marker)) return line.substring(marker.length());
        }
        return null;
    }

    private String formatMoney(double amount) {
        return String.format(java.util.Locale.forLanguageTag("pt-BR"), "%,.0f", amount);
    }

    private List<String> ownedClaims(Player player) {
        List<String> ids = new ArrayList<>();
        var section = data.getConfigurationSection("claims");
        if (section != null) for (String id : section.getKeys(false)) {
            if (player.getUniqueId().toString().equals(data.getString("claims." + id + ".owner"))) ids.add(id);
        }
        return ids;
    }

    public void openTerrains(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, TERRAIN_TITLE);
        String playerId = player.getUniqueId().toString();
        Map<String, String> visibleClaims = new java.util.LinkedHashMap<>();
        var claimsSection = data.getConfigurationSection("claims");
        if (claimsSection != null) {
            for (String id : claimsSection.getKeys(false)) {
                String path = "claims." + id;
                if (playerId.equals(data.getString(path + ".owner"))) visibleClaims.put(id, "DONO");
                else if (data.getStringList(path + ".members").contains(playerId)) {
                    boolean guest = data.getStringList(path + ".guest-members").contains(playerId);
                    visibleClaims.put(id, guest ? "CONVIDADO" : "MEMBRO");
                }
            }
        }
        int[] slots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43};
        int index = 0;
        for (Map.Entry<String,String> entry : visibleClaims.entrySet()) {
            if (index >= slots.length) break;
            String id=entry.getKey(), role=entry.getValue(), path="claims."+id;
            String name=data.getString(path+".name","Terreno"), ownerName="Jogador";
            try {
                String rawOwner=data.getString(path+".owner","");
                String cached=Bukkit.getOfflinePlayer(UUID.fromString(rawOwner)).getName();
                if(cached!=null) ownerName=cached;
            } catch(Exception ignored) {}
            Material icon=role.equals("DONO")?Material.GRASS_BLOCK:role.equals("CONVIDADO")?Material.WRITABLE_BOOK:Material.OAK_DOOR;
            List<String> lore=new ArrayList<>();
            lore.add(role.equals("DONO")?color("&6Seu terreno"):role.equals("CONVIDADO")?color("&eVocê é convidado deste terreno"):color("&aVocê é membro deste terreno"));
            lore.add(color("&7Dono: &f"+ownerName));
            lore.add(color("&eClique esquerdo: teleportar"));
            if(role.equals("DONO")) lore.add(color("&eClique direito: configurações"));
            lore.add(color("&0CLAIM:"+id));
            ItemStack item=new ItemStack(icon);
            ItemMeta meta=item.getItemMeta();
            meta.setDisplayName(color("&a"+name));
            meta.setLore(lore);
            item.setItemMeta(meta);
            inv.setItem(slots[index++],item);
        }
        if(visibleClaims.isEmpty()) inv.setItem(22,menuItem(Material.BARRIER,"&cVocê ainda não possui terrenos compartilhados","&7Quando alguém adicionar você a um terreno,","&7ele aparecerá aqui."));
        else if(visibleClaims.size()>slots.length) inv.setItem(4,menuItem(Material.PAPER,"&eMostrando os primeiros "+slots.length+" terrenos","&7Há mais terrenos compartilhados ou próprios."));
        inv.setItem(49,menuItem(Material.EMERALD_BLOCK,"&aCriar terreno","&7Crie uma área usando sua seleção atual","&7Limite inicial: &f"+plugin.getConfig().getInt("claims.max-area",1000)+" blocos","&0ACTION:CREATE"));
        inv.setItem(45,menuItem(Material.BARRIER,"&cFechar","&0ACTION:CLOSE"));
        frameTerrainMenu(inv);
        player.openInventory(inv);
    }

    private List<String> appendLore(List<String> lore, String line) {
        List<String> result = lore == null ? new ArrayList<>() : new ArrayList<>(lore);
        result.add(line);
        return result;
    }

    private void teleportToClaim(Player player, String id) {
        CombatManager combat = plugin.getCombatManager();
        if (combat != null && combat.isInCombat(player)) {
            player.sendMessage(msg("&cVocê não pode teleportar para um terreno durante o combate."));
            return;
        }
        World world = Bukkit.getWorld(data.getString("claims." + id + ".world", ""));
        if (world == null) {
            player.sendMessage(msg("&cO mundo deste terreno não está disponível."));
            return;
        }
        int x = (data.getInt("claims." + id + ".minX") + data.getInt("claims." + id + ".maxX")) / 2;
        int z = (data.getInt("claims." + id + ".minZ") + data.getInt("claims." + id + ".maxZ")) / 2;
        player.closeInventory();
        player.teleportAsync(new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5));
    }

    private String state(String path) {
        return data.getBoolean(path, false) ? "&aATIVADO" : "&cDESATIVADO";
    }

    private void removeMobsFromClaim(String id) {
        String path = "claims." + id;
        World world = Bukkit.getWorld(data.getString(path + ".world", ""));
        if (world == null) return;
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof org.bukkit.entity.Mob)) continue;
            if (id.equals(findClaim(entity.getLocation()))) entity.remove();
        }
    }

    private void openSettings(Player player, String id) {
        if (!isClaimOwner(player, id)) return;
        settingsView.put(player.getUniqueId(), id);
        String path = "claims." + id;
        Inventory inv = Bukkit.createInventory(null, 54, SETTINGS_TITLE);
        inv.setItem(10, menuItem(Material.TNT, "&cExplosões: " + state(path + ".disable-explosions"),
            "&7Impede que explosões destruam blocos", "&0SETTING:disable-explosions"));
        inv.setItem(12, menuItem(Material.ZOMBIE_SPAWN_EGG, "&eSurgimento de mobs: " + state(path + ".disable-mobs"),
            "&7Impede o surgimento natural de mobs", "&0SETTING:disable-mobs"));
        inv.setItem(14, menuItem(Material.OAK_FENCE_GATE, "&aTerreno público: " + state(path + ".public"),
            "&7Todos podem construir e interagir", "&0SETTING:public"));
        inv.setItem(16, menuItem(Material.HOPPER, "&bBloquear coleta de drops: " + state(path + ".disable-visitor-pickup"),
            "&7Impede visitantes de pegar itens caídos", "&0SETTING:disable-visitor-pickup"));
        inv.setItem(28, menuItem(Material.WRITABLE_BOOK, "&dPermissões e membros",
            "&7Veja quem tem acesso e remova membros", "&0ACTION:MEMBERS"));
        inv.setItem(30, menuItem(Material.PLAYER_HEAD, "&aConvidar amigo",
            "&7Envie um convite para alguém online", "&0ACTION:INVITE"));
        inv.setItem(32, menuItem(Material.GOLD_INGOT, "&6Expandir terreno",
            "&7Compre mais capacidade para esta área", "&0ACTION:EXPANSION"));
        inv.setItem(34, menuItem(Material.GOLDEN_SHOVEL, "&eRedimensionar terreno",
            "&7Agache + clique direito para o novo canto 1", "&7Agache + clique esquerdo para o novo canto 2",
            "&0ACTION:RESIZE"));
        inv.setItem(36, menuItem(Material.PLAYER_HEAD, "&bJogadores no terreno",
            "&7Veja todos que estão dentro da sua área",
            "&7Configure permissões ou bana visitantes",
            "&0ACTION:VISITORS"));
        inv.setItem(38, menuItem(Material.NAME_TAG, "&fRenomear terreno",
            "&7Você poderá digitar o nome no chat", "&0ACTION:RENAME"));
        inv.setItem(40, menuItem(Material.DEEPSLATE, "&bExpansão para Baixo",
            "&7Aumente a proteção vertical do terreno", "&0ACTION:DEPTH_SHOP"));
        inv.setItem(42, menuItem(Material.BARRIER, "&cExcluir terreno",
            "&7Remove permanentemente esta proteção", "&0ACTION:DELETE"));
        inv.setItem(49, menuItem(Material.ARROW, "&fVoltar aos terrenos", "&0ACTION:BACK"));
        frameTerrainMenu(inv);
        player.openInventory(inv);
    }

    public void openDepthShop(Player player) {
        if(!isSurvival(player.getWorld())){player.sendMessage(msg("&cA expansão vertical só pode ser comprada no Survival."));return;}
        String id=findClaim(player.getLocation());
        if(id==null||!isClaimOwner(player,id)){player.sendMessage(msg("&cFique dentro do seu terreno para comprar expansão para baixo."));return;}
        settingsView.put(player.getUniqueId(),id);
        int current=Math.max(0,data.getInt("claims."+id+".depth-expansion",0));
        Inventory inv=Bukkit.createInventory(null,27,DEPTH_SHOP_TITLE);
        int[] slots={10,13,16};int[] amounts={30,60,120};double[] prices={15000,27000,48000};
        Material[] icons={Material.IRON_INGOT,Material.GOLD_INGOT,Material.DIAMOND};
        for(int i=0;i<amounts.length;i++)inv.setItem(slots[i],menuItem(icons[i],"&b+"+amounts[i]+" blocos para baixo",
            "&7Limite atual: &fY"+(20-current),
            "&7Novo limite: &fY"+Math.max(-64,20-current-amounts[i]),
            "&7Preço: &e"+formatMoney(prices[i])+" moedas","&aClique para comprar","&0DEPTH:"+amounts[i]));
        inv.setItem(22,menuItem(Material.ARROW,"&fVoltar à loja","&0ACTION:BACK"));
        frameTerrainMenu(inv);player.openInventory(inv);
    }

    private void purchaseDepth(Player player,String id,int amount) {
        if(!isClaimOwner(player,id)||!List.of(30,60,120).contains(amount))return;
        EconomyMarketKits economy=plugin.getEconomyMarketKits();
        if(economy==null){player.sendMessage(msg("&cA economia não está disponível."));return;}
        double price=amount==30?15000:amount==60?27000:48000;
        if(economy.balance(player.getUniqueId())<price){player.sendMessage(msg("&cSaldo insuficiente. Preço: &e"+formatMoney(price)+" moedas."));return;}
        String path="claims."+id+".depth-expansion";int old=data.getInt(path,0);
        data.set(path,old+amount);
        if(!save()){data.set(path,old);player.sendMessage(msg("&cNão foi possível salvar a expansão."));return;}
        if(!economy.withdrawBalance(player.getUniqueId(),price)){data.set(path,old);save();player.sendMessage(msg("&cCompra cancelada: falha ao debitar saldo."));return;}
        player.sendMessage(msg("&aProteção expandida! Agora alcança a camada &fY"+Math.max(-64,20-old-amount)+"&a."));
        openDepthShop(player);
    }

    private void openExpansion(Player player, String id) {
        if (!isClaimOwner(player, id)) return;
        settingsView.put(player.getUniqueId(), id);
        String path = "claims." + id;
        int current = data.getInt(path + ".max-area", plugin.getConfig().getInt("claims.max-area", 1000));
        Inventory inv = Bukkit.createInventory(null, 27, EXPANSION_TITLE);
        int[] slots = {10, 12, 14, 16};
        int[] amounts = {250, 500, 750, 1000};
        Material[] icons = {Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.NETHERITE_INGOT};
        for (int i = 0; i < amounts.length; i++) {
            int amount = amounts[i];
            double price = defaultExpansionPrice(amount);
            inv.setItem(slots[i], menuItem(icons[i], "&6+" + amount + " blocos",
                "&7Limite atual: &f" + current,
                "&7Novo limite: &f" + (current + amount),
                "&7Preço: &e" + formatMoney(price) + " moedas",
                "&aClique para comprar",
                "&0EXPAND:" + amount));
        }
        inv.setItem(22, menuItem(Material.ARROW, "&fVoltar", "&0ACTION:BACK"));
        frameTerrainMenu(inv);
        player.openInventory(inv);
    }

    private double defaultExpansionPrice(int amount) {
        return switch (amount) {
            case 250 -> 2500;
            case 500 -> 5000;
            case 750 -> 8500;
            case 1000 -> 12000;
            default -> 0;
        };
    }

    private void purchaseExpansion(Player player, String id, int amount) {
        if (!isClaimOwner(player, id) || (amount != 250 && amount != 500 && amount != 750 && amount != 1000)) return;
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if (economy == null) {
            player.sendMessage(msg("&cA economia do servidor não está disponível."));
            return;
        }
        String path = "claims." + id;
        int oldLimit = data.getInt(path + ".max-area", plugin.getConfig().getInt("claims.max-area", 1000));
        int cap = plugin.getConfig().getInt("claims.max-area-cap", 10000);
        if (oldLimit + amount > cap) {
            player.sendMessage(msg("&cEssa compra ultrapassaria o limite máximo de &f" + cap + " blocos."));
            return;
        }
        double price = plugin.getConfig().getDouble("claims.expansion-prices." + amount, defaultExpansionPrice(amount));
        if (!Double.isFinite(price) || price <= 0 || economy.balance(player.getUniqueId()) < price) {
            player.sendMessage(msg("&cSaldo insuficiente. Preço: &e" + formatMoney(price) + " moedas."));
            return;
        }
        data.set(path + ".max-area", oldLimit + amount);
        if (!save()) {
            data.set(path + ".max-area", oldLimit);
            player.sendMessage(msg("&cNão foi possível salvar a expansão."));
            return;
        }
        if (!economy.withdrawBalance(player.getUniqueId(), price)) {
            data.set(path + ".max-area", oldLimit);
            save();
            player.sendMessage(msg("&cCompra cancelada: não foi possível debitar o saldo."));
            return;
        }
        player.sendMessage(msg("&aExpansão comprada! Seu limite agora é &f" + (oldLimit + amount) + " blocos."));
        openExpansion(player, id);
    }

    private void openInviteMenu(Player player, String id) {
        if (!isClaimOwner(player, id)) return;
        settingsView.put(player.getUniqueId(), id);
        Inventory inv = Bukkit.createInventory(null, 54, INVITE_TITLE);
        List<String> members = data.getStringList("claims." + id + ".members");
        int slot = 10;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(player) || members.contains(online.getUniqueId().toString())) continue;
            if (slot > 43) break;
            inv.setItem(slot, menuItem(Material.PLAYER_HEAD, "&a" + online.getName(),
                "&7Clique para enviar um convite", "&0INVITE:" + online.getUniqueId()));
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
        inv.setItem(49, menuItem(Material.ARROW, "&fVoltar", "&0ACTION:BACK"));
        frameTerrainMenu(inv);
        player.openInventory(inv);
        if (slot == 10) player.sendMessage(msg("&eNenhum jogador online disponível para convidar."));
    }

    private void openMembers(Player player, String id) {
        if (!isClaimOwner(player, id)) return;
        settingsView.put(player.getUniqueId(), id);
        Inventory inv = Bukkit.createInventory(null, 54, MEMBERS_TITLE);
        List<String> members = data.getStringList("claims." + id + ".members");
        int slot = 10;
        for (String member : members) {
            if (slot > 43) break;
            String name = "Jogador";
            try {
                String cached = Bukkit.getOfflinePlayer(UUID.fromString(member)).getName();
                if (cached != null) name = cached;
            } catch (Exception ignored) { }
            inv.setItem(slot, menuItem(Material.NAME_TAG, "&e" + name,
                "&7Acesso de membro: &aCONCEDIDO",
                "&cClique para revogar o acesso",
                "&0MEMBER:" + member));
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
        if (members.isEmpty()) inv.setItem(22, menuItem(Material.BARRIER, "&7Nenhum membro adicionado"));
        inv.setItem(49, menuItem(Material.ARROW, "&fVoltar", "&0ACTION:BACK"));
        frameTerrainMenu(inv);
        player.openInventory(inv);
    }

    private void sendInvite(Player owner, Player target, String id) {
        if (!isClaimOwner(owner, id) || target.equals(owner)) return;
        if (data.getStringList("claims." + id + ".members").contains(target.getUniqueId().toString())) {
            owner.sendMessage(msg("&eEsse jogador já é membro do terreno."));
            return;
        }
        data.set("invites." + target.getUniqueId() + "." + id, true);
        if (save()) {
            target.sendMessage(msg("&aVocê recebeu um convite para o terreno &f"
                + data.getString("claims." + id + ".name", "Terreno") + " &ade &f" + owner.getName()
                + "&a. Use &f/terrenos aceitar&a para aceitar."));
            owner.sendMessage(msg("&aConvite enviado para &f" + target.getName() + "."));
        } else owner.sendMessage(msg("&cNão foi possível salvar o convite."));
    }

    private void removeMember(Player owner, String id, String member) {
        if (!isClaimOwner(owner, id)) return;
        List<String> members = data.getStringList("claims." + id + ".members");
        if (!members.remove(member)) return;
        data.set("claims." + id + ".members", members);
        List<String> guests = data.getStringList("claims." + id + ".guest-members");
        guests.remove(member);
        data.set("claims." + id + ".guest-members", guests);
        if (save()) owner.sendMessage(msg("&aAcesso do membro revogado."));
        else owner.sendMessage(msg("&cNão foi possível salvar a alteração."));
        openMembers(owner, id);
    }

    private void renameClaimTo(Player player, String id, String rawName) {
        if (!isClaimOwner(player, id)) return;
        String name = ChatColor.stripColor(rawName == null ? "" : rawName).trim();
        name = name.replaceAll("[^\\p{L}\\p{N} _-]", "");
        if (name.length() > 32) name = name.substring(0, 32);
        if (name.isBlank()) {
            player.sendMessage(msg("&cNome inválido. Use letras, números, espaços, _ ou -."));
            return;
        }
        String old = data.getString("claims." + id + ".name", "Terreno");
        data.set("claims." + id + ".name", name);
        if (save()) player.sendMessage(msg("&aTerreno renomeado para &f" + name + "."));
        else {
            data.set("claims." + id + ".name", old);
            player.sendMessage(msg("&cNão foi possível salvar o novo nome."));
        }
    }

    @EventHandler
    public void onRenameChat(AsyncPlayerChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        String claimId = renameClaims.remove(playerId);
        if (claimId == null) return;
        event.setCancelled(true);
        String input = event.getMessage();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null || !player.isOnline() || !isClaimOwner(player, claimId)) return;
            renameClaimTo(player, claimId, input);
            openSettings(player, claimId);
        });
    }

    private void confirmDelete(Player player, String id) {
        if (!isClaimOwner(player, id)) return;
        Inventory inv = Bukkit.createInventory(null, 27, DELETE_TITLE);
        inv.setItem(11, menuItem(Material.RED_CONCRETE, "&cSim, excluir",
            "&7Esta ação não pode ser desfeita", "&0DELETE:CONFIRM"));
        inv.setItem(15, menuItem(Material.GREEN_CONCRETE, "&aCancelar", "&0DELETE:CANCEL"));
        settingsView.put(player.getUniqueId(), id);
        frameTerrainMenu(inv);
        player.openInventory(inv);
    }

    private void deleteClaim(Player player, String id) {
        if (!isClaimOwner(player, id)) return;
        data.set("claims." + id, null);
        if (save()) {
            player.closeInventory();
            settingsView.remove(player.getUniqueId());
            player.sendMessage(msg("&aTerreno excluído com sucesso."));
        } else player.sendMessage(msg("&cNão foi possível salvar a exclusão."));
    }

    private void openVisitors(Player owner, String id) {
        if (!isClaimOwner(owner, id)) return;
        settingsView.put(owner.getUniqueId(), id);
        Inventory inv = Bukkit.createInventory(null, 54, VISITORS_TITLE);
        int slot = 10;
        int count = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(owner) || !id.equals(findClaim(online.getLocation()))) continue;
            if (slot > 43) break;
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta meta = head.getItemMeta();
            if (meta instanceof org.bukkit.inventory.meta.SkullMeta skull) skull.setOwningPlayer(online);
            meta.setDisplayName(color("&b" + online.getName()));
            meta.setLore(List.of(color("&7Está dentro deste terreno agora"),
                color("&eClique para gerenciar permissões"),
                color("&cVocê também pode banir este jogador"),
                color("&0VISITOR:" + online.getUniqueId())));
            head.setItemMeta(meta);
            inv.setItem(slot, head);
            slot++;
            if (slot % 9 == 8) slot += 2;
            count++;
        }
        if (count == 0) inv.setItem(22, menuItem(Material.BARRIER, "&7Nenhum visitante online",
            "&7Quando alguém entrar no terreno, aparecerá aqui."));
        inv.setItem(49, menuItem(Material.ARROW, "&fVoltar", "&0ACTION:BACK"));
        frameTerrainMenu(inv);
        owner.openInventory(inv);
    }

    private void openVisitorDetail(Player owner, String id, UUID target) {
        if (!isClaimOwner(owner, id) || target.equals(owner.getUniqueId())) return;
        visitorTarget.put(owner.getUniqueId(), target);
        settingsView.put(owner.getUniqueId(), id);
        String base = "claims." + id + ".visitor-permissions." + target;
        String name = Bukkit.getOfflinePlayer(target).getName();
        if (name == null) name = "Jogador";
        Inventory inv = Bukkit.createInventory(null, 27, VISITOR_DETAIL_TITLE);
        inv.setItem(4, menuItem(Material.PLAYER_HEAD, "&b" + name,
            "&7Permissões individuais deste visitante"));
        inv.setItem(10, menuItem(Material.IRON_PICKAXE,
            (data.getBoolean(base + ".build", false) ? "&aConstruir: ATIVADO" : "&cConstruir: DESATIVADO"),
            "&7Permite quebrar e colocar blocos", "&0VISPERM:" + target + ":build"));
        inv.setItem(12, menuItem(Material.CHEST,
            (data.getBoolean(base + ".interact", false) ? "&aInteragir: ATIVADO" : "&cInteragir: DESATIVADO"),
            "&7Permite usar baús, portas e mecanismos", "&0VISPERM:" + target + ":interact"));
        inv.setItem(14, menuItem(Material.HOPPER,
            (data.getBoolean(base + ".pickup", false) ? "&aColetar drops: ATIVADO" : "&cColetar drops: DESATIVADO"),
            "&7Permite pegar itens no chão do terreno", "&0VISPERM:" + target + ":pickup"));
        boolean banned = data.getStringList("claims." + id + ".banned-visitors").contains(target.toString());
        inv.setItem(16, menuItem(banned ? Material.GREEN_CONCRETE : Material.BARRIER,
            banned ? "&aDesbanir jogador" : "&cBanir do terreno",
            banned ? "&7Permitir que volte a entrar" : "&7Expulsa agora e bloqueia novas entradas",
            banned ? "&0VISUNBAN:" + target : "&0VISBAN:" + target));
        inv.setItem(22, menuItem(Material.ARROW, "&fVoltar aos jogadores", "&0ACTION:BACK"));
        frameTerrainMenu(inv);
        owner.openInventory(inv);
    }

    private void toggleVisitorPermission(Player owner, String id, UUID target, String permission) {
        if (!isClaimOwner(owner, id) || !List.of("build", "interact", "pickup").contains(permission)) return;
        String path = "claims." + id + ".visitor-permissions." + target + "." + permission;
        boolean old = data.getBoolean(path, false);
        data.set(path, !old);
        if (!save()) {
            data.set(path, old);
            owner.sendMessage(msg("&cNão foi possível salvar a permissão."));
        }
        openVisitorDetail(owner, id, target);
    }

    private void banVisitor(Player owner, String id, UUID target) {
        if (!isClaimOwner(owner, id) || target.equals(owner.getUniqueId())) return;
        List<String> banned = data.getStringList("claims." + id + ".banned-visitors");
        if (!banned.contains(target.toString())) banned.add(target.toString());
        data.set("claims." + id + ".banned-visitors", banned);
        if (!save()) {
            owner.sendMessage(msg("&cNão foi possível salvar o banimento."));
            return;
        }
        Player online = Bukkit.getPlayer(target);
        if (online != null && id.equals(findClaim(online.getLocation()))) teleportOutsideClaim(online, id);
        owner.sendMessage(msg("&cJogador banido do terreno."));
        openVisitorDetail(owner, id, target);
    }

    private void unbanVisitor(Player owner, String id, UUID target) {
        if (!isClaimOwner(owner, id)) return;
        List<String> banned = data.getStringList("claims." + id + ".banned-visitors");
        banned.remove(target.toString());
        data.set("claims." + id + ".banned-visitors", banned);
        if (save()) owner.sendMessage(msg("&aJogador desbanido do terreno."));
        openVisitorDetail(owner, id, target);
    }

    private void teleportOutsideClaim(Player player, String id) {
        World world = Bukkit.getWorld(data.getString("claims." + id + ".world", ""));
        if (world == null) return;
        int x = data.getInt("claims." + id + ".maxX") + 3;
        int z = (data.getInt("claims." + id + ".minZ") + data.getInt("claims." + id + ".maxZ")) / 2;
        int y = world.getHighestBlockYAt(x, z) + 1;
        player.teleportAsync(new Location(world, x + 0.5, y, z + 0.5));
        player.sendMessage(msg("&cVocê foi removido deste terreno pelo proprietário."));
    }

    @EventHandler
    public void ejectBannedVisitorsOnJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String id = findClaim(player.getLocation());
        if (id != null && !isClaimOwner(player, id)
            && data.getStringList("claims." + id + ".banned-visitors").contains(player.getUniqueId().toString())
            && !hasFullClaimAccess(player)) {
            Bukkit.getScheduler().runTask(plugin, () -> teleportOutsideClaim(player, id));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void preventBannedVisitorEntry(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) return;
        String id = findClaim(to);
        if (id == null) return;
        Player player = event.getPlayer();
        if (hasFullClaimAccess(player) || isClaimOwner(player, id)) return;
        if (!data.getStringList("claims." + id + ".banned-visitors").contains(player.getUniqueId().toString())) return;
        event.setCancelled(true);
        if (!id.equals(findClaim(event.getFrom()))) teleportOutsideClaim(player, id);
        player.sendActionBar(color("&cVocê está banido deste terreno"));
    }

    @EventHandler
    public void onTerrainMenuClick(InventoryClickEvent e) {
        String title = e.getView().getTitle();
        if (!TERRAIN_TITLE.equals(title) && !SETTINGS_TITLE.equals(title)
            && !EXPANSION_TITLE.equals(title) && !INVITE_TITLE.equals(title)
            && !MEMBERS_TITLE.equals(title) && !DELETE_TITLE.equals(title)
            && !VISITORS_TITLE.equals(title) && !VISITOR_DETAIL_TITLE.equals(title) && !DEPTH_SHOP_TITLE.equals(title)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;
        if (e.getRawSlot() < 0 || e.getRawSlot() >= e.getView().getTopInventory().getSize()) return;
        ItemStack item = e.getCurrentItem();
        if (item == null || !item.hasItemMeta()) return;

        if (DEPTH_SHOP_TITLE.equals(title)) {
            String claimId = settingsView.get(player.getUniqueId());
            if (claimId == null || !data.contains("claims." + claimId) || !isClaimOwner(player, claimId)) {
                player.closeInventory();
                player.sendMessage(msg("&cNão foi possível localizar seu terreno para essa expansão."));
                return;
            }
            String depth = itemTag(item, "DEPTH:");
            if (depth != null) {
                try { purchaseDepth(player, claimId, Integer.parseInt(depth)); }
                catch (NumberFormatException ignored) { }
                return;
            }
            if ("BACK".equals(itemTag(item, "ACTION:"))) openSettings(player, claimId);
            return;
        }

        if (TERRAIN_TITLE.equals(title)) {
            if ("CREATE".equals(itemTag(item, "ACTION:"))) {
                player.closeInventory();
                create(player);
                return;
            }
            if ("CLOSE".equals(itemTag(item, "ACTION:"))) {
                player.closeInventory();
                return;
            }
            String id = itemTag(item, "CLAIM:");
            if (id == null || !data.contains("claims." + id)) return;
            if (hasPendingInvite(player, id)) {
                if (e.isLeftClick()) {
                    acceptClaimInvite(player, id);
                    openTerrains(player);
                }
                return;
            }
            if (isClaimOwner(player, id)) {
                if (e.isRightClick()) openSettings(player, id);
                else if (e.isLeftClick()) teleportToClaim(player, id);
                return;
            }
            if (isClaimMember(player.getUniqueId(), id)) {
                if (e.isLeftClick()) teleportToClaim(player, id);
                else if (e.isRightClick()) player.sendMessage(msg("&aVocê é membro deste terreno. Apenas o dono pode abrir as configurações."));
            }
            return;
        }

        String id = settingsView.get(player.getUniqueId());
        if (id == null || !data.contains("claims." + id) || !isClaimOwner(player, id)) return;

        if (VISITORS_TITLE.equals(title)) {
            String target = itemTag(item, "VISITOR:");
            if (target != null) {
                try { openVisitorDetail(player, id, UUID.fromString(target)); }
                catch (IllegalArgumentException ignored) { }
            } else if ("BACK".equals(itemTag(item, "ACTION:"))) openSettings(player, id);
            return;
        }

        if (VISITOR_DETAIL_TITLE.equals(title)) {
            UUID target = visitorTarget.get(player.getUniqueId());
            if (target == null) return;
            String permission = itemTag(item, "VISPERM:");
            if (permission != null) {
                String[] parts = permission.split(":", 2);
                if (parts.length == 2) toggleVisitorPermission(player, id, target, parts[1]);
                return;
            }
            if (itemTag(item, "VISBAN:") != null) {
                banVisitor(player, id, target);
                return;
            }
            if (itemTag(item, "VISUNBAN:") != null) {
                unbanVisitor(player, id, target);
                return;
            }
            if ("BACK".equals(itemTag(item, "ACTION:"))) openVisitors(player, id);
            return;
        }

        if (SETTINGS_TITLE.equals(title)) {
            String setting = itemTag(item, "SETTING:");
            if (setting != null) {
                String path = "claims." + id + "." + setting;
                boolean old = data.getBoolean(path, false);
                data.set(path, !old);
                if (!save()) data.set(path, old);
                else if (setting.equals("disable-mobs") && !old) removeMobsFromClaim(id);
                openSettings(player, id);
                return;
            }
            String action = itemTag(item, "ACTION:");
            if (action == null) return;
            switch (action) {
                case "BACK" -> openTerrains(player);
                case "MEMBERS" -> openMembers(player, id);
                case "VISITORS" -> openVisitors(player, id);
                case "INVITE" -> openInviteMenu(player, id);
                case "EXPANSION" -> openExpansion(player, id);
                case "DEPTH_SHOP" -> openDepthShop(player);
                case "RESIZE" -> beginResize(player, id);
                case "RENAME" -> {
                    renameClaims.put(player.getUniqueId(), id);
                    player.closeInventory();
                    player.sendMessage(msg("&eDigite no chat o novo nome do terreno."));
                }
                case "DELETE" -> confirmDelete(player, id);
                default -> { }
            }
            return;
        }

        if (EXPANSION_TITLE.equals(title)) {
            String value = itemTag(item, "EXPAND:");
            if (value != null) {
                try { purchaseExpansion(player, id, Integer.parseInt(value)); }
                catch (NumberFormatException ignored) { }
                return;
            }
            if ("BACK".equals(itemTag(item, "ACTION:"))) openSettings(player, id);
            return;
        }

        if (INVITE_TITLE.equals(title)) {
            String targetId = itemTag(item, "INVITE:");
            if (targetId != null) {
                try {
                    Player target = Bukkit.getPlayer(UUID.fromString(targetId));
                    if (target == null) player.sendMessage(msg("&cEsse jogador saiu do servidor."));
                    else sendInvite(player, target, id);
                } catch (IllegalArgumentException ignored) { }
                openInviteMenu(player, id);
            } else if ("BACK".equals(itemTag(item, "ACTION:"))) openSettings(player, id);
            return;
        }

        if (MEMBERS_TITLE.equals(title)) {
            String member = itemTag(item, "MEMBER:");
            if (member != null) removeMember(player, id, member);
            else if ("BACK".equals(itemTag(item, "ACTION:"))) openSettings(player, id);
            return;
        }

        if (DELETE_TITLE.equals(title)) {
            String action = itemTag(item, "DELETE:");
            if ("CONFIRM".equals(action)) deleteClaim(player, id);
            else if ("CANCEL".equals(action)) openSettings(player, id);
        }
    }
    @EventHandler(ignoreCancelled=true)
    public void onClaimMobSpawn(CreatureSpawnEvent e) {
        if (!isSurvival(e.getLocation().getWorld())) return;
        String id = findClaim(e.getLocation());
        if (id == null || !data.getBoolean("claims." + id + ".disable-mobs", false)) return;
        boolean isPet = e.getEntity().getPersistentDataContainer().has(petKey, PersistentDataType.STRING);
        boolean spawnedBySpawner = e.getSpawnReason() == SpawnReason.SPAWNER;
        boolean customPetSpawn = e.getSpawnReason() == SpawnReason.CUSTOM && e.getEntity() instanceof Monster;
        if (e.getEntity() instanceof Monster && !isPet && !spawnedBySpawner && !customPetSpawn) e.setCancelled(true);
    }
    private boolean hasFullClaimAccess(Player player) {
        return player.hasPermission("ciriland.claims.bypass")
            || (plugin.getProgressionManager() != null && plugin.getProgressionManager().isStaff(player));
    }

    private boolean canInteractAt(Player player, Location location) {
        if (hasFullClaimAccess(player)) return true;
        String id = findClaim(location);
        if (id == null) return true;
        String uuid = player.getUniqueId().toString();
        String owner = data.getString("claims." + id + ".owner", "");
        if (uuid.equals(owner) || data.getBoolean("claims." + id + ".public", false)
            || data.getStringList("claims." + id + ".members").contains(uuid)) return true;
        return data.getBoolean("claims." + id + ".visitor-permissions." + uuid + ".interact", false);
    }

    @EventHandler(ignoreCancelled=true) public void onVisitorItemPickup(EntityPickupItemEvent e) {
        if(!(e.getEntity() instanceof Player p)||!isSurvival(p.getWorld()))return;
        String id=findClaim(e.getItem().getLocation());
        if (id == null || hasFullClaimAccess(p) || isClaimOwner(p, id) || isClaimMember(p.getUniqueId(), id)) return;
        if (data.getBoolean("claims." + id + ".visitor-permissions." + p.getUniqueId() + ".pickup", false)) return;
        if (!data.getBoolean("claims." + id + ".disable-visitor-pickup", false)) return;
        e.setCancelled(true);
    }

    private void deny(Player p, BlockBreakEvent e) {
        e.setCancelled(true);
        p.sendMessage(msg("&cEste terreno pertence a outro jogador."));
    }
    private void deny(Player p, BlockPlaceEvent e) {
        e.setCancelled(true);
        p.sendMessage(msg("&cEste terreno pertence a outro jogador."));
    }
    private boolean overlap(int ax1,int ax2,int az1,int az2,int bx1,int bx2,int bz1,int bz2) {
        return ax1<=bx2 && ax2>=bx1 && az1<=bz2 && az2>=bz1;
    }
    private String coords(Location l) { return l.getBlockX()+", "+l.getBlockY()+", "+l.getBlockZ(); }
    private boolean save() {
        try { data.save(file); return true; }
        catch (Exception ex) { plugin.getLogger().severe("Falha ao salvar claims.yml: "+ex.getMessage()); return false; }
    }
    private String msg(String text) {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix","&8[&5The World SMP&8] &r")+text);
    }
    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
