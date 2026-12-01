package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vindicator;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

public final class PetManager implements Listener {
    private final CirilandCore plugin;
    private final ClaimsManager claims;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey petKey;
    private final NamespacedKey ownerKey;
    private Object modelHook;
    private java.lang.reflect.Method modelAttachMethod;
    private java.lang.reflect.Method modelPlayMethod;
    private java.lang.reflect.Method modelRemoveMethod;
    private final Map<UUID, Vindicator> active = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> maceCooldowns = new HashMap<>();
    private final Map<UUID, List<Long>> ownerHits = new HashMap<>();
    private final Map<UUID, Long> angryUntil = new HashMap<>();
    private final Map<UUID, Long> wanderAt = new HashMap<>();
    private final Map<UUID, Long> restAt = new HashMap<>();
    private final Map<UUID, BukkitTask> slamTasks = new HashMap<>();

    private static final String MAIN = color("&8✦ &5THE WORLD SMP &8- &dCompanheiro");
    private static final String ACTIONS = color("&8✦ &5THE WORLD SMP &8- &dOrdens");
    private static final String EQUIP = color("&8✦ &5THE WORLD SMP &8- &eEquipamento");
    private static final String UPGRADES = color("&8✦ &5THE WORLD SMP &8- &bUpgrades");
    private static final String COSMETICS = color("&8✦ &5THE WORLD SMP &8- &dPersonalização");
    private static final String HIDDEN = color("&0TWSMP_PET:");
    private static final int[] SLOTS = {10, 12, 13, 14, 15};
    private static final String[] GEAR = {"weapon", "helmet", "chest", "legs", "boots"};

    public PetManager(CirilandCore plugin, ClaimsManager claims) {
        this.plugin = plugin;
        this.claims = claims;
        this.file = new File(plugin.getDataFolder(), "pets.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.petKey = new NamespacedKey(plugin, "theworld_pet");
        this.ownerKey = new NamespacedKey(plugin, "theworld_pet_owner");
        initModelHook();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        // Atualiza o movimento de acompanhamento com frequência maior que a rotina de energia.
        Bukkit.getScheduler().runTaskTimer(plugin, this::followMovementTick, 2L, 2L);
    }

    public boolean command(Player player, String[] args) {
        if (isAngry(player)) {
            player.sendMessage(prefix() + color("&cSeu companheiro está irritado e não vai obedecer agora."));
            return true;
        }
        if (args.length == 0) {
            Vindicator pet = getPet(player);
            if (pet == null) summon(player);
            else openMain(player);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "chamar", "summon" -> summon(player);
            case "guardar", "recall" -> recall(player);
            case "equipar", "equip" -> openEquipment(player);
            case "upgrade", "melhorar" -> openUpgrades(player);
            case "skin", "visual" -> {
                if (args.length >= 2) setPetSkin(player, args[1]);
                else openCosmetics(player);
            }
            case "nome", "name", "renomear" -> rename(player, args);
            case "seguir" -> setMode(player, "FOLLOW");
            case "parar" -> setMode(player, "STAY");
            case "vagar" -> setMode(player, "WANDER");
            default -> player.sendMessage(prefix() + color("&cUse /pet [chamar|guardar|equipar|upgrade|skin|nome]."));
        }
        return true;
    }

    private void summon(Player owner) {
        Vindicator found = getPet(owner);
        if (found != null) {
            owner.sendMessage(prefix() + color("&eSeu companheiro já está aqui."));
            openMain(owner);
            return;
        }
        Location spawn = owner.getLocation().clone().add(owner.getLocation().getDirection().multiply(-1.6));
        spawn.setY(owner.getLocation().getY());
        Vindicator pet = owner.getWorld().spawn(spawn, Vindicator.class);
        registerPet(owner, pet);
        active.put(owner.getUniqueId(), pet);
        data.set(path(owner, "entity"), pet.getUniqueId().toString());
        if (!data.contains(path(owner, "name"))) data.set(path(owner, "name"), "Companheiro");
        if (!data.contains(path(owner, "mode"))) data.set(path(owner, "mode"), "FOLLOW");
        if (!data.contains(path(owner, "energy"))) data.set(path(owner, "energy"), 100.0);
        save();
        applyGear(owner, pet);
        emote(pet, "happy");
        owner.sendMessage(prefix() + color("&aSeu companheiro chegou! &7Agache + botão direito para ordens; agache + esquerdo para visual."));
        openMain(owner);
    }

    private void registerPet(Player owner, Vindicator pet) {
        pet.setAI(false);
        pet.setAware(false);
        pet.setInvulnerable(false);
        pet.setPersistent(true);
        pet.setInvisible(false);
        pet.removePotionEffect(PotionEffectType.INVISIBILITY);
        pet.setRemoveWhenFarAway(false);
        pet.setCanPickupItems(false);
        pet.setCollidable(false);
        pet.setCustomNameVisible(true);
        pet.getPersistentDataContainer().set(petKey, PersistentDataType.STRING, "theworld-pet-v1");
        pet.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        updateName(owner, pet);
        attachModel(owner, pet);
    }

    private void initModelHook() {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) {
            plugin.getLogger().info("BetterModel não instalado; pet usará o visual vanilla até a instalação do modelo 3D.");
            return;
        }
        try {
            Class<?> type = Class.forName("br.com.ciriland.core.BetterModelPetHook");
            modelHook = type.getConstructor(CirilandCore.class).newInstance(plugin);
            modelAttachMethod = type.getMethod("attach", Entity.class, String.class);
            modelPlayMethod = type.getMethod("play", Entity.class, String.class, boolean.class);
            modelRemoveMethod = type.getMethod("remove", Entity.class);
            plugin.getLogger().info("Integração BetterModel preparada. Modelo: "
                + plugin.getConfig().getString("pets.model", "theworld_companion"));
        } catch (ReflectiveOperationException | LinkageError ex) {
            modelHook = null;
            plugin.getLogger().warning("BetterModel está instalado, mas a API não pôde ser carregada: " + ex.getMessage());
        }
    }

    private void attachModel(Player owner, Entity entity) {
        if (modelHook == null || modelAttachMethod == null) return;
        try {
            String skin = data.getString(path(owner, "skin"), owner.getName());
            modelAttachMethod.invoke(modelHook, entity, skin);
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("Falha ao anexar modelo 3D ao pet: " + ex.getMessage());
        }
    }

    private void playModel(Entity entity, String animation, boolean once) {
        if (modelHook == null || modelPlayMethod == null || entity == null) return;
        try { modelPlayMethod.invoke(modelHook, entity, animation, once); }
        catch (ReflectiveOperationException ex) {
            plugin.getLogger().fine("Animação BetterModel falhou (" + animation + "): " + ex.getMessage());
        }
    }

    private void removeModel(Entity entity) {
        if (modelHook == null || modelRemoveMethod == null || entity == null) return;
        try { modelRemoveMethod.invoke(modelHook, entity); }
        catch (ReflectiveOperationException ex) {
            plugin.getLogger().fine("Remoção do modelo BetterModel falhou: " + ex.getMessage());
        }
    }

    private Vindicator getPet(Player owner) {
        Vindicator current = active.get(owner.getUniqueId());
        if (current != null && current.isValid()) return current;
        String raw = data.getString(path(owner, "entity"), "");
        if (!raw.isBlank()) {
            try {
                Entity entity = Bukkit.getEntity(UUID.fromString(raw));
                if (entity instanceof Vindicator vindicator && vindicator.isValid() && isPet(vindicator)) {
                    active.put(owner.getUniqueId(), vindicator);
                    registerPet(owner, vindicator);
                    applyGear(owner, vindicator);
                    return vindicator;
                }
            } catch (IllegalArgumentException ignored) { }
        }
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Vindicator vindicator) || !isPet(vindicator)) continue;
                if (owner.getUniqueId().toString().equals(ownerId(vindicator))) {
                    active.put(owner.getUniqueId(), vindicator);
                    data.set(path(owner, "entity"), vindicator.getUniqueId().toString());
                    registerPet(owner, vindicator);
                    applyGear(owner, vindicator);
                    save();
                    return vindicator;
                }
            }
        }
        return null;
    }

    private boolean isPet(Entity entity) {
        return entity.getPersistentDataContainer().has(petKey, PersistentDataType.STRING);
    }

    private String ownerId(Entity entity) {
        return entity.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
    }

    private Player ownerOf(Entity entity) {
        String raw = ownerId(entity);
        if (raw == null) return null;
        try { return Bukkit.getPlayer(UUID.fromString(raw)); }
        catch (IllegalArgumentException ex) { return null; }
    }

    private void recall(Player owner) {
        Vindicator pet = getPet(owner);
        if (pet != null) {
            removeModel(pet);
            pet.remove();
        }
        active.remove(owner.getUniqueId());
        data.set(path(owner, "entity"), null);
        save();
        owner.sendMessage(prefix() + color("&eSeu companheiro foi guardado."));
    }

    private void setPetSkin(Player player, String account) {
        if (!account.matches("[A-Za-z0-9_]{3,16}")) {
            player.sendMessage(prefix() + color("&cUse um nick Minecraft válido, com 3 a 16 caracteres."));
            return;
        }
        data.set(path(player, "skin"), account);
        save();
        Vindicator pet = getPet(player);
        if (pet != null) {
            removeModel(pet);
            attachModel(player, pet);
        }
        player.sendMessage(prefix() + color("&aSkin do companheiro definida para &f" + account + "&a."));
    }

    private void rename(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(prefix() + color("&cUse /pet nome <nome>."));
            return;
        }
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        if (name.length() > 20) name = name.substring(0, 20);
        data.set(path(player, "name"), ChatColor.stripColor(name));
        save();
        Vindicator pet = getPet(player);
        if (pet != null) updateName(player, pet);
        player.sendMessage(prefix() + color("&aNome do companheiro atualizado."));
    }

    private String name(Player owner) { return data.getString(path(owner, "name"), "Companheiro"); }
    private String mode(Player owner) { return data.getString(path(owner, "mode"), "FOLLOW"); }
    private double energy(Player owner) { return data.getDouble(path(owner, "energy"), 100.0); }
    private int level(Player owner) { return data.getInt(path(owner, "level"), 1); }
    private long xp(Player owner) { return data.getLong(path(owner, "xp"), 0); }
    private int points(Player owner) { return data.getInt(path(owner, "points"), 0); }
    private int upgrade(Player owner, String key) { return data.getInt(path(owner, "upgrades." + key), 0); }
    private String path(Player owner, String key) { return "players." + owner.getUniqueId() + "." + key; }

    private void openMain(Player player) {
        Inventory inv = Bukkit.createInventory(null, 45, MAIN);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&l" + name(player),
            List.of("&7Nível: &f" + level(player), "&7Energia: &e" + (int)energy(player) + "%",
                "&7Modo: &b" + mode(player), "&7Pontos: &e" + points(player)), "HEADER"));
        inv.setItem(10, icon(Material.COMPASS, "&aOrdens e comportamento",
            List.of("&7Seguir, ficar, sentar, dormir, vagar, proteger"), "ACTIONS"));
        inv.setItem(12, icon(Material.IRON_CHESTPLATE, "&eEquipar itens",
            List.of("&7Armas, picaretas, machados, lanças, clavas, armaduras"), "EQUIP"));
        inv.setItem(14, icon(Material.EXPERIENCE_BOTTLE, "&bÁrvore de habilidades",
            List.of("&7Combate, mineração, madeira e exploração"), "UPGRADES"));
        inv.setItem(16, icon(Material.FIREWORK_STAR, "&dPersonalização",
            List.of("&7Auras, nome, efeitos e expressões"), "COSMETICS"));
        inv.setItem(31, icon(Material.HEART_OF_THE_SEA, "&cConfiança e cansaço",
            List.of("&7Confiança: &f" + (100 - data.getInt(path(player, "anger"), 0)) + "%",
                "&7Energia: &e" + (int)energy(player) + "%",
                "&7Quando cansar, vai parar e descansar sozinho."), "STATUS"));
        inv.setItem(36, icon(Material.LEAD, "&cGuardar companheiro", List.of("&7Ele ficará guardado"), "RECALL"));
        inv.setItem(40, icon(Material.BARRIER, "&cFechar", List.of(), "CLOSE"));
        frame(inv);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&l" + name(player),
            List.of("&7Nível: &f" + level(player), "&7Energia: &e" + (int)energy(player) + "%",
                "&7Modo: &b" + mode(player), "&7Pontos: &e" + points(player)), "HEADER"));
        player.openInventory(inv);
    }

    private void openActions(Player player) {
        Inventory inv = Bukkit.createInventory(null, 45, ACTIONS);
        inv.setItem(10, icon(Material.LEAD, "&aSeguir", List.of("&7Acompanha você"), "MODE:FOLLOW"));
        inv.setItem(11, icon(Material.OAK_STAIRS, "&eFicar parado / sentar", List.of("&7Permanece no local"), "MODE:SIT"));
        inv.setItem(12, icon(Material.RED_BED, "&bDormir", List.of("&7Descansa e recupera energia"), "MODE:SLEEP"));
        inv.setItem(13, icon(Material.COMPASS, "&6Perambular", List.of("&7Explora a área sem se afastar demais"), "MODE:WANDER"));
        inv.setItem(14, icon(Material.SHIELD, "&cProteger você", List.of("&7Defende você de monstros comuns",
            "&7Ignora players, pets e todos os chefes"), "MODE:GUARD"));
        inv.setItem(24, icon(Material.IRON_DOOR, "&6Proteger minha casa", List.of(
            "&7Marca este local como ponto de guarda",
            "&7Patrulha a área e afasta monstros comuns"), "HOME_GUARD"));
        inv.setItem(15, icon(Material.DIAMOND_PICKAXE, "&bMinerar", List.of("&7Procura minérios próximos", "&7Usa a picareta equipada"), "MODE:MINING"));
        inv.setItem(16, icon(Material.IRON_AXE, "&6Coletar madeira", List.of("&7Procura troncos próximos", "&7Usa o machado equipado"), "MODE:WOOD"));
        inv.setItem(22, icon(Material.OAK_PLANKS, "&aConstruir abrigo", List.of("&7Gasta tábuas do seu inventário"), "BUILD"));
        inv.setItem(31, icon(Material.ELYTRA, "&dExplorar dimensão atual", List.of("&7Acompanha você durante o RTP",
            "&7Não entra em portais por conta própria"), "MODE:EXPLORE"));
        inv.setItem(40, icon(Material.ARROW, "&eVoltar", List.of(), "BACK"));
        frame(inv);
        player.openInventory(inv);
    }

    private void openEquipment(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, EQUIP);
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stored = data.getItemStack(path(player, "gear." + GEAR[i]));
            inv.setItem(SLOTS[i], stored == null ? new ItemStack(Material.AIR) : stored.clone());
        }
        inv.setItem(16, icon(Material.WIND_CHARGE, "&bCargas de vento",
            List.of("&7Armazenadas: &f" + data.getInt(path(player, "wind"), 0),
                "&7Clique em uma Carga de Vento do inventário para depositar."), "WIND"));
        inv.setItem(22, icon(Material.ENCHANTED_BOOK, "&dEncantar automaticamente",
            List.of("&7Clava: Densidade V + Rajada de Vento III",
                "&7Lança: Afiação V + Lunge III + Pilhagem III",
                "&7Armadura: Proteção IV + Inquebrável III + Remendo"), "ENCHANT"));
        inv.setItem(26, icon(Material.BARRIER, "&cFechar", List.of(), "CLOSE"));
        player.openInventory(inv);
    }

    private void openUpgrades(Player player) {
        Inventory inv = Bukkit.createInventory(null, 45, UPGRADES);
        inv.setItem(4, icon(Material.EXPERIENCE_BOTTLE, "&b&lEVOLUÇÃO DO PET",
            List.of("&7Nível: &e" + level(player), "&7XP: &f" + xp(player),
                "&7Pontos disponíveis: &a" + points(player), "&7Um ponto a cada 5 níveis."), "HEADER"));
        inv.setItem(10, upgradeIcon(player, "combat", Material.IRON_SWORD, "&cCombate", "Dano contra monstros comuns"));
        inv.setItem(12, upgradeIcon(player, "mining", Material.DIAMOND_PICKAXE, "&bMineração", "Rendimento e velocidade ao minerar"));
        inv.setItem(14, upgradeIcon(player, "wood", Material.GOLDEN_AXE, "&6Lenhador", "Coleta de troncos"));
        inv.setItem(16, upgradeIcon(player, "explore", Material.ELYTRA, "&dExploração", "Mobilidade, descoberta e resistência"));
        inv.setItem(40, icon(Material.ARROW, "&eVoltar", List.of(), "BACK"));
        frame(inv);
        player.openInventory(inv);
    }

    private ItemStack upgradeIcon(Player player, String key, Material material, String title, String desc) {
        return icon(material, title, List.of("&7Nível: &e" + upgrade(player, key) + "/20",
            "&7" + desc, "&eClique para melhorar (1 ponto)"), "UP:" + key);
    }

    private void openCosmetics(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, COSMETICS);
        inv.setItem(10, icon(Material.AMETHYST_SHARD, "&5Aura violeta", List.of("&7Partículas de portal"), "AURA:PURPLE"));
        inv.setItem(12, icon(Material.GOLD_INGOT, "&6Aura dourada", List.of("&7Partículas douradas"), "AURA:GOLD"));
        inv.setItem(14, icon(Material.PRISMARINE_CRYSTALS, "&bAura azul", List.of("&7Partículas azuis"), "AURA:BLUE"));
        inv.setItem(16, icon(Material.BARRIER, "&7Sem aura", List.of(), "AURA:NONE"));
        inv.setItem(18, icon(Material.PLAYER_HEAD, "&eSkin do Minecraft",
            List.of("&7Use /pet skin <nick>", "&7Procure skins em NameMC ou SkinMC"), "SKIN_COMMAND"));
        inv.setItem(22, icon(Material.NAME_TAG, "&eRenomear", List.of("&7Use /pet nome <nome>"), "RENAME"));
        player.openInventory(inv);
    }

    private ItemStack icon(Material material, String title, List<String> lore, String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(title));
        List<String> lines = new ArrayList<>();
        for (String line : lore) lines.add(color(line));
        lines.add(HIDDEN + action);
        meta.setLore(lines);
        item.setItemMeta(meta);
        return item;
    }

    private void frame(Inventory inv) {
        ItemStack pane = icon(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), "FRAME");
        int rows = inv.getSize() / 9;
        for (int i = 0; i < inv.getSize(); i++) {
            int row = i / 9, col = i % 9;
            if ((row == 0 || row == rows - 1 || col == 0 || col == 8) && inv.getItem(i) == null)
                inv.setItem(i, pane.clone());
        }
    }

    @EventHandler
    public void onPetInteract(PlayerInteractEntityEvent event) {
        if (!isPet(event.getRightClicked())) return;
        event.setCancelled(true);
        Player owner = ownerOf(event.getRightClicked());
        if (owner == null || !owner.equals(event.getPlayer())) {
            event.getPlayer().sendMessage(prefix() + color("&cEsse companheiro não pertence a você."));
            return;
        }
        if (isAngry(owner)) {
            owner.sendMessage(prefix() + color("&cSeu companheiro está irritado. Dê um tempo para ele."));
            return;
        }
        if (owner.isSneaking()) openActions(owner);
        else {
            String current = mode(owner);
            String next = current.equals("SIT") ? "WANDER" : current.equals("WANDER") ? "SLEEP" : "SIT";
            setMode(owner, next);
        }
    }

    @EventHandler
    public void onSneakLeftClick(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (isAngry(player)) return;
        Vindicator pet = findPetInSight(player);
        if (pet == null) return;
        if (player.isSneaking()) {
            openCosmetics(player);
            return;
        }
        registerOwnerWarning(player, pet, false);
    }

    private Vindicator findPetInSight(Player player) {
        Vector direction = player.getEyeLocation().getDirection().normalize();
        Vindicator bestPet = null;
        double best = Double.MAX_VALUE;
        for (Entity entity : player.getNearbyEntities(6, 6, 6)) {
            if (!(entity instanceof Vindicator pet) || !isPet(pet)
                || !player.getUniqueId().toString().equals(ownerId(pet))) continue;
            Vector delta = pet.getEyeLocation().toVector().subtract(player.getEyeLocation().toVector());
            double along = delta.dot(direction);
            if (along < 0 || along > 5) continue;
            double perpendicular = delta.subtract(direction.clone().multiply(along)).lengthSquared();
            if (perpendicular < 1.0 && along < best) { best = along; bestPet = pet; }
        }
        return bestPet;
    }

    @EventHandler
    public void onMenu(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!title.equals(MAIN) && !title.equals(ACTIONS) && !title.equals(EQUIP)
            && !title.equals(UPGRADES) && !title.equals(COSMETICS)) return;
        event.setCancelled(true);
        if (isAngry(player)) {
            player.closeInventory();
            player.sendMessage(prefix() + color("&cSeu companheiro está irritado e não vai obedecer agora."));
            return;
        }
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= event.getView().getTopInventory().getSize()) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
        String action = clicked.getItemMeta().getLore().stream()
            .filter(line -> line.startsWith(HIDDEN)).map(line -> line.substring(HIDDEN.length()))
            .findFirst().orElse("");

        if (title.equals(EQUIP)) { equipmentClick(player, event, raw, action); return; }
        if (action.equals("CLOSE")) { player.closeInventory(); return; }
        if (action.equals("BACK")) { openMain(player); return; }
        if (action.equals("ACTIONS")) { openActions(player); return; }
        if (action.equals("EQUIP")) { openEquipment(player); return; }
        if (action.equals("UPGRADES")) { openUpgrades(player); return; }
        if (action.equals("COSMETICS")) { openCosmetics(player); return; }
        if (action.equals("RECALL")) { recall(player); player.closeInventory(); return; }
        if (action.equals("BUILD")) { player.closeInventory(); buildShelter(player); return; }
        if (action.equals("HOME_GUARD")) { setHomeGuard(player); openActions(player); return; }
        if (action.startsWith("MODE:")) { setMode(player, action.substring(5)); openActions(player); return; }
        if (action.startsWith("UP:")) { buyUpgrade(player, action.substring(3)); openUpgrades(player); return; }
        if (action.startsWith("AURA:")) {
            data.set(path(player, "aura"), action.substring(5));
            save();
            player.sendMessage(prefix() + color("&aVisual atualizado."));
            player.closeInventory();
            return;
        }
        if (action.equals("SKIN_COMMAND")) {
            player.sendMessage(prefix() + color("&ePara trocar a aparência: &f/pet skin <nick Minecraft>"));
            player.closeInventory();
            return;
        }
        if (action.equals("ENCHANT")) { enchantGear(player); openEquipment(player); }
    }

    private void equipmentClick(Player player, InventoryClickEvent event, int raw, String action) {
        Inventory top = event.getView().getTopInventory();
        if (raw == 26 || action.equals("CLOSE")) { saveGear(player, top); player.closeInventory(); return; }
        if (raw == 22 || action.equals("ENCHANT")) { saveGear(player, top); enchantGear(player); refreshGear(player, top); return; }

        if (raw >= top.getSize()) {
            ItemStack item = event.getCurrentItem();
            if (item == null || item.getType().isAir()) return;
            if (item.getType() == Material.WIND_CHARGE) {
                int current = data.getInt(path(player, "wind"), 0);
                data.set(path(player, "wind"), current + item.getAmount());
                event.getClickedInventory().setItem(event.getSlot(), null);
                updateWindButton(top, current + item.getAmount());
                save();
                return;
            }
            int gearIndex = gearSlot(item.getType());
            if (gearIndex < 0) {
                player.sendMessage(prefix() + color("&cEsse item não é compatível com um espaço de equipamento."));
                return;
            }
            int targetSlot = SLOTS[gearIndex];
            ItemStack old = top.getItem(targetSlot);
            if (old != null && !old.getType().isAir()) give(player, old);
            top.setItem(targetSlot, item.clone());
            event.getClickedInventory().setItem(event.getSlot(), null);
            saveGear(player, top);
            return;
        }

        int gearIndex = indexOf(SLOTS, raw);
        if (gearIndex >= 0) {
            ItemStack old = top.getItem(raw);
            if (old != null && !old.getType().isAir()) {
                give(player, old);
                top.setItem(raw, new ItemStack(Material.AIR));
            }
            saveGear(player, top);
        }
    }

    private int gearSlot(Material material) {
        String n = material.name();
        if (n.endsWith("_HELMET") || n.endsWith("_HEAD") || n.endsWith("_SKULL")
            || n.equals("CARVED_PUMPKIN")) return 1;
        if (n.endsWith("_CHESTPLATE") || n.equals("ELYTRA")) return 2;
        if (n.endsWith("_LEGGINGS")) return 3;
        if (n.endsWith("_BOOTS")) return 4;
        return 0; // A mão principal aceita qualquer item.
    }

    private int indexOf(int[] values, int target) {
        for (int i = 0; i < values.length; i++) if (values[i] == target) return i;
        return -1;
    }

    private void updateWindButton(Inventory inv, int count) {
        inv.setItem(16, icon(Material.WIND_CHARGE, "&bCargas de vento",
            List.of("&7Armazenadas: &f" + count, "&7Usadas no voo de ataque com clava."), "WIND"));
    }

    private void saveGear(Player player, Inventory inv) {
        for (int i = 0; i < GEAR.length; i++) {
            ItemStack item = inv.getItem(SLOTS[i]);
            data.set(path(player, "gear." + GEAR[i]), item == null || item.getType().isAir() ? null : item.clone());
        }
        save();
        Vindicator pet = getPet(player);
        if (pet != null) applyGear(player, pet);
    }

    private void refreshGear(Player player, Inventory inv) {
        for (int i = 0; i < GEAR.length; i++) {
            ItemStack stored = data.getItemStack(path(player, "gear." + GEAR[i]));
            inv.setItem(SLOTS[i], stored == null ? new ItemStack(Material.AIR) : stored.clone());
        }
        updateWindButton(inv, data.getInt(path(player, "wind"), 0));
    }

    private void applyGear(Player owner, Vindicator pet) {
        EntityEquipment equipment = pet.getEquipment();
        if (equipment == null) return;
        ItemStack[] gear = new ItemStack[GEAR.length];
        for (int i = 0; i < GEAR.length; i++) gear[i] = data.getItemStack(path(owner, "gear." + GEAR[i]));
        equipment.setItemInMainHand(gear[0] == null ? new ItemStack(Material.AIR) : gear[0]);
        equipment.setHelmet(gear[1] == null ? new ItemStack(Material.AIR) : gear[1]);
        equipment.setChestplate(gear[2] == null ? new ItemStack(Material.AIR) : gear[2]);
        equipment.setLeggings(gear[3] == null ? new ItemStack(Material.AIR) : gear[3]);
        equipment.setBoots(gear[4] == null ? new ItemStack(Material.AIR) : gear[4]);
        equipment.setItemInMainHandDropChance(0);
        equipment.setHelmetDropChance(0);
        equipment.setChestplateDropChance(0);
        equipment.setLeggingsDropChance(0);
        equipment.setBootsDropChance(0);
    }

    private void enchantGear(Player player) {
        for (String slot : GEAR) {
            ItemStack item = data.getItemStack(path(player, "gear." + slot));
            if (item == null || item.getType().isAir()) continue;
            String n = item.getType().name();
            if (n.equals("MACE")) {
                enchant(item, "density", 5);
                enchant(item, "wind_burst", 3);
                enchant(item, "unbreaking", 3);
                enchant(item, "mending", 1);
            } else if (n.endsWith("_SPEAR")) {
                enchant(item, "sharpness", 5);
                enchant(item, "looting", 3);
                enchant(item, "knockback", 2);
                enchant(item, "lunge", 3);
                enchant(item, "unbreaking", 3);
                enchant(item, "mending", 1);
            } else if (n.endsWith("_SWORD")) {
                enchant(item, "sharpness", 5);
                enchant(item, "looting", 3);
                enchant(item, "fire_aspect", 2);
                enchant(item, "unbreaking", 3);
                enchant(item, "mending", 1);
            } else if (n.endsWith("_PICKAXE")) {
                enchant(item, "efficiency", 5);
                enchant(item, "fortune", 3);
                enchant(item, "unbreaking", 3);
                enchant(item, "mending", 1);
            } else if (n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")) {
                enchant(item, "efficiency", 5);
                enchant(item, "unbreaking", 3);
                enchant(item, "mending", 1);
            } else if (n.endsWith("_HELMET")) {
                enchantArmor(item);
                enchant(item, "respiration", 3);
                enchant(item, "aqua_affinity", 1);
            } else if (n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")) {
                enchantArmor(item);
                if (n.endsWith("_BOOTS")) {
                    enchant(item, "feather_falling", 4);
                    enchant(item, "depth_strider", 3);
                }
            }
            data.set(path(player, "gear." + slot), item);
        }
        save();
        Vindicator pet = getPet(player);
        if (pet != null) applyGear(player, pet);
        player.sendMessage(prefix() + color("&aEncantamentos adequados aplicados ao equipamento compatível."));
    }

    private void enchantArmor(ItemStack item) {
        enchant(item, "protection", 4);
        enchant(item, "unbreaking", 3);
        enchant(item, "mending", 1);
    }

    private void enchant(ItemStack item, String key, int level) {
        try {
            Enchantment enchantment = RegistryLookup.enchantment(key);
            if (enchantment != null) item.addUnsafeEnchantment(enchantment, level);
        } catch (Exception ex) {
            plugin.getLogger().warning("Encantamento não disponível nesta versão: " + key);
        }
    }

    private void buyUpgrade(Player player, String key) {
        if (!List.of("combat", "mining", "wood", "explore").contains(key)) return;
        if (points(player) < 1 || upgrade(player, key) >= 20) {
            player.sendMessage(prefix() + color("&cSem pontos ou habilidade no nível máximo."));
            return;
        }
        data.set(path(player, "points"), points(player) - 1);
        data.set(path(player, "upgrades." + key), upgrade(player, key) + 1);
        save();
        player.sendMessage(prefix() + color("&aUpgrade de &f" + key + " &amelhorado."));
    }

    private void setMode(Player player, String mode) {
        if (isAngry(player)) {
            player.sendMessage(prefix() + color("&cEle está irritado e não aceita ordens agora."));
            return;
        }
        data.set(path(player, "mode"), mode);
        save();
        Vindicator pet = getPet(player);
        if (pet != null) {
            updateName(player, pet);
            emote(pet, mode.equals("SLEEP") ? "sleep" : mode.equals("SIT") ? "sit" : mode.equals("WANDER") ? "curious" : "happy");
        }
        player.sendMessage(prefix() + color("&aModo do companheiro: &e" + mode));
    }


    @EventHandler
    public void onPetOwnerJoin(PlayerJoinEvent event) {
        Player owner = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (owner.isOnline()) getPet(owner);
        }, 10L);
    }

    private void followMovementTick() {
        for (Map.Entry<UUID, Vindicator> entry : active.entrySet()) {
            Player owner = Bukkit.getPlayer(entry.getKey());
            Vindicator pet = entry.getValue();
            if (owner == null || !owner.isOnline() || pet == null || !pet.isValid() || pet.isDead()) continue;
            if (isAngry(owner)) continue;
            String currentMode = mode(owner);
            if (currentMode.equals("FOLLOW") || currentMode.equals("GUARD") || currentMode.equals("EXPLORE")) {
                follow(owner, pet);
            }
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Vindicator>> iterator = active.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Vindicator> entry = iterator.next();
            UUID id = entry.getKey();
            Vindicator pet = entry.getValue();
            Player owner = Bukkit.getPlayer(id);
            if (owner == null || !owner.isOnline()) continue;
            if (!pet.isValid() || pet.isDead()) {
                iterator.remove();
                continue;
            }
            // Reforça o estado visível para corrigir entidades que herdaram invisibilidade.
            if (pet.isInvisible()) pet.setInvisible(false);
            if (pet.hasPotionEffect(PotionEffectType.INVISIBILITY))
                pet.removePotionEffect(PotionEffectType.INVISIBILITY);
            if (pet.getWorld() != owner.getWorld()) {
                pet.teleport(owner.getLocation().clone().add(1, 0, 1));
            }
            if (pet.getHealth() < pet.getMaxHealth() && now - restAt.getOrDefault(id, 0L) >= 3000L) {
                pet.setHealth(Math.min(pet.getMaxHealth(), pet.getHealth() + 1.0));
                restAt.put(id, now);
            }

            if (isAngry(owner)) {
                angryBehavior(owner, pet, now);
                continue;
            }

            String currentMode = mode(owner);
            double energy = energy(owner);
            if (energy <= 8 && !currentMode.equals("SLEEP") && !currentMode.equals("SIT")) {
                data.set(path(owner, "mode-before-rest"), currentMode);
                data.set(path(owner, "mode"), "REST");
                currentMode = "REST";
                emote(pet, "tired");
                owner.sendMessage(prefix() + color("&eSeu companheiro cansou e parou para descansar."));
            }

            if (currentMode.equals("FOLLOW")) {
                follow(owner, pet);
                drainEnergy(owner, 0.18);
            } else if (currentMode.equals("GUARD")) {
                follow(owner, pet);
                drainEnergy(owner, 0.22);
                protectOwner(owner, pet, now);
            } else if (currentMode.equals("EXPLORE")) {
                follow(owner, pet);
                protectOwner(owner, pet, now);
                drainEnergy(owner, 0.25);
            } else if (currentMode.equals("HOME_GUARD")) {
                protectHome(owner, pet, now);
                drainEnergy(owner, 0.22);
            } else if (currentMode.equals("WANDER")) {
                wander(owner, pet, now);
                drainEnergy(owner, 0.12);
            } else if (currentMode.equals("MINING")) {
                work(owner, pet, true, now);
            } else if (currentMode.equals("WOOD")) {
                work(owner, pet, false, now);
            } else if (currentMode.equals("SLEEP") || currentMode.equals("REST") || currentMode.equals("SIT") || currentMode.equals("STAY")) {
                pet.setVelocity(new Vector(0, Math.max(0, pet.getVelocity().getY()), 0));
                recoverEnergy(owner, currentMode.equals("SLEEP") || currentMode.equals("REST") ? 3.5 : 1.5);
            }
            updateName(owner, pet);
            applyAura(owner, pet);
            if (energy(owner) >= 95 && currentMode.equals("REST")) {
                data.set(path(owner, "mode"), data.getString(path(owner, "mode-before-rest"), "FOLLOW"));
                emote(pet, "happy");
            }
        }
        save();
    }

    private void follow(Player owner, Vindicator pet) {
        if (owner.getWorld() != pet.getWorld()) return;
        double distance = pet.getLocation().distance(owner.getLocation());
        if (distance > 18) {
            pet.teleport(owner.getLocation().clone().add(-owner.getLocation().getDirection().getX() * 1.5, 0,
                -owner.getLocation().getDirection().getZ() * 1.5));
            return;
        }
        if (distance < 2.2) {
            pet.setVelocity(new Vector(0, Math.max(0, pet.getVelocity().getY()), 0));
            playModel(pet, "idle", false);
            return;
        }
        Vector direction = owner.getLocation().toVector().subtract(pet.getLocation().toVector()).setY(0);
        if (direction.lengthSquared() > 0.01) {
            direction.normalize().multiply(0.22 + Math.min(0.16, upgrade(owner, "explore") * 0.006));
            if (pet.isOnGround()) direction.setY(0.18);
            if (!dangerAt(pet.getLocation().clone().add(direction))) {
                pet.setVelocity(direction);
                playModel(pet, "walk", false);
            }
        }
    }

    private void wander(Player owner, Vindicator pet, long now) {
        if (now < wanderAt.getOrDefault(owner.getUniqueId(), 0L)) return;
        wanderAt.put(owner.getUniqueId(), now + 5000L);
        double angle = Math.random() * Math.PI * 2;
        Vector step = new Vector(Math.cos(angle) * 0.20, pet.isOnGround() ? 0.12 : 0, Math.sin(angle) * 0.20);
        Location destination = pet.getLocation().clone().add(step);
        if (!dangerAt(destination) && destination.distanceSquared(owner.getLocation()) < 100) {
            pet.setVelocity(step);
            playModel(pet, "walk", false);
        } else emote(pet, "curious");
    }

    private boolean dangerAt(Location location) {
        if (location.getWorld() == null) return true;
        Material floor = location.getBlock().getRelative(0, -1, 0).getType();
        Material here = location.getBlock().getType();
        Material above = location.getBlock().getRelative(0, 1, 0).getType();
        boolean swimming = here == Material.WATER || here == Material.BUBBLE_COLUMN
            || above == Material.WATER || above == Material.BUBBLE_COLUMN;
        return isHazard(floor) || isHazard(here) || isHazard(above)
            || (!swimming && !floor.isSolid());
    }

    private boolean isHazard(Material material) {
        String n = material.name();
        return n.equals("LAVA") || n.equals("FIRE") || n.equals("SOUL_FIRE") || n.equals("MAGMA_BLOCK")
            || n.equals("CACTUS") || n.contains("CAMPFIRE") || n.equals("POWDER_SNOW")
            || n.equals("SWEET_BERRY_BUSH") || n.equals("WITHER_ROSE") || n.equals("POINTED_DRIPSTONE")
            || n.equals("FIRE") || n.equals("SOUL_FIRE") || n.equals("LAVA");
    }

    private void protectOwner(Player owner, Vindicator pet, long now) {
        attackNearest(owner, pet, owner.getLocation(), 8.0, now);
    }

    private void setHomeGuard(Player owner) {
        Location location = owner.getLocation();
        data.set(path(owner, "home-guard.world"), location.getWorld().getName());
        data.set(path(owner, "home-guard.x"), location.getX());
        data.set(path(owner, "home-guard.y"), location.getY());
        data.set(path(owner, "home-guard.z"), location.getZ());
        data.set(path(owner, "mode"), "HOME_GUARD");
        save();
        Vindicator pet = getPet(owner);
        if (pet != null) emote(pet, "curious");
        owner.sendMessage(prefix() + color("&aLocal de guarda marcado! &7Seu pet vai patrulhar esta área."));
    }

    private Location homeGuardLocation(Player owner) {
        String worldName = data.getString(path(owner, "home-guard.world"), "");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return owner.getLocation();
        return new Location(world, data.getDouble(path(owner, "home-guard.x")),
            data.getDouble(path(owner, "home-guard.y")), data.getDouble(path(owner, "home-guard.z")));
    }

    private void protectHome(Player owner, Vindicator pet, long now) {
        Location center = homeGuardLocation(owner);
        if (center.getWorld() != pet.getWorld()) {
            pet.teleport(center.clone().add(1, 0, 1));
            return;
        }
        if (pet.getLocation().distanceSquared(center) > 16) {
            if (pet.getLocation().distanceSquared(center) > 324) {
                pet.teleport(center.clone().add(1, 0, 1));
            } else {
                Vector direction = center.toVector().subtract(pet.getLocation().toVector()).setY(0);
                if (direction.lengthSquared() > 0.01) {
                    direction.normalize().multiply(0.22);
                    if (pet.isOnGround()) direction.setY(0.14);
                    if (!dangerAt(pet.getLocation().clone().add(direction))) pet.setVelocity(direction);
                }
            }
        } else {
            pet.setVelocity(new Vector(0, Math.max(0, pet.getVelocity().getY()), 0));
            playModel(pet, "idle", false);
        }
        attackNearest(owner, pet, center, 9.0, now);
    }

    private void attackNearest(Player owner, Vindicator pet, Location center, double radius, long now) {
        if (now < cooldowns.getOrDefault(owner.getUniqueId(), 0L)) return;
        Monster target = null;
        double best = radius * radius;
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, 6, radius)) {
            if (!(entity instanceof Monster monster) || isForbidden(monster) || isPet(monster)) continue;
            if (monster instanceof EnderDragon || monster instanceof Wither || monster instanceof Warden) continue;
            double distance = monster.getLocation().distanceSquared(center);
            if (distance < best) { best = distance; target = monster; }
        }
        if (target == null) return;
        cooldowns.put(owner.getUniqueId(), now + 1200L);
        attack(owner, pet, target, now);
    }

    private boolean isForbidden(Entity entity) {
        return entity instanceof EnderDragon || entity instanceof Wither || entity instanceof Warden
            || entity.getType().name().contains("ELDER_GUARDIAN")
            || entity.getType().name().contains("RAVAGER")
            || entity instanceof Player || isPet(entity);
    }

    private void attack(Player owner, Vindicator pet, Monster target, long now) {
        if (isForbidden(target) || !target.isValid() || target.isDead()) return;
        ItemStack weapon = data.getItemStack(path(owner, "gear.weapon"));
        String material = weapon == null ? "" : weapon.getType().name();
        if (material.equals("MACE")) {
            maceSlam(owner, pet, target);
            return;
        }
        double base = 3.5 + upgrade(owner, "combat") * 0.45;
        if (weapon != null && !weapon.getType().isAir()) base += weaponBase(weapon.getType());

        if (material.equals("BOW") || material.equals("CROSSBOW")) {
            Vector aim = target.getEyeLocation().toVector().subtract(pet.getEyeLocation().toVector());
            if (aim.lengthSquared() > 0.01) {
                org.bukkit.entity.Arrow arrow = pet.getWorld().spawnArrow(pet.getEyeLocation(),
                    aim.normalize().multiply(material.equals("CROSSBOW") ? 2.8 : 2.4),
                    1.8f, 0.4f);
                arrow.setShooter(pet);
                arrow.setDamage(base + 2.0);
                arrow.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
                addPetXp(owner, 10);
                drainEnergy(owner, 1.0);
                emote(pet, "attack");
                return;
            }
        }
        if (material.endsWith("_SPEAR")) {
            Vector charge = target.getLocation().toVector().subtract(pet.getLocation().toVector()).normalize().multiply(0.85);
            charge.setY(0.15);
            pet.setVelocity(charge);
        }
        if (weapon != null && weapon.containsEnchantment(Enchantment.SHARPNESS)) {
            base += weapon.getEnchantmentLevel(Enchantment.SHARPNESS) * 0.45;
        }
        target.damage(base, pet);
        target.setVelocity(target.getVelocity().add(target.getLocation().toVector()
            .subtract(pet.getLocation().toVector()).normalize().multiply(0.22)));
        addPetXp(owner, 10);
        drainEnergy(owner, 1.4);
        emote(pet, "attack");
    }

    private double weaponBase(Material weapon) {
        String n = weapon.name();
        if (n.contains("NETHERITE")) return 7.0;
        if (n.contains("DIAMOND")) return 6.0;
        if (n.contains("IRON")) return 5.0;
        if (n.contains("GOLD")) return 4.0;
        if (n.contains("STONE")) return 4.5;
        if (n.contains("SWORD") || n.contains("SPEAR") || n.equals("MACE")) return 4.0;
        if (n.contains("AXE")) return 5.0;
        return 2.5;
    }

    private void maceSlam(Player owner, Vindicator pet, Monster target) {
        if (!target.isValid() || target.isDead() || isForbidden(target)) return;
        long currentTime = System.currentTimeMillis();
        if (maceCooldowns.getOrDefault(owner.getUniqueId(), 0L) > currentTime) return;
        maceCooldowns.put(owner.getUniqueId(), currentTime + 3500L);
        ItemStack chest = data.getItemStack(path(owner, "gear.chest"));
        boolean hasElytra = chest != null && chest.getType() == Material.ELYTRA;
        int charges = data.getInt(path(owner, "wind"), 0);
        boolean poweredFlight = hasElytra && charges > 0;
        if (poweredFlight) data.set(path(owner, "wind"), charges - 1);

        pet.setGravity(false);
        pet.setVelocity(new Vector(0, poweredFlight ? 1.05 : 1.10, 0));
        emote(pet, "airborne");
        save();
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!pet.isValid() || !target.isValid() || target.isDead()) {
                pet.setGravity(true);
                return;
            }
            Vector aim = target.getLocation().toVector().subtract(pet.getLocation().toVector()).normalize();
            pet.setVelocity(aim.multiply(poweredFlight ? 1.8 : 1.1).setY(-0.95));
            pet.setGravity(true);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!pet.isValid() || !target.isValid() || target.isDead() || isForbidden(target)) return;
                if (pet.getLocation().distanceSquared(target.getLocation()) <= 16) {
                    ItemStack mace = data.getItemStack(path(owner, "gear.weapon"));
                    int density = mace == null ? 0 : mace.getEnchantmentLevel(RegistryLookup.enchantment("density"));
                    double fall = poweredFlight ? 8 : 4;
                    double damage = 5.0 + fall * (0.5 + density * 0.25) + upgrade(owner, "combat") * 0.5;
                    target.damage(Math.min(32, damage), pet);
                    target.setVelocity(target.getVelocity().add(new Vector(0, 0.65, 0)));
                    addPetXp(owner, 16);
                    emote(pet, "impact");
                }
            }, 5L);
        }, poweredFlight ? 10L : 7L);
        slamTasks.put(owner.getUniqueId(), task);
    }

    private void work(Player owner, Vindicator pet, boolean mining, long now) {
        if (energy(owner) < 15) return;
        if (now < cooldowns.getOrDefault(owner.getUniqueId(), 0L)) return;
        ItemStack tool = data.getItemStack(path(owner, "gear.weapon"));
        if (tool == null || tool.getType().isAir()
            || (mining && !tool.getType().name().endsWith("_PICKAXE"))
            || (!mining && !tool.getType().name().endsWith("_AXE"))) {
            return;
        }
        Block target = findWorkBlock(pet.getLocation(), mining);
        if (target == null) return;
        BlockBreakEvent event = new BlockBreakEvent(target, owner);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        List<ItemStack> drops = new ArrayList<>(target.getDrops(tool));
        target.setType(Material.AIR, false);
        for (ItemStack drop : drops) give(owner, drop);
        cooldowns.put(owner.getUniqueId(), now + Math.max(1200L, 4500L - upgrade(owner, mining ? "mining" : "wood") * 120L));
        drainEnergy(owner, 4.0);
        addPetXp(owner, 8);
        emote(pet, "work");
    }

    private Block findWorkBlock(Location center, boolean mining) {
        World world = center.getWorld();
        int radius = 4;
        Block best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) for (int y = -2; y <= 2; y++) for (int z = -radius; z <= radius; z++) {
            Block block = world.getBlockAt(center.getBlockX()+x, center.getBlockY()+y, center.getBlockZ()+z);
            String n = block.getType().name();
            boolean match = mining
                ? n.endsWith("_ORE") || n.equals("ANCIENT_DEBRIS")
                : n.endsWith("_LOG") || n.endsWith("_STEM") || n.endsWith("_HYPHAE");
            if (!match || !block.getType().isBlock()) continue;
            double dist = block.getLocation().distanceSquared(center);
            if (dist < bestDistance) { bestDistance = dist; best = block; }
        }
        return best;
    }

    private void buildShelter(Player owner) {
        String survivalWorld = plugin.getConfig().getString("worlds.survival", "world");
        if (!owner.getWorld().getName().equalsIgnoreCase(survivalWorld)
            || !plugin.getConfig().getBoolean("world-rules.survival.build", true)) {
            owner.sendMessage(prefix() + color("&cO pet só pode construir no mundo Survival."));
            return;
        }
        if (mode(owner).equals("REST")) {
            owner.sendMessage(prefix() + color("&cO companheiro precisa descansar antes de construir."));
            return;
        }
        int available = countMaterial(owner, Material.OAK_PLANKS);
        if (available < 24) {
            owner.sendMessage(prefix() + color("&cO pet precisa de pelo menos 24 tábuas de carvalho."));
            return;
        }
        Location base = owner.getLocation().getBlock().getLocation().add(2, 0, 2);
        int built = 0;
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            for (int y = 0; y < 3; y++) {
                boolean wall = x == 0 || x == 2 || z == 0 || z == 2;
                boolean roof = y == 2;
                boolean doorway = x == 1 && z == 0 && y < 2;
                if (!wall && !roof || doorway) continue;
                Block block = base.getWorld().getBlockAt(base.getBlockX()+x, base.getBlockY()+y, base.getBlockZ()+z);
                if (!block.getType().isAir() || !claims.canBuildAt(owner, block.getLocation())) continue;
                block.setType(Material.OAK_PLANKS, false);
                takeMaterial(owner, Material.OAK_PLANKS, 1);
                built++;
            }
        }
        if (built > 0) {
            addPetXp(owner, built * 2L);
            drainEnergy(owner, 20);
            owner.sendMessage(prefix() + color("&aSeu companheiro construiu parte de um abrigo com &f" + built + " blocos&a."));
            emote(getPet(owner), "happy");
        } else owner.sendMessage(prefix() + color("&cNão há espaço livre ou permissão para construir aqui."));
    }

    private int countMaterial(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents())
            if (stack != null && stack.getType() == material) total += stack.getAmount();
        return total;
    }

    private void takeMaterial(Player player, Material material, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().getStorageContents().length && remaining > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack == null || stack.getType() != material) continue;
            int take = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            remaining -= take;
            if (stack.getAmount() <= 0) player.getInventory().setItem(i, null);
        }
    }

    private void give(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack stack : leftover.values()) player.getWorld().dropItemNaturally(player.getLocation(), stack);
    }

    private void addPetXp(Player owner, long amount) {
        long xp = xp(owner) + amount;
        int level = level(owner);
        while (level < 100 && xp >= xpNeed(level)) {
            xp -= xpNeed(level);
            level++;
            if (level % 5 == 0) data.set(path(owner, "points"), points(owner) + 1);
            owner.sendMessage(prefix() + color("&a&lPET LEVEL UP! &7Nível &e" + level));
        }
        data.set(path(owner, "xp"), xp);
        data.set(path(owner, "level"), level);
        save();
    }

    private long xpNeed(int level) { return 100L + level * 40L + level * level * 5L; }

    private void drainEnergy(Player owner, double amount) {
        data.set(path(owner, "energy"), Math.max(0, energy(owner) - amount));
    }

    private void recoverEnergy(Player owner, double amount) {
        data.set(path(owner, "energy"), Math.min(100, energy(owner) + amount));
    }

    private void registerOwnerWarning(Player owner, Vindicator pet, boolean directHit) {
        long now = System.currentTimeMillis();
        List<Long> hits = ownerHits.computeIfAbsent(owner.getUniqueId(), key -> new ArrayList<>());
        hits.removeIf(time -> now - time > 10000L);
        hits.add(now);
        if (hits.size() >= 5) {
            int angerScore = Math.min(100, data.getInt(path(owner, "anger"), 0) + hits.size() * 10);
            long angerDuration = Math.min(6L * 60L * 60L * 1000L, (30L * 60L * 1000L) + angerScore * 60_000L);
            long angerEnd = now + angerDuration;
            angryUntil.put(owner.getUniqueId(), angerEnd);
            data.set(path(owner, "anger-until"), angerEnd);
            data.set(path(owner, "mode"), "WANDER");
            data.set(path(owner, "anger"), angerScore);
            owner.sendMessage(prefix() + color("&c&lSEU PET FICOU IRRITADO! &7Ele vai se defender por aproximadamente ")
                + (angerDuration / 60000L) + color("&7 minutos. O tempo aumenta se você continuar batendo nele."));
            emote(pet, "angry");
            hits.clear();
            save();
        } else if (directHit) {
            owner.sendMessage(prefix() + color("&eEi! Seu companheiro sentiu esse golpe. Cuidado com ele."));
            emote(pet, "sad");
        } else {
            owner.sendMessage(prefix() + color("&eSeu golpe passou muito perto do companheiro. Ele percebeu."));
            emote(pet, "sad");
        }
    }

    private boolean isAngry(Player owner) {
        long until = Math.max(angryUntil.getOrDefault(owner.getUniqueId(), 0L),
            data.getLong(path(owner, "anger-until"), 0L));
        return until > System.currentTimeMillis();
    }

    private void angryBehavior(Player owner, Vindicator pet, long now) {
        long angerEnd = Math.max(angryUntil.getOrDefault(owner.getUniqueId(), 0L),
            data.getLong(path(owner, "anger-until"), 0L));
        if (now >= angerEnd) {
            angryUntil.remove(owner.getUniqueId());
            data.set(path(owner, "anger-until"), 0L);
            owner.sendMessage(prefix() + color("&aSeu companheiro se acalmou e voltou a confiar em você."));
            data.set(path(owner, "anger"), Math.max(0, data.getInt(path(owner, "anger"), 0) - 20));
            data.set(path(owner, "mode"), "FOLLOW");
            emote(pet, "curious");
            save();
            return;
        }
        if (now >= cooldowns.getOrDefault(owner.getUniqueId(), 0L)) {
            cooldowns.put(owner.getUniqueId(), now + 1200L);
            if (owner.getHealth() > 6.0) {
                // Dano base de 4 corações; a armadura e os encantamentos do jogador reduzem o dano final.
                owner.damage(Math.min(4.0, owner.getHealth() - 6.0), pet);
                owner.sendMessage(prefix() + color("&cSeu companheiro está se defendendo!"));
            }
            Vector away = pet.getLocation().toVector().subtract(owner.getLocation().toVector()).setY(0);
            if (away.lengthSquared() > 0.01) pet.setVelocity(away.normalize().multiply(0.35));
        }
        updateName(owner, pet);
    }

    private void updateName(Player owner, Vindicator pet) {
        String suffix = isAngry(owner) ? " &c>:( "
            : energy(owner) < 18 ? " &7zZ"
            : mode(owner).equals("SLEEP") || mode(owner).equals("REST") ? " &bzZ"
            : mode(owner).equals("GUARD") ? " &c!" : " &a♥";
        pet.setCustomName(color("&8[&dPet&8] &f" + name(owner) + suffix));
    }

    private void emote(Vindicator pet, String emote) {
        if (pet == null || !pet.isValid()) return;
        String animation = switch (emote) {
            case "happy" -> "happy";
            case "angry" -> "angry";
            case "sleep", "tired" -> "sleep";
            case "attack" -> "attack";
            case "impact" -> "slam";
            case "airborne" -> "jump";
            case "work" -> "work";
            case "curious" -> "idle";
            case "sit" -> "sit";
            default -> "idle";
        };
        playModel(pet, animation, !emote.equals("sleep") && !emote.equals("tired"));
        Location at = pet.getLocation().add(0, 1.7, 0);
        switch (emote) {
            case "happy" -> {
                pet.getWorld().spawnParticle(Particle.HEART, at, 4, 0.35, 0.25, 0.35, 0.02);
                pet.getWorld().playSound(pet.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.6f, 1.4f);
            }
            case "angry" -> {
                pet.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, at, 4, 0.25, 0.2, 0.25, 0.01);
                pet.getWorld().playSound(pet.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 0.7f);
            }
            case "sleep", "tired" -> pet.getWorld().spawnParticle(Particle.CLOUD, at, 5, 0.2, 0.2, 0.2, 0.01);
            case "attack", "impact" -> pet.getWorld().spawnParticle(Particle.CRIT, at, 8, 0.3, 0.25, 0.3, 0.1);
            case "airborne" -> pet.getWorld().spawnParticle(Particle.CLOUD, at, 8, 0.4, 0.2, 0.4, 0.04);
            case "work" -> pet.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at, 3, 0.25, 0.2, 0.25, 0.01);
            default -> pet.getWorld().spawnParticle(Particle.NOTE, at, 3, 0.2, 0.2, 0.2, 0.1);
        }
    }

    private void applyAura(Player owner, Vindicator pet) {
        String aura = data.getString(path(owner, "aura"), "NONE");
        Particle particle = switch (aura) {
            case "PURPLE" -> Particle.PORTAL;
            case "GOLD" -> Particle.FLAME;
            case "BLUE" -> Particle.END_ROD;
            default -> null;
        };
        if (particle != null) pet.getWorld().spawnParticle(particle, pet.getLocation().add(0, 1, 0), 1, 0.25, 0.4, 0.25, 0.01);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void protectPetDamage(EntityDamageEvent event) {
        if (!isPet(event.getEntity())) return;
        Vindicator pet = (Vindicator) event.getEntity();
        if (event.isCancelled()) return;
        Player owner = ownerOf(pet);
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Player attacker = attackingPlayer(byEntity.getDamager());
            if (attacker != null && (owner == null || !attacker.equals(owner))) {
                event.setCancelled(true);
                return;
            }
            if (attacker != null && owner != null && attacker.equals(owner)) {
                if (attacker.isSneaking()) {
                    event.setCancelled(true);
                    openCosmetics(attacker);
                    return;
                }
                if (event.isCancelled()) return;
                registerOwnerWarning(owner, pet, true);
            }
            if (isPet(byEntity.getDamager())) {
                event.setCancelled(true);
                return;
            }
        }
        // O pet pode receber dano visual, mas sempre fica com pelo menos 1 ponto de vida.
        double allowed = Math.max(0.0, pet.getHealth() - 1.0);
        event.setDamage(Math.min(event.getFinalDamage(), allowed));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (pet.isValid() && !pet.isDead()) pet.setHealth(Math.min(pet.getMaxHealth(), pet.getHealth() + 1.0));
        }, 40L);
    }

    private Player attackingPlayer(Entity damager) {
        if (damager instanceof Player player) return player;
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) return player;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void preventPetPlayerDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        Entity petSource = isPet(damager) ? damager : null;
        if (petSource == null && damager instanceof Projectile projectile
            && projectile.getShooter() instanceof Entity shooter && isPet(shooter)) {
            petSource = shooter;
        }
        if (petSource == null || !(event.getEntity() instanceof Player victim)) return;

        Player owner = ownerOf(petSource);
        // A única exceção é a defesa irritada contra o próprio dono; nunca pode matar.
        if (owner == null || !owner.equals(victim) || !isAngry(owner) || victim.getHealth() <= 6.0) {
            event.setCancelled(true);
            return;
        }
        event.setDamage(Math.min(event.getDamage(), Math.max(0.0, victim.getHealth() - 6.0)));
    }

    @EventHandler(ignoreCancelled = true)
    public void noPetTargets(EntityTargetEvent event) {
        if (!isPet(event.getEntity())) return;
        if (event.getTarget() instanceof Player || event.getTarget() != null && isForbidden(event.getTarget()))
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void preventPetPortals(EntityPortalEvent event) {
        if (isPet(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void playerPortalsOnlyRtp(PlayerPortalEvent event) {
        event.setCancelled(true);
        event.getPlayer().sendMessage(prefix() + color("&cPortais estão desativados. Use &f/rtp &cpara viajar entre dimensões."));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void followOwnerTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null) return;
        if (event.getFrom().getWorld() == event.getTo().getWorld()
            && event.getFrom().distanceSquared(event.getTo()) < 144) return;
        Player owner = event.getPlayer();
        Vindicator pet = getPet(owner);
        if (pet == null) return;
        Location target = event.getTo().clone().add(1, 0, 1);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (pet.isValid() && owner.isOnline()) {
                pet.teleport(target);
                registerPet(owner, pet);
            }
        }, 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Vindicator pet = active.get(id);
        if (pet != null && pet.isValid()) pet.setVelocity(new Vector(0, 0, 0));
        ownerHits.remove(id);
        cooldowns.remove(id);
        maceCooldowns.remove(id);
        wanderAt.remove(id);
        angryUntil.remove(id);
        BukkitTask task = slamTasks.remove(id);
        if (task != null) task.cancel();
    }

    private void save() {
        try { data.save(file); }
        catch (Exception ex) { plugin.getLogger().severe("Não foi possível salvar pets.yml: " + ex.getMessage()); }
    }

    private String prefix() {
        return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private static final class RegistryLookup {
        static Enchantment enchantment(String key) {
            return org.bukkit.Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
        }
    }
}
