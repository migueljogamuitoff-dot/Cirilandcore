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
import org.bukkit.FluidCollisionMode;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Wither;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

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
    private final Map<UUID, Mob> active = new HashMap<>();
    private final Map<UUID, UUID> retaliationTargets = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> maceCooldowns = new HashMap<>();
    private final Map<UUID, Long> sonicCooldowns = new HashMap<>();
    private final Map<UUID, List<Long>> ownerHits = new HashMap<>();
    private final Map<UUID, Long> angryUntil = new HashMap<>();
    private final Map<UUID, Long> wanderAt = new HashMap<>();
    private final Map<UUID, Long> restAt = new HashMap<>();
    private final Map<UUID, Location> workTargets = new HashMap<>();
    private final Map<UUID, Location> caveTargets = new HashMap<>();
    private final Map<UUID, Long> caveScanAt = new HashMap<>();
    private final Map<UUID, Long> workScanAt = new HashMap<>();
    private final Map<UUID, Location> pathGoals = new HashMap<>();
    private final Map<UUID, Long> pathRefreshAt = new HashMap<>();
    private final Map<UUID, Location> movementSamples = new HashMap<>();
    private final Map<UUID, Long> movementProgressAt = new HashMap<>();
    private final Map<String, Long> abilityCooldowns = new HashMap<>();
    private final Map<UUID, BukkitTask> slamTasks = new HashMap<>();

    private static final String MAIN = color("&8✦ &5THE WORLD SMP &8- &dCompanheiro");
    private static final String ACTIONS = color("&8✦ &5THE WORLD SMP &8- &dOrdens");
    private static final String EQUIP = color("&8✦ &5THE WORLD SMP &8- &eInventário do Companheiro");
    private static final String PET_RESOURCES = color("&8✦ &5THE WORLD SMP &8- &bEscolher Recursos");
    private static final String PET_QUANTITY = color("&8✦ &5THE WORLD SMP &8- &eQuantidade da Expedição");
    private static final String UPGRADES = color("&8✦ &5THE WORLD SMP &8- &bUpgrades");
    private static final String COSMETICS = color("&8✦ &5THE WORLD SMP &8- &dPersonalização");
    private static final String OUTLINES_TITLE = color("&8✦ &bContornos do Companheiro");
    private static final String PET_STORE = color("&8✦ &5THE WORLD SMP &8- &aLoja de Pets");
    private static final String PET_SKINS = color("&8✦ &5THE WORLD SMP &8- &dSkins e Habilidades");
    private static final String PET_FORMS = color("&8✦ &5THE WORLD SMP &8- &dFormas do Dono");
    private static final String PET_ENCHANT = color("&8✦ &5THE WORLD SMP &8- &dEncantar com o Pet");
    private static final String HIDDEN = color("&0TWSMP_PET:");
    private static final int[] SLOTS = {10, 12, 13, 14, 15};
    private static final String[] GEAR = {"weapon", "helmet", "chest", "legs", "boots"};
    private static final String[] OWNER_FORMS = {
        "ZOMBIE", "SKELETON", "CREEPER", "SPIDER", "BLAZE", "ENDERMAN",
        "IRON_GOLEM", "CAT", "PIG", "COW", "ALLAY", "AXOLOTL", "TURTLE",
        "SNOW_GOLEM", "PANDA", "SLIME", "MAGMA_CUBE", "PHANTOM", "HUSK", "WITHER"
    };
    // Catálogo sem raposa, lobo ou abelha: espécies que costumam fugir, perseguir ou dar problemas.
    private static final String[] SHOP_PETS = {
        "ZOMBIE", "SKELETON", "SPIDER", "CREEPER", "BLAZE", "IRON_GOLEM",
        "ENDERMAN", "ALLAY", "AXOLOTL", "TURTLE", "SNOW_GOLEM", "PANDA",
        "SLIME", "MAGMA_CUBE", "HUSK", "CAT"
    };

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
        Bukkit.getScheduler().runTaskTimer(plugin, this::followMovementTick, 10L, 10L);
    }

    public boolean command(Player player, String[] args) {
        if (isAngry(player) && !isOwner(player)) {
            if (args.length == 0) { openMain(player); return true; }
            String requested = args[0].toLowerCase(java.util.Locale.ROOT);
            if (requested.equals("skin") || requested.equals("skins") || requested.equals("visual")
                || requested.equals("loja") || requested.equals("comprar")) {
                if (requested.equals("loja") || requested.equals("comprar") || args.length < 2) openPetSkins(player);
                else setPetSkin(player, args[1]);
                return true;
            }
            player.sendMessage(prefix() + color("&cSeu companheiro está irritado: o menu de skins continua disponível, mas ele não aceita ordens."));
            return true;
        }
        if (args.length == 0) {
            Mob pet = getPet(player);
            if (pet != null) openMain(player);
            else if (isOwner(player)) openOwnerForms(player);
            else if (isSuperVip(player) || isVip(player)) {
                String premium = "WITHER";
                data.set(path(player, "pet-type"), premium);
                unlockType(player, premium);
                save();
                summon(player);
            } else if (!unlockedTypes(player).isEmpty()) {
                data.set(path(player, "pet-type"), unlockedTypes(player).get(0));
                save();
                summon(player);
            } else openPetStore(player);
            return true;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "chamar", "summon" -> summon(player);
            case "guardar", "recall" -> recall(player);
            case "equipar", "equip" -> openEquipment(player);
            case "upgrade", "melhorar" -> openUpgrades(player);
            case "loja", "comprar" -> openPetSkins(player);
            case "formas", "tipos" -> {
                if (isOwner(player)) openOwnerForms(player);
                else openPetStore(player);
            }
            case "tipo", "forma" -> {
                if (args.length >= 2) setPetType(player, args[1].toUpperCase(java.util.Locale.ROOT));
                else if (isOwner(player)) openOwnerForms(player);
                else openPetStore(player);
            }
            case "skin", "skins", "visual" -> {
                if (args.length >= 2 && isOwner(player) && isKnownForm(args[1].toUpperCase(java.util.Locale.ROOT)))
                    setPetType(player, args[1].toUpperCase(java.util.Locale.ROOT));
                else if (args.length >= 2) setPetSkin(player, args[1]);
                else openPetSkins(player);
            }
            case "nome", "name", "renomear" -> rename(player, args);
            case "seguir" -> setMode(player, "FOLLOW");
            case "parar" -> setMode(player, "STAY");
            case "vagar" -> setMode(player, "WANDER");
            case "sentar", "senta", "sit" -> setMode(player, "SIT");
            case "dormir", "sleep" -> setMode(player, "SLEEP");
            case "explorar", "explore" -> setMode(player, "EXPLORE");
            case "minerar", "mine", "madeira", "coletar", "wood" -> player.sendMessage(prefix() + color("&cAs expedições de coleta do pet foram desativadas."));
            case "proteger", "guard" -> setMode(player, "GUARD");
            case "encantar", "enchant" -> openPetEnchant(player);
            default -> player.sendMessage(prefix() + color("&cUse /pet, /pet loja, /pet tipo, /pet tamanho ou /pet guardar."));
        }
        return true;
    }

    private void summon(Player owner) {
        Mob found = getPet(owner);
        if (found != null) {
            owner.sendMessage(prefix() + color("&eSeu companheiro já está aqui."));
            openMain(owner);
            return;
        }
        String selected = data.getString(path(owner, "pet-type"), "");
        if (selected.isBlank()) {
            if (isOwner(owner)) { openOwnerForms(owner); return; }
            if (isSuperVip(owner) || isVip(owner)) selected = "WITHER";
            else if (!unlockedTypes(owner).isEmpty()) selected = unlockedTypes(owner).get(0);
            else { openPetStore(owner); return; }
            data.set(path(owner, "pet-type"), selected);
            unlockType(owner, selected);
            save();
        }
        Location spawn = owner.getLocation().clone().add(owner.getLocation().getDirection().multiply(-1.6));
        spawn.setY(owner.getLocation().getY());
        spawnPetAt(owner, spawn);
    }

    private void spawnPetAt(Player owner, Location spawn) {
        EntityType type = resolvePetType(data.getString(path(owner, "pet-type"), "ZOMBIE"));
        Entity spawned;
        try { spawned = owner.getWorld().spawnEntity(spawn, type, CreatureSpawnEvent.SpawnReason.CUSTOM); }
        catch (IllegalArgumentException | IllegalStateException ex) {
            owner.sendMessage(prefix() + color("&cNão foi possível criar esse tipo de pet: &f" + type.name()));
            return;
        }
        if (!(spawned instanceof Mob pet)) {
            spawned.remove();
            owner.sendMessage(prefix() + color("&cEsse tipo não é compatível com companheiros."));
            return;
        }
        registerPet(owner, pet);
        active.put(owner.getUniqueId(), pet);
        data.set(path(owner, "entity"), pet.getUniqueId().toString());
        if (!data.contains(path(owner, "name"))) data.set(path(owner, "name"), "Companheiro");
        if (!data.contains(path(owner, "mode"))) data.set(path(owner, "mode"), "FOLLOW");
        if (!data.contains(path(owner, "energy"))) data.set(path(owner, "energy"), 100.0);
        save();
        applyGear(owner, pet);
        emote(pet, "happy");
        owner.sendMessage(prefix() + color("&aSeu companheiro chegou! &7Forma: &f" + type.name() + "&a. Habilidade especial ativa."));
        openMain(owner);
    }

    private boolean isOwner(Player player) {
        return (player.getName().equalsIgnoreCase("Cirilo01") || player.getName().equalsIgnoreCase("Maedocirilo01")) || player.isOp()
            || player.hasPermission("ciriland.admin")
            || player.hasPermission("ciriland.rank.dono")
            || player.hasPermission("ciriland.kit.dono");
    }

    private boolean isVip(Player player) {
        if (isOwner(player)) return true;
        if (player.hasPermission("ciriland.rank.vip") || player.hasPermission("ciriland.rank.supervip")) return true;
        return plugin.getEconomyMarketKits() != null
            && (plugin.getEconomyMarketKits().storedRank(player).equals("vip")
                || plugin.getEconomyMarketKits().storedRank(player).equals("supervip"));
    }

    private boolean isSuperVip(Player player) {
        if (isOwner(player)) return true;
        if (player.hasPermission("ciriland.rank.supervip")) return true;
        return plugin.getEconomyMarketKits() != null
            && plugin.getEconomyMarketKits().storedRank(player).equals("supervip");
    }

    private boolean isRetiredForm(String type) {
        return type!=null && java.util.Set.of("FOX","WOLF","BEE","RAVAGER","WARDEN","VINDICATOR").contains(type.toUpperCase(java.util.Locale.ROOT));
    }

    private List<String> unlockedTypes(Player player) {
        List<String> unlocked=new ArrayList<>(data.getStringList(path(player, "unlocked-pets")));
        boolean changed=unlocked.removeIf(this::isRetiredForm);
        if(changed){
            if(!unlocked.contains("IRON_GOLEM"))unlocked.add("IRON_GOLEM");
            data.set(path(player,"unlocked-pets"),unlocked);
            save();
        }
        return unlocked;
    }

    // Cada skin permanente melhora a inteligência; o catálogo inteiro é o limite.
    private int intelligence(Player owner) {
        int count = isOwner(owner) ? SHOP_PETS.length : unlockedTypes(owner).size();
        if (isVip(owner) && !isOwner(owner)) count++;
        if (isSuperVip(owner) && !isOwner(owner)) count++;
        return Math.max(0, Math.min(SHOP_PETS.length, count));
    }

    private boolean hasPetEntitlement(Player player) {
        return isOwner(player) || isVip(player) || !unlockedTypes(player).isEmpty();
    }

    private void unlockType(Player player, String type) {
        List<String> unlocked = new ArrayList<>(unlockedTypes(player));
        if (!unlocked.contains(type)) unlocked.add(type);
        data.set(path(player, "unlocked-pets"), unlocked);
    }

    private boolean isKnownForm(String type) {
        for (String value : OWNER_FORMS) if (value.equals(type)) return true;
        for (String value : SHOP_PETS) if (value.equals(type)) return true;
        return type.equals("WITHER");
    }

    private EntityType resolvePetType(String raw) {
        try {
            EntityType type = EntityType.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
            if (isKnownForm(type.name())) return type;
        } catch (IllegalArgumentException ignored) { }
        return EntityType.ZOMBIE;
    }

    private void openPetStore(Player player) {
        openPetSkins(player);
    }

    private void openPetSkins(Player player) {
        if (isOwner(player)) { openOwnerForms(player); return; }
        Inventory inv = Bukkit.createInventory(null, 54, PET_SKINS);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&lTHE WORLD SMP — SKINS DE PET",
            List.of("&7Cada skin libera uma habilidade permanente", "&7Todas as skins compradas fortalecem seu pet",
                "&7Poder desbloqueado: &e" + intelligence(player) + "/" + SHOP_PETS.length, "&7VIP/SuperVIP: mini Wither Boss"), "HEADER"));
        Material[] icons = {Material.ZOMBIE_HEAD,Material.SKELETON_SKULL,Material.SPIDER_EYE,Material.GUNPOWDER,
            Material.BLAZE_ROD,Material.IRON_BLOCK,Material.ENDER_PEARL,Material.ALLAY_SPAWN_EGG,
            Material.TROPICAL_FISH,Material.TURTLE_HELMET,Material.SNOWBALL,Material.BAMBOO,
            Material.SLIME_BALL,Material.MAGMA_CREAM,Material.ROTTEN_FLESH,Material.CAT_SPAWN_EGG};
        int[] slots = {10,11,12,13,14,15,16,17,19,20,21,22,23,24,25,26};
        for (int i=0;i<SHOP_PETS.length;i++) {
            String type=SHOP_PETS[i];
            double price=petPrice(type);
            boolean unlocked=unlockedTypes(player).contains(type);
            inv.setItem(slots[i], icon(icons[i], "&d&lSkin "+type.replace('_',' '),
                List.of("&7Aparência + habilidade: "+abilityDescription(type),
                    "&7Compra permanente: &e"+String.format(java.util.Locale.US,"%,.0f",price)+" moedas",
                    unlocked ? "&aComprada — clique para equipar" : "&eClique para comprar e desbloquear"),
                (unlocked ? "USE:" : "BUY:")+type));
        }
        inv.setItem(31, icon(Material.WITHER_SKELETON_SKULL, "&cMini Wither Boss — VIP",
            List.of("&7Pet especial de rank VIP", "&7Habilidade: Pulso da Decadência",
                isVip(player) ? "&aSeu rank libera este pet" : "&cRequer VIP"), "RANK:WITHER"));
        inv.setItem(49, icon(Material.ARROW, "&eVoltar", List.of(), "BACK"));
        frame(inv);
        player.openInventory(inv);
    }

    private double petPrice(String type) {
        return switch (type) {
            case "ZOMBIE" -> 2500;
            case "SKELETON" -> 3500;
            case "SPIDER" -> 4200;
            case "CAT" -> 5000;
            case "ALLAY" -> 11000;
            case "AXOLOTL" -> 12500;
            case "TURTLE" -> 12000;
            case "SNOW_GOLEM" -> 13500;
            case "PANDA" -> 15500;
            case "SLIME" -> 14500;
            case "MAGMA_CUBE" -> 17000;
            case "HUSK" -> 11500;
            case "CREEPER" -> 10000;
            case "BLAZE" -> 12500;
            case "IRON_GOLEM" -> 18000;
            case "ENDERMAN" -> 22000;
            default -> 3000;
        };
    }

    private String abilityDescription(String type) {
        return switch (type) {
            case "ZOMBIE" -> "&aRegeneração: recupera vida aos poucos";
            case "SKELETON" -> "&cVisão de Caçador: pressa temporária";
            case "SPIDER" -> "&bAgilidade: velocidade e salto";
            case "ALLAY" -> "&bSorte Alada: sorte e absorção";
            case "AXOLOTL" -> "&3Benção Aquática: respiração e nado";
            case "TURTLE" -> "&aCasco Ancestral: resistência e respiração";
            case "SNOW_GOLEM" -> "&fCoração Gelado: velocidade e proteção";
            case "PANDA" -> "&6Força Serena: absorção e regeneração";
            case "SLIME" -> "&aSalto Elástico: salto e resistência";
            case "MAGMA_CUBE" -> "&cNúcleo Flamejante: fogo e força";
            case "HUSK" -> "&eSobrevivente: força e regeneração";
            case "CAT" -> "&dAgilidade Felina: velocidade e sorte";
            case "CREEPER" -> "&aPulso Explosivo: dano e empurrão em monstros";
            case "BLAZE" -> "&6Chama Viva: resistência ao fogo";
            case "IRON_GOLEM" -> "&fGuardião: resistência a dano";
            case "ENDERMAN" -> "&5Passo do Vazio: velocidade temporária";
            case "WITHER" -> "&8Pulso da Decadência: enfraquece monstros";
            default -> "&7Habilidade especial";
        };
    }

    private void buyPet(Player player, String type) {
        if (!List.of(SHOP_PETS).contains(type)) return;
        if (unlockedTypes(player).contains(type)) { setPetType(player, type); return; }
        double price=petPrice(type);
        EconomyMarketKits economy=plugin.getEconomyMarketKits();
        if (economy==null || economy.balance(player.getUniqueId()) < price) {
            player.sendMessage(prefix()+color("&cSaldo insuficiente. Você precisa de &e"+String.format(java.util.Locale.US,"%,.0f",price)+" moedas&c."));
            return;
        }
        boolean paid=economy.withdrawBalance(player.getUniqueId(), price);
        if (!paid) {
            player.sendMessage(prefix()+color("&cNão foi possível concluir a compra. Confira seu saldo."));
            return;
        }
        unlockType(player,type);
        save();
        player.sendMessage(prefix()+color("&aPet desbloqueado: &f"+type+"&a!"));
        setPetType(player,type);
    }

    private void setPetType(Player player, String type) {
        type=type.toUpperCase(java.util.Locale.ROOT);
        if (!isKnownForm(type)) { player.sendMessage(prefix()+color("&cTipo de pet inválido.")); return; }
        boolean allowed=isOwner(player)
            || unlockedTypes(player).contains(type)
            || (type.equals("WITHER") && isVip(player))
            ;
        if (!allowed) {
            player.sendMessage(prefix()+color("&cVocê ainda não desbloqueou essa espécie. Compre na loja de pets."));
            return;
        }
        Mob old=getPet(player);
        Location location=old!=null?old.getLocation().clone():player.getLocation().clone().add(1,0,0);
        if (old!=null) {
            removeModel(old);
            old.remove();
            active.remove(player.getUniqueId());
            data.set(path(player,"entity"),null);
        }
        data.set(path(player,"pet-type"),type);
        save();
        spawnPetAt(player,location);
    }

    private void openOwnerForms(Player player) {
        if (!isOwner(player)) { player.sendMessage(prefix()+color("&cMenu exclusivo do dono.")); return; }
        Inventory inv=Bukkit.createInventory(null,54,PET_FORMS);
        inv.setItem(4,icon(Material.NETHER_STAR,"&d&lFORMAS DO DONO",
            List.of("&7Escolha qualquer espécie listada", "&7Você mantém TODAS as habilidades extras",
                "&7Com Wither Boss preservado e sem sistema de escala"),"HEADER"));
        Material[] icons={Material.ZOMBIE_HEAD,Material.SKELETON_SKULL,Material.CREEPER_HEAD,Material.SPIDER_EYE,
            Material.BLAZE_ROD,Material.ENDER_PEARL,Material.IRON_BLOCK,Material.CAT_SPAWN_EGG,Material.PORKCHOP,
            Material.BEEF,Material.ALLAY_SPAWN_EGG,Material.TROPICAL_FISH,Material.TURTLE_HELMET,Material.SNOWBALL,
            Material.BAMBOO,Material.SLIME_BALL,Material.MAGMA_CREAM,Material.PHANTOM_MEMBRANE,
            Material.ROTTEN_FLESH,Material.WITHER_SKELETON_SKULL};
        int[] slots={10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34};
        for(int i=0;i<OWNER_FORMS.length;i++){
            String type=OWNER_FORMS[i];
            inv.setItem(slots[i],icon(icons[i],"&d"+type.replace('_',' '),
                List.of("&7Forma visual do companheiro","&aTodas as habilidades extras continuam ativas"),
                "FORM:"+type));
        }
        inv.setItem(49,icon(Material.ARROW,"&eVoltar",List.of(),"BACK"));
        frame(inv);
        player.openInventory(inv);
    }

    private void registerPet(Player owner, Mob pet) {
        // A IA nativa precisa ficar ativa: ela permite pathfinding, seguir e atacar monstros.
        pet.setAI(true);
        pet.setAware(true);
        pet.setInvulnerable(false);
        pet.setPersistent(true);
        pet.setInvisible(false);
        pet.removePotionEffect(PotionEffectType.INVISIBILITY);
        pet.setRemoveWhenFarAway(false);
        pet.setCanPickupItems(false);
        pet.setCollidable(false);
        if (pet instanceof Cat cat) { cat.setTamed(true); cat.setOwner(owner); cat.setSitting(false); }
        if (pet.getType()==EntityType.AXOLOTL) {
            pet.setAI(false);pet.setAware(false);pet.setGravity(false);
            pet.setRemainingAir(pet.getMaximumAir());
        }
        pet.setCustomNameVisible(true);
        pet.getPersistentDataContainer().set(petKey, PersistentDataType.STRING, "theworld-pet-v1");
        pet.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        if (!data.contains(path(owner, "pet-type"))) data.set(path(owner, "pet-type"), pet.getType().name());
        updateName(owner, pet);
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
        // O modelo humano do BetterModel distorce o Axolote no cliente Bedrock.
        // Para essa espécie, mantenha o mob vanilla e o capacete aquático.
        if (entity != null && entity.getType() == EntityType.AXOLOTL) {
            removeModel(entity);
            return;
        }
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
        if (entity instanceof Mob pet) clearPetOutline(pet);
        if (modelHook == null || modelRemoveMethod == null || entity == null) return;
        try { modelRemoveMethod.invoke(modelHook, entity); }
        catch (ReflectiveOperationException ex) {
            plugin.getLogger().fine("Remoção do modelo BetterModel falhou: " + ex.getMessage());
        }
    }

    private Mob getPet(Player owner) {
        if (!hasPetEntitlement(owner)) {
            Mob cached = active.remove(owner.getUniqueId());
            if (cached != null && cached.isValid() && isPet(cached)) {
                removeModel(cached);
                cached.remove();
            }
            String oldId = data.getString(path(owner, "entity"), "");
            if (!oldId.isBlank()) {
                try {
                    Entity old = Bukkit.getEntity(UUID.fromString(oldId));
                    if (old instanceof Mob mob && isPet(mob)
                        && owner.getUniqueId().toString().equals(ownerId(mob))) {
                        removeModel(mob);
                        mob.remove();
                    }
                } catch (IllegalArgumentException ignored) { }
            }
            data.set(path(owner, "entity"), null);
            save();
            return null;
        }
        Mob current = active.get(owner.getUniqueId());
        String storedType = data.getString(path(owner, "pet-type"), "");
        if (isRetiredForm(storedType) || (current!=null && isRetiredForm(current.getType().name()))) {
            Location at=current!=null&&current.isValid()?current.getLocation().clone():owner.getLocation().clone().add(1,0,0);
            if(current!=null&&current.isValid()){removeModel(current);current.remove();}
            active.remove(owner.getUniqueId());
            String raw=data.getString(path(owner,"entity"),"");
            if(!raw.isBlank())try{
                Entity legacy=Bukkit.getEntity(UUID.fromString(raw));
                if(legacy instanceof Mob mob && mob.isValid() && isOwnedPet(mob)){removeModel(mob);mob.remove();}
            }catch(IllegalArgumentException ignored){}
            data.set(path(owner,"entity"),null);
            data.set(path(owner,"pet-type"),"IRON_GOLEM");
            unlockType(owner,"IRON_GOLEM");
            save();
            spawnPetAt(owner,at);
            return active.get(owner.getUniqueId());
        }
        if (current != null && current.isValid()) return current;
        String raw = data.getString(path(owner, "entity"), "");
        if (!raw.isBlank()) {
            try {
                Entity entity = Bukkit.getEntity(UUID.fromString(raw));
                if (entity instanceof Mob mob && mob.isValid() && isPet(mob)) {
                    active.put(owner.getUniqueId(), mob);
                    registerPet(owner, mob);
                    applyGear(owner, mob);
                    return mob;
                }
            } catch (IllegalArgumentException ignored) { }
        }
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Mob mob) || !isPet(mob)) continue;
                if (owner.getUniqueId().toString().equals(ownerId(mob))) {
                    active.put(owner.getUniqueId(), mob);
                    data.set(path(owner, "entity"), mob.getUniqueId().toString());
                    registerPet(owner, mob);
                    applyGear(owner, mob);
                    save();
                    return mob;
                }
            }
        }
        return null;
    }

    private boolean isPet(Entity entity) {
        return entity.getPersistentDataContainer().has(petKey, PersistentDataType.STRING);
    }

    // Usa também a chave do dono: skins/modelos que trocam a entidade visual
    // continuam protegidos mesmo se algum plugin alterar a marca visual do pet.
    private boolean isOwnedPet(Entity entity) {
        return entity != null && (isPet(entity)
            || entity.getPersistentDataContainer().has(ownerKey, PersistentDataType.STRING));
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
        Mob pet = getPet(owner);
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
        Mob pet = getPet(player);
        if (pet != null) {
            removeModel(pet);
            attachModel(player, pet);
            updateName(player, pet);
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
        Mob pet = getPet(player);
        if (pet != null) updateName(player, pet);
        player.sendMessage(prefix() + color("&aNome do companheiro atualizado."));
    }

    private String name(Player owner) { return data.getString(path(owner, "name"), "Companheiro"); }
    private String mode(Player owner) { return data.getString(path(owner, "mode"), "FOLLOW"); }
    private double energy(Player owner) { return data.getDouble(path(owner, "energy"), 100.0); }
    /** Define o nível do pet para testes administrativos e concede os pontos dos marcos alcançados. */
    public boolean setPetLevelForTesting(Player target,int requestedLevel) {
        if(target==null||!target.isOnline()||requestedLevel<1||requestedLevel>100)return false;
        int old=level(target);
        int oldMilestones=old/5;
        int newMilestones=requestedLevel/5;
        data.set(path(target,"level"),requestedLevel);
        data.set(path(target,"xp"),0L);
        if(newMilestones>oldMilestones)
            data.set(path(target,"points"),points(target)+(newMilestones-oldMilestones));
        save();
        Mob pet=getPet(target);
        if(pet!=null)updateName(target,pet);
        target.sendMessage(prefix()+color("&aNível do pet definido para &e"+requestedLevel+"&a. Pontos disponíveis: &e"+points(target)));
        return true;
    }

    private int level(Player owner) { return data.getInt(path(owner, "level"), 1); }
    private long xp(Player owner) { return data.getLong(path(owner, "xp"), 0); }
    private int points(Player owner) { return data.getInt(path(owner, "points"), 0); }
    private int upgrade(Player owner, String key) { return data.getInt(path(owner, "upgrades." + key), 0); }
    private String path(Player owner, String key) { return "players." + owner.getUniqueId() + "." + key; }

    private void openMain(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, MAIN);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&l" + name(player),
            List.of("&7Nível: &f" + level(player), "&7Energia: &e" + (int)energy(player) + "%",
                "&7Modo: &b" + mode(player), "&7Pontos: &e" + points(player)), "HEADER"));
        inv.setItem(10, icon(Material.COMPASS, "&aOrdens",List.of("&7Seguir, ficar, sentar e proteger"),"ACTIONS"));
        inv.setItem(12, icon(Material.IRON_CHESTPLATE, "&eEquipamentos",List.of("&7Armas, ferramentas e armaduras"),"EQUIP"));
        inv.setItem(14, icon(Material.EXPERIENCE_BOTTLE, "&bHabilidades",List.of("&7Poderes e evolução do companheiro"),"UPGRADES"));
        inv.setItem(16, icon(Material.CHEST, "&dSkins e poderes",List.of("&7Mais skins desbloqueadas = mais habilidades"),"SKINS_MENU"));
        inv.setItem(20, icon(Material.FIREWORK_STAR, "&dPersonalizar",List.of("&7Aura, cores, nome e brilho"),"COSMETICS"));
        inv.setItem(22, icon(Material.ENCHANTED_BOOK, "&dEncantar itens",List.of("&7Aplique livros encantados no equipamento"),"PET_ENCHANT"));
        if (isOwner(player)) inv.setItem(24, icon(Material.NETHER_STAR, "&dFormas especiais",
            List.of("&7Todas as habilidades extras do catálogo"),"OWNER_FORMS"));
        inv.setItem(31, icon(Material.HEART_OF_THE_SEA, "&cStatus",
            List.of("&7Confiança: &f" + (100 - data.getInt(path(player, "anger"), 0)) + "%",
                "&7Energia: &e" + (int)energy(player) + "%","&7Modo: &b"+mode(player)), "STATUS"));
        inv.setItem(40, icon(Material.LEAD, "&cGuardar companheiro", List.of("&7Recolher e guardar seu pet"), "RECALL"));
        inv.setItem(49, icon(Material.BARRIER, "&cFechar", List.of(), "CLOSE"));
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

        inv.setItem(22, icon(Material.OAK_PLANKS, "&aConstruir abrigo", List.of("&7Gasta tábuas do seu inventário"), "BUILD"));
        inv.setItem(31, icon(Material.ELYTRA, "&dExplorar dimensão atual", List.of("&7Acompanha você durante o RTP",
            "&7Não entra em portais por conta própria"), "MODE:EXPLORE"));
        inv.setItem(40, icon(Material.ARROW, "&eVoltar", List.of(), "BACK"));
        frame(inv);
        player.openInventory(inv);
    }

    private void openResourceMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, PET_RESOURCES);
        inv.setItem(4, icon(Material.COMPASS, "&b&lESCOLHA O RECURSO", List.of("&7O pet vai procurar o bloco selecionado"), "HEADER"));
        String[][] choices = {
            {"IRON_ORE","MINING","Minério de ferro"},{"DEEPSLATE_IRON_ORE","MINING","Ferro de ardósia"},
            {"GOLD_ORE","MINING","Minério de ouro"},{"DIAMOND_ORE","MINING","Diamante"},
            {"COAL_ORE","MINING","Carvão"},{"REDSTONE_ORE","MINING","Redstone"},
            {"LAPIS_ORE","MINING","Lápis-lazúli"},{"COPPER_ORE","MINING","Cobre"},
            {"STONE","MINING","Pedra"},{"COBBLESTONE","MINING","Pedregulho"},
            {"DEEPSLATE","MINING","Ardósia"},{"OAK_LOG","WOOD","Carvalho"},
            {"SPRUCE_LOG","WOOD","Pinheiro"},{"BIRCH_LOG","WOOD","Bétula"},
            {"JUNGLE_LOG","WOOD","Selva"},{"ACACIA_LOG","WOOD","Acácia"},
            {"DARK_OAK_LOG","WOOD","Carvalho escuro"},{"MANGROVE_LOG","WOOD","Mangue"},
            {"CHERRY_LOG","WOOD","Cerejeira"},{"PALE_OAK_LOG","WOOD","Carvalho pálido"},
            {"CRIMSON_STEM","WOOD","Caule carmesim"},
            {"WARPED_STEM","WOOD","Caule distorcido"},{"BAMBOO_BLOCK","WOOD","Bambu"}
        };
        int slot=9;
        for(String[] choice:choices){
            Material material=Material.matchMaterial(choice[0]);
            if(material!=null)inv.setItem(slot++,icon(material,"&e"+choice[2],List.of("&7Buscar esse recurso","&eClique para selecionar"),"RESOURCE:"+choice[1]+":"+choice[0]));
        }
        inv.setItem(slot++,icon(Material.BEEF,"&6Vaca / carne bovina",List.of("&7Caça vacas e coleta os drops"),"RESOURCE:HUNT:COW"));
        inv.setItem(slot++,icon(Material.PORKCHOP,"&6Porco / carne suína",List.of("&7Caça porcos e coleta os drops"),"RESOURCE:HUNT:PIG"));
        inv.setItem(slot++,icon(Material.CHICKEN,"&6Frango",List.of("&7Caça galinhas e coleta os drops"),"RESOURCE:HUNT:CHICKEN"));
        inv.setItem(slot++,icon(Material.MUTTON,"&6Ovelha",List.of("&7Caça ovelhas e coleta os drops"),"RESOURCE:HUNT:SHEEP"));
        inv.setItem(slot++,icon(Material.ROTTEN_FLESH,"&cZumbi",List.of("&7Caça zumbis e coleta os drops"),"RESOURCE:HUNT:ZOMBIE"));
        inv.setItem(slot++,icon(Material.BONE,"&fEsqueleto",List.of("&7Caça esqueletos e coleta os drops"),"RESOURCE:HUNT:SKELETON"));
        inv.setItem(49,icon(Material.ARROW,"&eVoltar",List.of(),"BACK_ACTIONS"));
        inv.setItem(53,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));
        frame(inv);player.openInventory(inv);
    }

    private void openPetQuantity(Player player) {
        Inventory inv=Bukkit.createInventory(null,45,PET_QUANTITY);
        String target=data.getString(path(player,"pending-work-target"),"IRON_ORE");
        inv.setItem(4,icon(Material.COMPASS,"&e&lMETA DA EXPEDIÇÃO",
            List.of("&7Recurso: &f"+target,"&7O pet para quando atingir a meta","&7TODOS = preencher a mochila do pet"),"HEADER"));
        int[] amounts={16,64,256,512,1024,-1};int[] slots={10,12,14,16,31,33};
        for(int i=0;i<amounts.length;i++){
            int amount=amounts[i];String label=amount<0?"Mochila cheia":amount+" unidades";
            inv.setItem(slots[i],icon(amount<0?Material.CHEST:Material.CHEST_MINECART,
                amount<0?"&dTODOS (limite da mochila)":"&a"+label,
                List.of("&7Quantidade desejada: &f"+(amount<0?"capacidade total":amount),"&eClique para iniciar a expedição"),
                "AMOUNT:"+amount+":START"));
        }
        inv.setItem(40,icon(Material.ARROW,"&eVoltar",List.of(),"BACK_RESOURCES"));
        inv.setItem(44,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));
        frame(inv);player.openInventory(inv);
    }

    private void openEquipment(Player player) {
        Inventory inv=Bukkit.createInventory(null,54,EQUIP);
        List<ItemStack> bag=petBag(player);
        for(int i=0;i<Math.min(45,bag.size());i++)inv.setItem(i,bag.get(i).clone());
        inv.setItem(49,icon(Material.BOOK,"&aInventário livre do pet",List.of("&7Vários itens ao mesmo tempo","&7Ferramentas escolhidas conforme a tarefa"),"INFO"));
        inv.setItem(53,icon(Material.BARRIER,"&cSalvar e fechar",List.of(),"CLOSE"));
        player.openInventory(inv);
    }

    private List<ItemStack> petBag(Player player) {
        String bagPath=path(player,"gear.bag");
        List<?> stored=data.getList(bagPath);
        if(stored!=null){List<ItemStack> result=new ArrayList<>();for(Object value:stored)if(value instanceof ItemStack item&&!item.getType().isAir())result.add(item.clone());return result;}
        List<ItemStack> migrated=new ArrayList<>();
        for(String slot:GEAR){ItemStack item=data.getItemStack(path(player,"gear."+slot));if(item!=null&&!item.getType().isAir())migrated.add(item.clone());data.set(path(player,"gear."+slot),null);}
        data.set(bagPath,migrated);save();return migrated;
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
        Inventory inv = Bukkit.createInventory(null, 54, COSMETICS);
        String selectedAura = data.getString(path(player, "aura"), "NONE");
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&lVISUAL DO COMPANHEIRO",
            List.of("&7Personalize aparência, nome e efeitos", "&7As escolhas ficam salvas na sua conta"), "HEADER"));
        String[] auraIds = {"PURPLE","GOLD","BLUE","GREEN","RED","WHITE","SOUL","CYAN","ORANGE","PINK","NONE"};
        Material[] auraItems = {Material.AMETHYST_SHARD,Material.GOLD_INGOT,Material.PRISMARINE_CRYSTALS,
            Material.EMERALD,Material.REDSTONE,Material.QUARTZ,Material.SOUL_LANTERN,Material.LIGHT_BLUE_DYE,
            Material.ORANGE_DYE,Material.PINK_DYE,Material.BARRIER};
        String[] auraNames = {"&5Aura violeta","&6Aura dourada","&bAura azul","&aAura verde",
            "&cAura vermelha","&fAura branca","&8Aura das almas","&3Aura ciano","&6Aura flamejante",
            "&dAura rosa","&7Sem aura"};
        int[] auraSlots = {10,11,12,13,14,15,16,17,19,20,21};
        for (int i = 0; i < auraIds.length; i++) {
            String id = auraIds[i];
            inv.setItem(auraSlots[i], icon(auraItems[i], auraNames[i],
                List.of("&7Efeito de partículas ao redor do pet",
                    id.equals(selectedAura) ? "&aSelecionada" : "&eClique para selecionar"),
                "AURA:" + id));
        }
        inv.setItem(28, icon(Material.NAME_TAG, "&e&lCOR DO NOME",
            List.of("&7Escolha a cor exibida acima do pet"), "HEADER"));
        String[] colorIds = {"WHITE","AQUA","DARK_AQUA","BLUE","GOLD","RED","GREEN","LIGHT_PURPLE","DARK_PURPLE","YELLOW","GRAY"};
        String[] colorNames = {"&fBranco","&bCiano","&3Turquesa","&9Azul","&6Dourado","&cVermelho",
            "&aVerde","&dRosa","&5Roxo","&eAmarelo","&7Cinza"};
        Material[] colorItems = {Material.WHITE_DYE,Material.LIGHT_BLUE_DYE,Material.CYAN_DYE,Material.BLUE_DYE,
            Material.ORANGE_DYE,Material.RED_DYE,Material.LIME_DYE,Material.PINK_DYE,Material.PURPLE_DYE,
            Material.YELLOW_DYE,Material.GRAY_DYE};
        int[] colorSlots = {29,30,31,32,33,34,35,36,37,38,39};
        String selectedColor = data.getString(path(player, "name-color"), "WHITE");
        for (int i = 0; i < colorIds.length; i++) {
            String id = colorIds[i];
            inv.setItem(colorSlots[i], icon(colorItems[i], colorNames[i],
                List.of(id.equals(selectedColor) ? "&aCor selecionada" : "&eClique para usar esta cor"),
                "NAMECOLOR:" + id));
        }
        inv.setItem(40, icon(Material.GLOWSTONE_DUST, "&eBrilho do companheiro",
            List.of(data.getBoolean(path(player, "glowing"), false) ? "&aAtivado" : "&7Desativado",
                "&7Alterna o contorno brilhante"), "TOGGLE_GLOW"));
        inv.setItem(42, icon(Material.GLOW_INK_SAC, "&bCores do contorno",
            List.of("&7Escolha entre 16 cores", "&eClique para personalizar"), "OUTLINES_MENU"));
        inv.setItem(41, icon(Material.NAME_TAG, "&bMostrar nome acima do pet",
            List.of(data.getBoolean(path(player, "name-visible"), true) ? "&aVisível" : "&7Oculto"),
            "TOGGLE_NAMETAG"));
        inv.setItem(49, icon(Material.WRITABLE_BOOK, "&eRenomear companheiro",
            List.of("&7Use: &f/pet nome <nome>", "&7Máximo de 20 caracteres"), "RENAME"));
        inv.setItem(50, icon(Material.PLAYER_HEAD, "&dSkin personalizada",
            List.of("&7Use: &f/pet skin <nick>"), "SKIN_COMMAND"));
        inv.setItem(51, icon(Material.NETHER_STAR, "&dSkins e habilidades",
            List.of("&7Abrir catálogo de espécies e habilidades"), "SKINS_MENU"));
        inv.setItem(53, icon(Material.ARROW, "&eVoltar", List.of(), "BACK"));
        frame(inv);
        player.openInventory(inv);
    }

    private void openOutlineMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, OUTLINES_TITLE);
        String selected = data.getString(path(player, "outline-color"), "AQUA");
        inv.setItem(4, icon(Material.GLOW_INK_SAC, "&b&lCONTORNO DO COMPANHEIRO",
            List.of("&7Escolha a cor do brilho externo", "&7A seleção fica salva por jogador"), "HEADER"));
        String[] ids = {"WHITE","AQUA","DARK_AQUA","BLUE","DARK_BLUE","DARK_PURPLE","LIGHT_PURPLE","GOLD",
            "YELLOW","GREEN","DARK_GREEN","RED","DARK_RED","GRAY","DARK_GRAY","BLACK"};
        String[] names = {"Branco","Ciano","Turquesa escuro","Azul","Azul escuro","Roxo escuro","Rosa","Dourado",
            "Amarelo","Verde","Verde escuro","Vermelho","Vermelho escuro","Cinza","Cinza escuro","Preto"};
        Material[] icons = {Material.WHITE_DYE,Material.LIGHT_BLUE_DYE,Material.CYAN_DYE,Material.BLUE_DYE,
            Material.LAPIS_LAZULI,Material.PURPLE_DYE,Material.MAGENTA_DYE,Material.ORANGE_DYE,
            Material.YELLOW_DYE,Material.LIME_DYE,Material.GREEN_DYE,Material.RED_DYE,Material.BROWN_DYE,
            Material.LIGHT_GRAY_DYE,Material.GRAY_DYE,Material.BLACK_DYE};
        int[] slots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29};
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            inv.setItem(slots[i], icon(icons[i], "&f" + names[i],
                List.of(id.equals(selected) ? "&aContorno selecionado" : "&eClique para selecionar"),
                "OUTLINE:" + id));
        }
        inv.setItem(31, icon(Material.BARRIER, "&7Sem contorno",
            List.of("NONE".equals(selected) ? "&aSelecionado" : "&eDesativar o contorno"),
            "OUTLINE:NONE"));
        inv.setItem(49, icon(Material.ARROW, "&eVoltar", List.of(), "BACK"));
        frame(inv);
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
        Mob pet = findPetInSight(player);
        if (pet == null || !player.isSneaking()) return;
        if (isOwner(player)) openOwnerForms(player);
        else openCosmetics(player);
    }

    private Mob findPetInSight(Player player) {
        Vector direction = player.getEyeLocation().getDirection().normalize();
        Mob bestPet = null;
        double best = Double.MAX_VALUE;
        for (Entity entity : player.getNearbyEntities(6, 6, 6)) {
            if (!(entity instanceof Mob pet) || !isPet(pet)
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
        if (!title.equals(MAIN) && !title.equals(ACTIONS) && !title.equals(EQUIP) && !title.equals(PET_RESOURCES) && !title.equals(PET_QUANTITY)
            && !title.equals(UPGRADES) && !title.equals(COSMETICS) && !title.equals(OUTLINES_TITLE)
            && !title.equals(PET_STORE) && !title.equals(PET_SKINS) && !title.equals(PET_FORMS) && !title.equals(PET_ENCHANT)) return;
        int raw=event.getRawSlot();
        if (title.equals(EQUIP)) {
            Inventory top=event.getView().getTopInventory();
            if(raw==53){event.setCancelled(true);saveGear(player,top);player.closeInventory();return;}
            if(raw==49){event.setCancelled(true);player.sendMessage(prefix()+color("&aO pet pode carregar vários itens e escolhe as ferramentas conforme a tarefa."));return;}
            if(raw>=0&&raw<45){event.setCancelled(false);Bukkit.getScheduler().runTaskLater(plugin,()->{if(player.isOnline())saveGear(player,top);},1L);return;}
            if(raw>=top.getSize()){event.setCancelled(false);Bukkit.getScheduler().runTaskLater(plugin,()->{if(player.isOnline())saveGear(player,top);},1L);return;}
            event.setCancelled(true);return;
        }
        event.setCancelled(true);
        if (isAngry(player)) {
            boolean skinMenu = title.equals(PET_SKINS) || title.equals(PET_STORE) || title.equals(OUTLINES_TITLE);
            ItemStack angryClick = event.getCurrentItem();
            String angryAction = angryClick != null && angryClick.hasItemMeta() && angryClick.getItemMeta().getLore() != null
                ? angryClick.getItemMeta().getLore().stream().filter(line -> line.startsWith(HIDDEN))
                    .map(line -> line.substring(HIDDEN.length())).findFirst().orElse("") : "";
            boolean menuNavigation = title.equals(MAIN) && (angryAction.equals("CLOSE")
                || angryAction.equals("STORE") || angryAction.equals("SKINS_MENU")
                || angryAction.equals("COSMETICS"));
            boolean skinAction = skinMenu && (angryAction.startsWith("USE:") || angryAction.startsWith("BUY:")
                || angryAction.startsWith("RANK:") || angryAction.startsWith("OUTLINE:") || angryAction.equals("BACK"));
            if (!menuNavigation && !skinAction) {
                player.sendMessage(prefix() + color("&cEle está bravo: o menu está disponível, mas não aceita ordens até se acalmar."));
                return;
            }
        }
        if (title.equals(PET_ENCHANT)) { petEnchantClick(player, event, raw); return; }
        if (raw < 0 || raw >= event.getView().getTopInventory().getSize()) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
        String action = clicked.getItemMeta().getLore().stream()
            .filter(line -> line.startsWith(HIDDEN)).map(line -> line.substring(HIDDEN.length()))
            .findFirst().orElse("");

        if (title.equals(PET_RESOURCES)) {
            event.setCancelled(true);
            if(raw<0||raw>=event.getView().getTopInventory().getSize())return;
            if(action.equals("BACK_ACTIONS")){openActions(player);return;}
            if(action.startsWith("RESOURCE:")){
                String[] parts=action.substring(9).split(":",2);
                if(parts.length==2){data.set(path(player,"pending-work-mode"),parts[0]);data.set(path(player,"pending-work-target"),parts[1]);openPetQuantity(player);}
                return;
            }
            if(action.equals("CLOSE"))player.closeInventory();
            return;
        }
        if (title.equals(PET_QUANTITY)) {
            event.setCancelled(true);
            if(raw<0||raw>=event.getView().getTopInventory().getSize())return;
            if(action.startsWith("AMOUNT:")){
                String[] parts=action.substring(7).split(":",2);
                if(parts.length==2){
                    String mode=data.getString(path(player,"pending-work-mode"),"MINING");
                    String target=data.getString(path(player,"pending-work-target"),"IRON_ORE");
                    int amount=Integer.parseInt(parts[0]);
                    data.set(path(player,"work-target"),target);data.set(path(player,"work-amount"),amount);
                    data.set(path(player,"work-collected"),0);data.set(path(player,"mode"),mode);
                    workTargets.remove(player.getUniqueId());caveTargets.remove(player.getUniqueId());
                    workScanAt.put(player.getUniqueId(),0L);caveScanAt.put(player.getUniqueId(),0L);
                    save();player.closeInventory();
                    player.sendMessage(prefix()+color("&aExpedição iniciada! &7Meta: &e"+(amount<0?"mochila cheia":amount+" unidades")+" &7de &f"+target+"&7."));
                }
                return;
            }
            if(action.equals("BACK_RESOURCES")){openResourceMenu(player);return;}
            if(action.equals("CLOSE"))player.closeInventory();
            return;
        }

        if (title.equals(PET_STORE) || title.equals(PET_SKINS)) {
            if (action.equals("BACK")) { player.closeInventory(); return; }
            if (action.startsWith("BUY:")) { buyPet(player, action.substring(4)); if (getPet(player) != null) openMain(player); else openPetStore(player); return; }
            if (action.startsWith("USE:")) { setPetType(player, action.substring(4)); return; }
            if (action.startsWith("RANK:")) {
                String premium=action.substring(5);
                if (premium.equals("WITHER") && isVip(player)) setPetType(player,"WITHER");
                else player.sendMessage(prefix()+color("&cEsse pet exige o rank indicado."));
                return;
            }
            return;
        }
        if (title.equals(PET_FORMS)) {
            if (action.equals("BACK")) { openMain(player); return; }
            if (action.startsWith("FORM:") && isOwner(player)) { setPetType(player, action.substring(5)); return; }
            return;
        }
        if (title.equals(OUTLINES_TITLE)) {
            if (action.startsWith("OUTLINE:")) {
                data.set(path(player, "outline-color"), action.substring(8));
                save();
                Mob pet = getPet(player);
                if (pet != null) updateName(player, pet);
                openOutlineMenu(player);
                return;
            }
            if (action.equals("BACK")) { openCosmetics(player); return; }
        }
        if (title.equals(EQUIP)) { equipmentClick(player, event, raw, action); return; }
        if (action.equals("CLOSE")) { player.closeInventory(); return; }
        if (action.equals("BACK")) { openMain(player); return; }
        if (action.equals("ACTIONS")) { openActions(player); return; }
        if (action.equals("RESOURCES")) { player.sendMessage(prefix() + color("&cAs expedições de coleta foram desativadas.")); return; }
        if (action.equals("EQUIP")) { openEquipment(player); return; }
        if (action.equals("UPGRADES")) { openUpgrades(player); return; }
        if (action.equals("COSMETICS")) { openCosmetics(player); return; }
        if (action.equals("OUTLINES_MENU")) { openOutlineMenu(player); return; }
        if (action.equals("STORE") || action.equals("SKINS_MENU")) { openPetSkins(player); return; }
        if (action.equals("OWNER_FORMS")) { openOwnerForms(player); return; }
        if (action.equals("RECALL")) { recall(player); player.closeInventory(); return; }
        if (action.equals("BUILD")) { player.closeInventory(); buildShelter(player); return; }
        if (action.equals("HOME_GUARD")) { setHomeGuard(player); openActions(player); return; }
        if (action.startsWith("MODE:")) { setMode(player, action.substring(5)); openActions(player); return; }
        if (action.startsWith("UP:")) { buyUpgrade(player, action.substring(3)); openUpgrades(player); return; }
        if (action.startsWith("AURA:")) {
            data.set(path(player, "aura"), action.substring(5));
            save();
            Mob pet = getPet(player);
            if (pet != null) updateName(player, pet);
            player.sendMessage(prefix() + color("&aAura do companheiro atualizada."));
            openCosmetics(player);
            return;
        }
        if (action.startsWith("NAMECOLOR:")) {
            data.set(path(player, "name-color"), action.substring(10));
            save();
            Mob pet = getPet(player);
            if (pet != null) updateName(player, pet);
            openCosmetics(player);
            return;
        }
        if (action.equals("TOGGLE_GLOW")) {
            data.set(path(player, "glowing"), !data.getBoolean(path(player, "glowing"), false));
            save();
            Mob pet = getPet(player);
            if (pet != null) updateName(player, pet);
            openCosmetics(player);
            return;
        }
        if (action.equals("TOGGLE_NAMETAG")) {
            data.set(path(player, "name-visible"), !data.getBoolean(path(player, "name-visible"), true));
            save();
            Mob pet = getPet(player);
            if (pet != null) updateName(player, pet);
            openCosmetics(player);
            return;
        }
        if (action.equals("SKIN_COMMAND")) {
            player.sendMessage(prefix() + color("&ePara trocar a aparência: &f/pet skin <nick Minecraft>"));
            player.closeInventory();
            return;
        }
        if (action.equals("PET_ENCHANT")) { openPetEnchant(player); }
    }

    private void openPetEnchant(Player player) {
        Inventory inv=Bukkit.createInventory(null,27,PET_ENCHANT);
        inv.setItem(11,new ItemStack(Material.AIR));
        inv.setItem(15,new ItemStack(Material.AIR));
        inv.setItem(13,icon(Material.ANVIL,"&aResultado",List.of("&7Coloque o item e o livro encantado"),"OUTPUT"));
        inv.setItem(22,icon(Material.ENCHANTED_BOOK,"&dAplicar encantamentos",List.of("&7Consome um livro encantado","&7O item recebe os encantamentos compatíveis"),"APPLY_PET_ENCHANT"));
        inv.setItem(26,icon(Material.ARROW,"&eVoltar",List.of(),"BACK"));
        inv.setItem(4,icon(Material.BOOK,"&d&lENCANTAMENTO DO COMPANHEIRO",List.of("&7Slot esquerdo: item","&7Slot direito: livro encantado"),"HEADER"));
        player.openInventory(inv);
    }

    private void petEnchantClick(Player player, InventoryClickEvent event, int raw) {
        Inventory inv=event.getView().getTopInventory();
        if(raw>=inv.getSize() && raw<event.getView().getTopInventory().getSize()+36){
            ItemStack clicked=event.getCurrentItem();
            if(clicked==null||clicked.getType().isAir())return;
            int target=clicked.getType()==Material.ENCHANTED_BOOK?15:11;
            ItemStack old=inv.getItem(target);
            inv.setItem(target,clicked.clone());event.getClickedInventory().setItem(event.getSlot(),null);
            if(old!=null&&!old.getType().isAir())give(player,old);
            updatePetEnchantOutput(inv);return;
        }
        if(raw==26){openMain(player);return;}
        if(raw==11||raw==15){
            ItemStack cursor=event.getCursor(),current=inv.getItem(raw);
            if(cursor!=null&&!cursor.getType().isAir()){
                if(raw==15&&cursor.getType()!=Material.ENCHANTED_BOOK){player.sendMessage(prefix()+color("&cAqui só entra um livro encantado."));return;}
                if(raw==11&&cursor.getType()==Material.ENCHANTED_BOOK){player.sendMessage(prefix()+color("&cColoque o item no primeiro espaço."));return;}
            }
            inv.setItem(raw,cursor==null||cursor.getType().isAir()?new ItemStack(Material.AIR):cursor.clone());
            player.setItemOnCursor(current==null?new ItemStack(Material.AIR):current.clone());
            updatePetEnchantOutput(inv);
            return;
        }
        if(raw==22){
            ItemStack target=inv.getItem(11),book=inv.getItem(15);
            if(target==null||target.getType().isAir()||book==null||book.getType()!=Material.ENCHANTED_BOOK||!(book.getItemMeta() instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta meta)||meta.getStoredEnchants().isEmpty()){
                player.sendMessage(prefix()+color("&cColoque um item e um livro encantado válido."));return;
            }
            ItemStack result=target.clone();int applied=0;
            for(Map.Entry<Enchantment,Integer> entry:meta.getStoredEnchants().entrySet()){
                if(entry.getKey().canEnchantItem(result)){result.addUnsafeEnchantment(entry.getKey(),entry.getValue());applied++;}
            }
            if(applied==0){player.sendMessage(prefix()+color("&cNenhum encantamento desse livro combina com o item."));return;}
            int gearIndex=gearSlot(result.getType());
            String gearName=GEAR[gearIndex];
            ItemStack previous=data.getItemStack(path(player,"gear."+gearName));
            if(previous!=null&&!previous.getType().isAir())give(player,previous);
            data.set(path(player,"gear."+gearName),result);
            save();
            Mob pet=getPet(player);if(pet!=null)applyGear(player,pet);
            inv.setItem(11,new ItemStack(Material.AIR));
            if(book.getAmount()>1){book.setAmount(book.getAmount()-1);inv.setItem(15,book);}else inv.setItem(15,new ItemStack(Material.AIR));
            updatePetEnchantOutput(inv);player.sendMessage(prefix()+color("&aSeu pet encantou e equipou o item sem precisar de bigorna."));
        }
    }

    @EventHandler
    public void savePetGuiOnClose(InventoryCloseEvent event){
        if(!(event.getPlayer() instanceof Player player))return;
        if(EQUIP.equals(event.getView().getTitle()))saveGear(player,event.getInventory());
    }

    @EventHandler
    public void onPetGuiDrag(InventoryDragEvent event){
        if(!(event.getWhoClicked() instanceof Player player))return;
        String title=event.getView().getTitle();
        if(EQUIP.equals(title)){
            for(int raw:event.getRawSlots())if(raw>=45&&raw<54){event.setCancelled(true);return;}
            Inventory top=event.getView().getTopInventory();
            Bukkit.getScheduler().runTaskLater(plugin,()->{if(player.isOnline())saveGear(player,top);},1L);
        }else if(PET_ENCHANT.equals(title)){
            for(int raw:event.getRawSlots())if(raw<event.getView().getTopInventory().getSize()&&raw!=11&&raw!=15){event.setCancelled(true);return;}
            Inventory top=event.getView().getTopInventory();
            Bukkit.getScheduler().runTaskLater(plugin,()->{if(player.isOnline())updatePetEnchantOutput(top);},1L);
        }
    }

    @EventHandler
    public void returnPetEnchantInputs(InventoryCloseEvent event) {
        if (!PET_ENCHANT.equals(event.getView().getTitle()) || !(event.getPlayer() instanceof Player player)) return;
        Inventory inv=event.getInventory();
        for(int slot:new int[]{11,15}){
            ItemStack item=inv.getItem(slot);
            if(item!=null&&!item.getType().isAir())give(player,item.clone());
            inv.setItem(slot,new ItemStack(Material.AIR));
        }
    }

    private void updatePetEnchantOutput(Inventory inv) {
        ItemStack target=inv.getItem(11),book=inv.getItem(15);
        if(target!=null&&!target.getType().isAir()&&book!=null&&book.getType()==Material.ENCHANTED_BOOK&&book.getItemMeta() instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta meta&&!meta.getStoredEnchants().isEmpty()){
            inv.setItem(13,icon(Material.ENCHANTED_BOOK,"&aPronto para encantar",List.of("&7Clique em Aplicar encantamentos"),"OUTPUT"));
        } else inv.setItem(13,icon(Material.ANVIL,"&7Aguardando itens",List.of("&7Coloque um item e um livro encantado"),"OUTPUT"));
    }

    private void equipmentClick(Player player, InventoryClickEvent event, int raw, String action) {
        Inventory top = event.getView().getTopInventory();
        if (raw == 26 || action.equals("CLOSE")) { saveGear(player, top); player.closeInventory(); return; }
        if (raw < top.getSize() && indexOf(SLOTS, raw) >= 0) {
            ItemStack cursor=event.getCursor(); ItemStack old=top.getItem(raw); int idx=indexOf(SLOTS,raw);
            if(cursor!=null&&!cursor.getType().isAir()) {
                int target=gearSlot(cursor.getType());
                if(idx==0 || target==idx) { top.setItem(raw,cursor.clone()); event.setCursor(old==null?new ItemStack(Material.AIR):old.clone()); saveGear(player,top); }
                else player.sendMessage(prefix()+color("&cEsse item não combina com este espaço."));
            } else if(old!=null&&!old.getType().isAir()) { give(player,old); top.setItem(raw,new ItemStack(Material.AIR)); saveGear(player,top); }
            return;
        }
        if (raw == 22 || action.equals("INFO")) {
            player.sendMessage(prefix() + color("&aO pet mantém os encantamentos originais dos itens equipados."));
            return;
        }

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

    private void saveGear(Player player,Inventory inv){
        List<ItemStack> bag=new ArrayList<>();
        for(int i=0;i<45;i++){ItemStack item=inv.getItem(i);if(item!=null&&!item.getType().isAir())bag.add(item.clone());}
        data.set(path(player,"gear.bag"),bag);save();Mob pet=getPet(player);if(pet!=null)applyGear(player,pet);
    }
    private void refreshGear(Player player,Inventory inv){
        inv.clear();List<ItemStack> bag=petBag(player);for(int i=0;i<Math.min(45,bag.size());i++)inv.setItem(i,bag.get(i).clone());
    }
    private int countCollected(Player owner,String selected){
        int total=0;Material wanted=Material.matchMaterial(selected);
        for(ItemStack item:petBag(owner)){
            if(item==null||item.getType().isAir())continue;
            boolean match=wanted!=null?item.getType()==wanted
                :selected.equals("ORES")?item.getType().name().endsWith("_ORE")
                :selected.equals("WOOD")?(item.getType().name().endsWith("_LOG")||item.getType().name().endsWith("_STEM")):false;
            if(match)total+=item.getAmount();
        }
        return total;
    }

    private void storePetItem(Player owner, ItemStack incoming) {
        if(incoming==null||incoming.getType().isAir())return;
        List<ItemStack> bag=petBag(owner);
        ItemStack remaining=incoming.clone();
        for(ItemStack stored:bag){
            if(!stored.isSimilar(remaining)||stored.getAmount()>=stored.getMaxStackSize())continue;
            int move=Math.min(remaining.getAmount(),stored.getMaxStackSize()-stored.getAmount());
            stored.setAmount(stored.getAmount()+move);remaining.setAmount(remaining.getAmount()-move);
            if(remaining.getAmount()<=0)break;
        }
        while(remaining.getAmount()>0&&bag.size()<45){
            int move=Math.min(remaining.getAmount(),remaining.getMaxStackSize());
            ItemStack part=remaining.clone();part.setAmount(move);bag.add(part);
            remaining.setAmount(remaining.getAmount()-move);
        }
        data.set(path(owner,"gear.bag"),bag);save();
        if(remaining.getAmount()>0)give(owner,remaining);
    }

    private ItemStack findBagItem(Player owner,java.util.function.Predicate<Material> test){
        for(ItemStack item:petBag(owner))if(test.test(item.getType()))return item.clone();return null;
    }
    private void applyGear(Player owner,Mob pet){
        EntityEquipment equipment=pet.getEquipment();if(equipment==null)return;
        ItemStack main=null,helmet=null,chest=null,legs=null,boots=null;
        for(ItemStack item:petBag(owner)){String n=item.getType().name();
            if(helmet==null&&n.endsWith("_HELMET"))helmet=item;
            else if(chest==null&&(n.endsWith("_CHESTPLATE")||n.equals("ELYTRA")))chest=item;
            else if(legs==null&&n.endsWith("_LEGGINGS"))legs=item;
            else if(boots==null&&n.endsWith("_BOOTS"))boots=item;
            else if(main==null&&(n.endsWith("_SWORD")||n.endsWith("_PICKAXE")||n.endsWith("_AXE")||n.equals("MACE")))main=item;
        }
        if(pet.getType()==EntityType.AXOLOTL && helmet==null)helmet=aquaticHelmet();
        equipment.setItemInMainHand(main==null?new ItemStack(Material.AIR):main.clone());
        equipment.setHelmet(helmet==null?new ItemStack(Material.AIR):helmet.clone());
        equipment.setChestplate(chest==null?new ItemStack(Material.AIR):chest.clone());
        equipment.setLeggings(legs==null?new ItemStack(Material.AIR):legs.clone());
        equipment.setBoots(boots==null?new ItemStack(Material.AIR):boots.clone());
        equipment.setItemInMainHandDropChance(0);equipment.setHelmetDropChance(0);equipment.setChestplateDropChance(0);equipment.setLeggingsDropChance(0);equipment.setBootsDropChance(0);
        pet.setCanPickupItems(false);
    }

    private ItemStack aquaticHelmet() {
        ItemStack helmet=new ItemStack(Material.TURTLE_HELMET);
        ItemMeta meta=helmet.getItemMeta();
        meta.setDisplayName(color("&b&lCapacete de Água"));
        meta.setLore(List.of(color("&7Bolha de ar especial para o Axolote"),color("&3Respiração protegida fora da água")));
        helmet.setItemMeta(meta);
        return helmet;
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
        Mob pet = getPet(player);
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
        if (mode.equals("MINING") || mode.equals("MINE") || mode.equals("WOOD") || mode.equals("HUNT")) {
            restoreTunnel(player);
            mode = "FOLLOW";
            player.sendMessage(prefix() + color("&cAs expedições de coleta foram desativadas. O pet continuará acompanhando você."));
        }
        data.set(path(player, "mode"), mode);
        save();
        Mob pet = getPet(player);
        if (pet != null) {
            boolean stationary = mode.equals("SIT") || mode.equals("SLEEP") || mode.equals("STAY");
            pet.setTarget(null);pet.getPathfinder().stopPathfinding();
            pet.setAI(!stationary);pet.setAware(!stationary);
            if(pet instanceof Cat cat)cat.setSitting(stationary);
            if(pet instanceof Wolf wolf)wolf.setSitting(stationary);
            pet.setVelocity(new Vector(0,Math.max(0,pet.getVelocity().getY()),0));
            pet.setGravity(true);
            updateName(player, pet);
            emote(pet, mode.equals("SLEEP") ? "sleep" : stationary ? "sit"
                : mode.equals("WANDER") || mode.equals("EXPLORE") ? "curious" : "happy");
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
        long now=System.currentTimeMillis();
        for (Map.Entry<UUID, Mob> entry : active.entrySet()) {
            Player owner = Bukkit.getPlayer(entry.getKey());
            Mob pet = entry.getValue();
            if (owner == null || !owner.isOnline() || pet == null || !pet.isValid() || pet.isDead()) continue;
            if (isAngry(owner)) {
                follow(owner, pet);
                continue;
            }
            if(pet.getType()==EntityType.AXOLOTL){
                String axolotlMode=mode(owner);
                pet.setRemainingAir(pet.getMaximumAir());pet.setAI(false);pet.setAware(false);pet.setGravity(false);
                if(axolotlMode.equals("SIT")||axolotlMode.equals("SLEEP")||axolotlMode.equals("STAY")||axolotlMode.equals("REST"))
                    pet.setVelocity(new Vector(0,0,0));
                else followAxolotl(owner,pet);
                continue;
            }
            LivingEntity retaliation=retaliationTarget(owner,pet);
            if(retaliation!=null){
                pet.setAI(true);pet.setAware(true);
                if(pet.getTarget()!=retaliation)pet.setTarget(retaliation);
                if(pet.getLocation().distanceSquared(retaliation.getLocation())<=9.0){
                    if(now>=cooldowns.getOrDefault(owner.getUniqueId(),0L)){
                        attack(owner,pet,retaliation,now);
                        cooldowns.put(owner.getUniqueId(),now+1200L);
                    }
                }else movePetTo(pet,retaliation.getLocation(),1.25);
                continue;
            }
            if (pet.getLocation().getBlock().isLiquid() && !owner.getLocation().getBlock().isLiquid()) {
                Vector swim = owner.getLocation().toVector().subtract(pet.getLocation().toVector());
                if (swim.lengthSquared() > 0.01) pet.setVelocity(swim.normalize().multiply(0.24).setY(0.36));
                movePetTo(pet, owner.getLocation(), 1.25);
                continue;
            }
            String currentMode = mode(owner);
            if (currentMode.equals("MINING") || currentMode.equals("MINE") || currentMode.equals("WOOD") || currentMode.equals("HUNT")) {
                data.set(path(owner, "mode"), "FOLLOW");
                restoreTunnel(owner);
                currentMode = "FOLLOW";
            } else restoreTunnel(owner);
            boolean stationary = currentMode.equals("SIT") || currentMode.equals("SLEEP") || currentMode.equals("REST") || currentMode.equals("STAY");
            boolean activeAi = !stationary && pet.getType()!=EntityType.AXOLOTL;
            pet.setAI(activeAi); pet.setAware(activeAi);
            if(pet instanceof Cat cat)cat.setSitting(stationary);
            if(pet instanceof Wolf wolf)wolf.setSitting(stationary);
            if (currentMode.equals("FOLLOW") || currentMode.equals("GUARD")) {
                follow(owner, pet);
            }
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Mob>> iterator = active.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Mob> entry = iterator.next();
            UUID id = entry.getKey();
            Mob pet = entry.getValue();
            Player owner = Bukkit.getPlayer(id);
            if (owner == null || !owner.isOnline()) continue;
            if (!pet.isValid() || pet.isDead()) {
                iterator.remove();
                continue;
            }
            // Reforça o estado visível para corrigir entidades que herdaram invisibilidade.
            if (pet.isInvisible()) pet.setInvisible(false);
            // Pets com aparência de zumbi/esqueleto não queimam sob luz solar.
            if (sunSensitivePet(pet)) pet.setFireTicks(0);
            if (pet.getType()==EntityType.AXOLOTL) {
                pet.setRemainingAir(pet.getMaximumAir());pet.setGravity(false);
            }
            if (pet.hasPotionEffect(PotionEffectType.INVISIBILITY))
                pet.removePotionEffect(PotionEffectType.INVISIBILITY);
            if (pet.getWorld() != owner.getWorld()) {
                Location safe = findSafePetSpot(owner.getLocation(), 3);
                if (safe != null) pet.teleport(safe);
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
            if (currentMode.equals("MINING") || currentMode.equals("MINE") || currentMode.equals("WOOD") || currentMode.equals("HUNT")) {
                data.set(path(owner, "mode"), "FOLLOW");
                restoreTunnel(owner);
                currentMode = "FOLLOW";
            }
            boolean stationary = currentMode.equals("SIT") || currentMode.equals("SLEEP") || currentMode.equals("REST") || currentMode.equals("STAY");
            boolean activeAi = !stationary && pet.getType()!=EntityType.AXOLOTL;
            pet.setAI(activeAi); pet.setAware(activeAi);
            if(pet instanceof Cat cat)cat.setSitting(stationary);
            if(pet instanceof Wolf wolf)wolf.setSitting(stationary);
            double energy = energy(owner);
            if (energy <= 2 && !currentMode.equals("SLEEP") && !currentMode.equals("SIT")) {
                data.set(path(owner, "mode-before-rest"), currentMode);
                data.set(path(owner, "mode"), "REST");
                currentMode = "REST";
                emote(pet, "tired");
                owner.sendMessage(prefix() + color("&eSeu companheiro cansou e parou para descansar."));
            }

            if (currentMode.equals("FOLLOW")) {
                follow(owner, pet);
                protectOwner(owner, pet, now);
                drainEnergy(owner, 0.18);
            } else if (currentMode.equals("GUARD")) {
                follow(owner, pet);
                drainEnergy(owner, 0.22);
                protectOwner(owner, pet, now);
            } else if (currentMode.equals("EXPLORE")) {
                explore(owner, pet, now);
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
            } else if (currentMode.equals("HUNT")) {
                hunt(owner, pet, now);
            } else if (currentMode.equals("SLEEP") || currentMode.equals("REST") || currentMode.equals("SIT") || currentMode.equals("STAY")) {
                pet.setVelocity(new Vector(0, Math.max(0, pet.getVelocity().getY()), 0));
                recoverEnergy(owner, currentMode.equals("SLEEP") || currentMode.equals("REST") ? 10.0 : 4.0);
            }
            updateName(owner, pet);
            applyAura(owner, pet);
            applyPetAbilities(owner, pet, now);
            if (energy(owner) >= 90 && currentMode.equals("REST")) {
                data.set(path(owner, "mode"), data.getString(path(owner, "mode-before-rest"), "FOLLOW"));
                emote(pet, "happy");
            }
        }
        save();
    }

    private void followAxolotl(Player owner,Mob pet) {
        if(owner.getWorld()!=pet.getWorld())return;
        pet.setAI(false);pet.setAware(false);pet.setGravity(false);
        pet.setRemainingAir(pet.getMaximumAir());
        pet.setFallDistance(0);
        Location destination=owner.getLocation().clone().add(0,0.75,0);
        Vector direction=destination.toVector().subtract(pet.getLocation().toVector());
        double distance=direction.length();
        if(distance>1.65){
            // Teleporte curto e frequente: evita que a física/IA do Axolote zere
            // a velocidade e garante acompanhamento também no cliente Bedrock.
            double step=Math.min(0.85,Math.max(0.35,distance*0.22));
            Location next=pet.getLocation().clone().add(direction.normalize().multiply(step));
            pet.teleport(next);
            pet.setVelocity(new Vector(0,0,0));
            playModel(pet,"swim",false);
        }else{
            pet.setVelocity(new Vector(0,0,0));
            playModel(pet,"idle",false);
        }
    }

    private void follow(Player owner, Mob pet) {
        if(pet.getType()==EntityType.AXOLOTL){followAxolotl(owner,pet);return;}
        if (owner.getWorld() != pet.getWorld()) return;
        LivingEntity retaliation=retaliationTarget(owner,pet);
        if(retaliation!=null&&pet.getTarget()==retaliation)return;
        if(pet.getTarget()!=null && (pet.getTarget().equals(owner)||isPet(pet.getTarget())))pet.setTarget(null);
        if (pet.getTarget() instanceof Monster targetMob && targetMob.isValid() && !targetMob.isDead()) {
            if (targetMob.getLocation().distanceSquared(owner.getLocation()) <= 196.0) return;
            pet.setTarget(null);
        }
        Location ownerLoc = owner.getLocation();
        Vector behind = ownerLoc.getDirection().setY(0);
        if (behind.lengthSquared() < 0.01) behind = new Vector(0, 0, 1);
        behind.normalize().multiply(-1.8);
        Location target = ownerLoc.clone().add(behind).add(0, 0.15, 0);
        double distance = pet.getLocation().distance(ownerLoc);

        // Só recupera o pet por teleporte quando realmente ficou muito para trás.
        if (distance > 30) {
            Location safe = findSafePetSpot(target, 3);
            if (safe == null) safe = findSafePetSpot(ownerLoc, 3);
            if (safe != null) pet.teleport(safe);
            pathGoals.remove(pet.getUniqueId());
            pathRefreshAt.remove(pet.getUniqueId());
            return;
        }

        boolean ownerFlying = owner.isFlying() || owner.isGliding();
        // Gatos usam o mesmo pathfinder dos demais pets; impulso manual os prendia em paredes.
        if (ownerFlying) {
            pet.setGravity(false);
            Vector flight = target.toVector().subtract(pet.getLocation().toVector());
            if (flight.lengthSquared() > 0.01) {
                double speed = Math.min(0.62, 0.18 + flight.length() * 0.045);
                pet.setVelocity(flight.normalize().multiply(speed));
                playModel(pet, "airborne", false);
            } else {
                pet.setVelocity(pet.getVelocity().multiply(0.45));
                playModel(pet, "idle", false);
            }
            pet.setFallDistance(0);
            return;
        }

        pet.setGravity(true);
        if (pet.getLocation().getBlock().isLiquid() && !owner.getLocation().getBlock().isLiquid()) {
            Vector swim = owner.getLocation().toVector().subtract(pet.getLocation().toVector());
            if (swim.lengthSquared() > 0.01) pet.setVelocity(swim.normalize().multiply(0.22).setY(0.34));
            movePetTo(pet, owner.getLocation(), 1.25);
            playModel(pet, "swim", false);
            return;
        }
        if (distance < 2.6) {
            pet.getPathfinder().stopPathfinding();
            pet.setVelocity(new Vector(0, Math.max(0, pet.getVelocity().getY()), 0));
            playModel(pet, "idle", false);
            return;
        }

        UUID petId=pet.getUniqueId();
        long lastProgress=movementProgressAt.getOrDefault(petId,System.currentTimeMillis());
        if(distance>6.0&&System.currentTimeMillis()-lastProgress>=4500L){
            Location safe=findSafePetSpot(target,2);
            if(safe!=null&&safe.getChunk().isLoaded()&&!dangerAt(safe)){
                pet.getPathfinder().stopPathfinding();
                if(pet.teleport(safe)){
                    pathGoals.remove(petId);pathRefreshAt.remove(petId);
                    movementSamples.put(petId,pet.getLocation().clone());
                    movementProgressAt.put(petId,System.currentTimeMillis());
                    return;
                }
            }
        }
        if (!dangerAt(target)) {
            movePetTo(pet, target, 1.35 + Math.min(0.35, upgrade(owner, "explore") * 0.015));
            playModel(pet, "walk", false);
        }
    }

    private void wander(Player owner, Mob pet, long now) {
        if (pet.getLocation().distanceSquared(owner.getLocation()) > 100) { follow(owner,pet); return; }
        if (now < wanderAt.getOrDefault(owner.getUniqueId(), 0L)) return;
        wanderAt.put(owner.getUniqueId(), now + 4500L);
        Location destination=randomWalkable(owner.getLocation(),4,7);
        if(destination!=null){movePetTo(pet,destination,0.9);playModel(pet,"walk",false);}
        else emote(pet,"curious");
    }

    private void explore(Player owner, Mob pet, long now) {
        double distance=pet.getLocation().distanceSquared(owner.getLocation());
        if(distance>144){follow(owner,pet);return;}
        if(now<wanderAt.getOrDefault(owner.getUniqueId(),0L))return;
        wanderAt.put(owner.getUniqueId(),now+6500L);
        Location destination=randomWalkable(owner.getLocation(),6,10);
        if(destination!=null){movePetTo(pet,destination,1.05);playModel(pet,"walk",false);}
        else follow(owner,pet);
    }

    private Location randomWalkable(Location center,int minRadius,int maxRadius){
        World world=center.getWorld();
        for(int attempt=0;attempt<12;attempt++){
            double angle=Math.random()*Math.PI*2;
            int radius=minRadius+(int)(Math.random()*(maxRadius-minRadius+1));
            int x=center.getBlockX()+(int)Math.round(Math.cos(angle)*radius);
            int z=center.getBlockZ()+(int)Math.round(Math.sin(angle)*radius);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y=world.getHighestBlockYAt(x,z)+1;
            Block floor=world.getBlockAt(x,y-1,z),feet=world.getBlockAt(x,y,z),head=world.getBlockAt(x,y+1,z);
            Location at=new Location(world,x+.5,y,z+.5);
            if(floor.getType().isSolid()&&feet.isPassable()&&head.isPassable()&&!dangerAt(at))return at;
        }
        return null;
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

    private void protectOwner(Player owner, Mob pet, long now) {
        if(pet.getType()==EntityType.AXOLOTL)return;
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
        Mob pet = getPet(owner);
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

    private void protectHome(Player owner, Mob pet, long now) {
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

    private void attackNearest(Player owner, Mob pet, Location center, double radius, long now) {
        if (pet.getType()==EntityType.AXOLOTL || now < cooldowns.getOrDefault(owner.getUniqueId(), 0L)) return;
        Monster target = null;
        double best = radius * radius;
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, 6, radius)) {
            if (!(entity instanceof Monster monster) || isForbidden(monster) || isPet(monster)) continue;
            if (monster instanceof EnderDragon || monster instanceof Wither || monster instanceof Warden) continue;
            double distance = monster.getLocation().distanceSquared(center);
            if (distance < best) { best = distance; target = monster; }
        }
        if (target == null) {
            if (pet.getTarget() instanceof Monster) pet.setTarget(null);
            return;
        }
        retaliationTargets.put(owner.getUniqueId(),target.getUniqueId());
        pet.setTarget(target);
        if(pet.getLocation().distanceSquared(target.getLocation())>9.0){
            movePetTo(pet,target.getLocation(),1.3);
            return;
        }
        cooldowns.put(owner.getUniqueId(), now + 1200L);
        attack(owner, pet, target, now);
    }

    private boolean isForbidden(Entity entity) {
        return entity instanceof EnderDragon || entity instanceof Wither || entity instanceof Warden
            || entity.getType().name().contains("ELDER_GUARDIAN")
            || entity.getType().name().contains("RAVAGER")
            || entity instanceof Player || isPet(entity);
    }

    private void attack(Player owner, Mob pet, LivingEntity target, long now) {
        if (isForbidden(target) || !target.isValid() || target.isDead()
            || pet.getWorld()!=target.getWorld() || pet.getLocation().distanceSquared(target.getLocation())>9.0) return;
        ItemStack weapon = findBagItem(owner, material -> material.name().endsWith("_SWORD") || material.name().endsWith("_SPEAR") || material.equals(Material.MACE) || material.equals(Material.BOW) || material.equals(Material.CROSSBOW));
        String material = weapon == null ? "" : weapon.getType().name();
        if (target instanceof Monster monster && sonicBoom(owner,pet,monster,now)) return;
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

    private boolean sonicBoom(Player owner,Mob pet,Monster target,long now){
        UUID id=owner.getUniqueId();
        if(now<sonicCooldowns.getOrDefault(id,0L)||pet.getWorld()!=target.getWorld()
            ||pet.getLocation().distanceSquared(target.getLocation())>9.0||!pet.hasLineOfSight(target))return false;
        sonicCooldowns.put(id,now+16000L);
        Location start=pet.getEyeLocation().clone(),end=target.getEyeLocation().clone();
        Vector ray=end.toVector().subtract(start.toVector());double distance=ray.length();
        if(distance<0.1)return false;ray.normalize();
        for(double d=0.6;d<distance;d+=0.6)
            pet.getWorld().spawnParticle(Particle.END_ROD,start.clone().add(ray.clone().multiply(d)),1,0,0,0,0);
        pet.getWorld().spawnParticle(Particle.SONIC_BOOM,end,1,0,0,0,0);
        try{pet.getWorld().playSound(end,Sound.valueOf("ENTITY_WARDEN_SONIC_BOOM"),0.9f,1.0f);}catch(IllegalArgumentException ignored){}
        target.damage(7.0+upgrade(owner,"combat")*0.45,pet);
        target.setVelocity(target.getVelocity().add(ray.multiply(0.35)));
        drainEnergy(owner,2.0);addPetXp(owner,12);emote(pet,"attack");
        return true;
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

    private void maceSlam(Player owner, Mob pet, LivingEntity target) {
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
                if (pet.getWorld()==target.getWorld() && pet.getLocation().distanceSquared(target.getLocation()) <= 9.0) {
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

    private void hunt(Player owner, Mob pet, long now) {
        int requested=data.getInt(path(owner,"work-amount"),64);
        int collected=data.getInt(path(owner,"work-collected"),0);
        if((requested>=0&&collected>=requested)||(requested<0&&petBag(owner).size()>=45)){
            data.set(path(owner,"mode"),"FOLLOW");save();
            owner.sendMessage(prefix()+color("&aExpedição de caça concluída! &7Alvos: &e"+collected));return;
        }
        String selected=data.getString(path(owner,"work-target"),"COW");
        EntityType wanted;
        try { wanted=EntityType.valueOf(selected); } catch (IllegalArgumentException ex) { return; }
        LivingEntity target=null;double best=Double.MAX_VALUE;
        int search = 48 + intelligence(owner) * 4;
        for(Entity entity:pet.getWorld().getNearbyEntities(pet.getLocation(),search,20 + intelligence(owner),search)){
            if(!(entity instanceof LivingEntity living)||entity.equals(owner)||isForbidden(entity)
                ||entity.getType()!=wanted||entity.isDead())continue;
            double distance=entity.getLocation().distanceSquared(pet.getLocation());
            if(distance<best){best=distance;target=living;}
        }
        if(target==null){pet.setTarget(null);pet.getPathfinder().stopPathfinding();Location roam=randomWalkable(pet.getLocation(),6,12);if(roam!=null)movePetTo(pet,roam,0.95+intelligence(owner)*0.025);playModel(pet,"walk",false);return;}
        pet.setAI(true);pet.setAware(true);pet.setTarget(target);
        if(best>6.25){
            if(isOwner(owner)&&best>4096&&target.getChunk().isLoaded()&&!dangerAt(target.getLocation())){
                pet.teleport(target.getLocation().clone().add(1,0,0));return;
            }
            movePetTo(pet, target.getLocation(), 1.10 + intelligence(owner) * 0.035);
            playModel(pet,"walk",false);return;
        }
        pet.getPathfinder().stopPathfinding();
        if(now>=cooldowns.getOrDefault(owner.getUniqueId(),0L)){
            attack(owner,pet,target,now);
            cooldowns.put(owner.getUniqueId(),now+Math.max(1000L,2600L-upgrade(owner,"combat")*70L));
            drainEnergy(owner,3.0);addPetXp(owner,7);
        }
    }

    @EventHandler(ignoreCancelled=true)
    public void collectPetHuntDrops(EntityDeathEvent event) {
        LivingEntity dead=event.getEntity();
        if(!(dead.getLastDamageCause() instanceof EntityDamageByEntityEvent damage))return;
        Entity source=damage.getDamager();
        if(!(source instanceof Mob killer)||!isOwnedPet(killer))return;
        Player owner=ownerOf(killer);
        if(owner==null||!owner.isOnline())return;
        for(ItemStack drop:new ArrayList<>(event.getDrops()))storePetItem(owner,drop);
        if(mode(owner).equals("HUNT")){
            data.set(path(owner,"work-collected"),data.getInt(path(owner,"work-collected"),0)+1);
            save();
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    /** Mantém um único caminho ativo; não reinicia o pathfinder a cada meio segundo. */
    private void movePetTo(Mob pet, Location destination, double speed) {
        if (pet == null || destination == null || destination.getWorld() != pet.getWorld()) return;
        UUID id = pet.getUniqueId();
        long now = System.currentTimeMillis();
        Location current = pet.getLocation();
        Location sample = movementSamples.get(id);
        if (sample == null || sample.getWorld() != current.getWorld()) {
            movementSamples.put(id, current.clone());
            movementProgressAt.put(id, now);
        } else if (sample.distanceSquared(current) >= 0.16) {
            movementSamples.put(id, current.clone());
            movementProgressAt.put(id, now);
        }
        boolean stuck = now - movementProgressAt.getOrDefault(id, now) >= 3500L;
        Location previous = pathGoals.get(id);
        boolean changed = previous == null || previous.getWorld() != destination.getWorld()
            || previous.distanceSquared(destination) > 1.0;
        if (changed || stuck || now >= pathRefreshAt.getOrDefault(id, 0L)) {
            pet.getPathfinder().stopPathfinding();
            pet.getPathfinder().moveTo(destination, speed);
            pathGoals.put(id, destination.clone());
            pathRefreshAt.put(id, now + (stuck ? 900L : 1700L));
            if (stuck) movementProgressAt.put(id, now);
        }
        // Pequeno salto somente diante de obstáculo baixo; sem disputar velocidade com o pathfinder.
        Vector delta = destination.toVector().subtract(current.toVector()).setY(0);
        if (delta.lengthSquared() > 0.25 && pet.isOnGround()) {
            Block front = current.clone().add(delta.normalize().multiply(0.75)).getBlock();
            Block above = front.getRelative(0, 1, 0);
            Block aboveTwo = front.getRelative(0, 2, 0);
            if (!front.isPassable() && above.isPassable() && aboveTwo.isPassable())
                pet.setVelocity(pet.getVelocity().setY(0.38));
        }
    }

    private Location findSafePetSpot(Location center, int radius) {
        if (center == null || center.getWorld() == null) return null;
        World world = center.getWorld();
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = center.getBlockX() + dx, z = center.getBlockZ() + dz;
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                        int y = center.getBlockY() + dy;
                        if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 2) continue;
                        Block feet = world.getBlockAt(x, y, z);
                        Block head = feet.getRelative(0, 1, 0);
                        Block floor = feet.getRelative(0, -1, 0);
                        if (!feet.isPassable() || !head.isPassable() || !floor.getType().isSolid()) continue;
                        if (feet.isLiquid() || head.isLiquid() || dangerAt(feet.getLocation())) continue;
                        return new Location(world, x + 0.5, y, z + 0.5, center.getYaw(), center.getPitch());
                    }
                }
            }
        }
        return null;
    }

    /** Visão em cone curto: prioriza o bloco selecionado que está visível à frente do pet. */
    private Block findVisibleWorkBlock(Mob pet, String selected, int maxDistance) {
        Location eye = pet.getEyeLocation();
        Vector direction = eye.getDirection().normalize();
        World world = pet.getWorld();
        for (double distance = 1.0; distance <= maxDistance; distance += 0.5) {
            Location center = eye.clone().add(direction.clone().multiply(distance));
            int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (!world.isChunkLoaded((bx + dx) >> 4, (bz + dz) >> 4)) continue;
                Block candidate = world.getBlockAt(bx + dx, by + dy, bz + dz);
                if (!isWorkTarget(candidate, selected)) continue;
                Location point = candidate.getLocation().add(0.5, 0.5, 0.5);
                Vector ray = point.toVector().subtract(eye.toVector());
                double length = ray.length();
                if (length < 0.1 || length > maxDistance + 1.5) continue;
                var hit = world.rayTraceBlocks(eye, ray.normalize(), length + 0.15,
                    FluidCollisionMode.NEVER, true);
                if (hit != null && hit.getHitBlock() != null && hit.getHitBlock().equals(candidate))
                    return candidate;
            }
        }
        return null;
    }

    private void work(Player owner, Mob pet, boolean mining, long now) {
        UUID id = owner.getUniqueId();
        if (energy(owner) < 5 || now < cooldowns.getOrDefault(id, 0L)) return;

        ItemStack tool = findBagItem(owner, m -> mining ? m.name().endsWith("_PICKAXE") : m.name().endsWith("_AXE"));
        if (tool == null || tool.getType().isAir()) {
            workTargets.remove(id);
            return;
        }

        String selected = data.getString(path(owner, "work-target"), mining ? "IRON_ORE" : "OAK_LOG");
        int requested=data.getInt(path(owner,"work-amount"),64);
        int collected=data.getInt(path(owner,"work-collected"),0);
        if(requested>=0&&collected>=requested){
            data.set(path(owner,"mode"),"FOLLOW");workTargets.remove(id);caveTargets.remove(id);save();
            owner.sendMessage(prefix()+color("&aExpedição concluída! &7Coletados: &e"+collected+" &7de &f"+selected+"&7."));return;
        }
        if(requested<0&&petBag(owner).size()>=45){
            data.set(path(owner,"mode"),"FOLLOW");workTargets.remove(id);caveTargets.remove(id);save();
            owner.sendMessage(prefix()+color("&aMochila cheia! Expedição concluída."));return;
        }
        Location saved = workTargets.get(id);
        Block target = saved == null ? null : saved.getBlock();
        if (target != null && (!isWorkTarget(target, selected) || !target.getChunk().isLoaded())) {
            workTargets.remove(id);
            target = null;
        }

        // Prioriza blocos visíveis e depois procura minério próximo, inclusive enterrado.
        if (target == null && now >= workScanAt.getOrDefault(id, 0L)) {
            workScanAt.put(id, now + 900L);
            target = findVisibleWorkBlock(pet, selected, 12 + intelligence(owner));
            if (target == null && mining)
                target = findWorkBlock(owner, pet.getLocation(), selected, 10 + intelligence(owner));
            if (target != null) workTargets.put(id, target.getLocation());
        }

        if (target == null) {
            // Sem alvo visível, explora apenas o terreno caminhável ao redor.
            caveTargets.remove(id);
            Location roam = randomWalkable(pet.getLocation(), 3, 6);
            if (roam != null) movePetTo(pet, roam, 0.9 + intelligence(owner) * 0.025);
            playModel(pet, "walk", false);
            return;
        }
        Location approach = workApproach(target, pet.getLocation());
        if (approach == null) {
            // Abre um túnel temporário até o minério, sem quebrar o próprio minério.
            if (mining && digTunnelToward(owner, pet, target, now)) return;
            workTargets.remove(id);
            workScanAt.put(id, now + 1800L);
            Location roam = randomWalkable(pet.getLocation(), 3, 7);
            if (roam != null) movePetTo(pet, roam, 0.9 + intelligence(owner) * 0.025);
            return;
        }

        double distance = pet.getLocation().distanceSquared(approach);
        if (distance > 2.25) {
            // Se o pathfinder ficar preso por obstáculos, faz uma recuperação curta
            // para uma posição livre ao lado do bloco (sem atravessar paredes/claims).
            UUID petId = pet.getUniqueId();
            long lastProgress = movementProgressAt.getOrDefault(petId, now);
            boolean stuckNearTarget = now - lastProgress >= 3500L && distance <= 900.0;
            if (stuckNearTarget && approach.getChunk().isLoaded()
                && !dangerAt(approach) && claims.canBuildAt(owner, target.getLocation())
                && approach.getBlock().isPassable()
                && approach.clone().add(0, 1, 0).getBlock().isPassable()) {
                pet.getPathfinder().stopPathfinding();
                if (pet.teleport(approach.clone().add(0, 0.1, 0))) {
                    pathGoals.remove(petId);
                    pathRefreshAt.remove(petId);
                    movementSamples.put(petId, pet.getLocation().clone());
                    movementProgressAt.put(petId, now);
                    return;
                }
            }
            // Dono também pode recuperar o pet quando o alvo está muito distante.
            if(isOwner(owner)&&distance>4096&&approach.getChunk().isLoaded()
                &&!dangerAt(approach)&&claims.canBuildAt(owner,target.getLocation())){
                pet.teleport(approach.clone().add(0,0.1,0));return;
            }
            movePetTo(pet, approach, 1.25 + intelligence(owner) * 0.045);
            playModel(pet, "walk", false);
            return;
        }

        // Confere novamente antes de quebrar: o bloco pode ter mudado durante o caminho.
        if (!isWorkTarget(target, selected) || !target.getChunk().isLoaded()) {
            workTargets.remove(id);
            workScanAt.put(id, 0L);
            return;
        }

        pet.getPathfinder().stopPathfinding();
        pathGoals.remove(pet.getUniqueId()); pathRefreshAt.remove(pet.getUniqueId());
        BlockBreakEvent event = new BlockBreakEvent(target, owner);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            // Proteções de terreno e outros plugins continuam valendo.
            workTargets.remove(id);
            workScanAt.put(id, now + 2500L);
            return;
        }

        List<ItemStack> drops = new ArrayList<>(target.getDrops(tool));
        if (drops.isEmpty() && target.getType().getHardness() < 0) {
            workTargets.remove(id);
            return;
        }

        // Remove apenas o bloco autorizado e guarda todos os drops na mochila do companheiro.
        target.setType(Material.AIR, false);
        for (ItemStack drop : drops) storePetItem(owner, drop);
        data.set(path(owner,"work-collected"),collected+1);

        workTargets.remove(id);
        workScanAt.put(id, 0L);
        long rarityDelay=selected.contains("DIAMOND")||selected.contains("ANCIENT")?9000L
            :selected.contains("GOLD")||selected.contains("EMERALD")?5500L
            :selected.contains("IRON")||selected.contains("COPPER")?3200L:1800L;
        cooldowns.put(id,now+Math.max(700L,rarityDelay-upgrade(owner,mining?"mining":"wood")*100L-intelligence(owner)*120L));
        drainEnergy(owner, 0.45);
        addPetXp(owner, 9 + intelligence(owner));
        emote(pet, "work");
    }


    private boolean isTunnelMaterial(Block block) {
        if (block == null || !block.getChunk().isLoaded() || block.getType().isAir()
            || !block.getType().isSolid() || block.isLiquid() || block.getState() instanceof org.bukkit.block.TileState)
            return false;
        String n = block.getType().name();
        return java.util.Set.of("STONE","DEEPSLATE","TUFF","ANDESITE","DIORITE","GRANITE",
            "DIRT","ROOTED_DIRT","COARSE_DIRT","GRAVEL","COBBLESTONE","COBBLED_DEEPSLATE",
            "SANDSTONE","RED_SANDSTONE","NETHERRACK","BLACKSTONE","BASALT","END_STONE",
            "CLAY","MOSS_BLOCK","CALCITE","DRIPSTONE_BLOCK").contains(n);
    }

    private boolean digTunnelBlock(Player owner, Block block) {
        if (!isTunnelMaterial(block) || !claims.canBuildAt(owner, block.getLocation())) return false;
        BlockBreakEvent event = new BlockBreakEvent(block, owner);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;
        String entry = block.getWorld().getUID() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
        List<String> tunnel = new ArrayList<>(data.getStringList(path(owner, "temporary-tunnel")));
        if (!tunnel.contains(entry)) tunnel.add(entry);
        data.set(path(owner, "temporary-tunnel"), tunnel);
        block.setType(Material.AIR, false);
        save();
        return true;
    }

    private boolean digTunnelToward(Player owner, Mob pet, Block target, long now) {
        if (target == null || !target.getChunk().isLoaded() || !claims.canBuildAt(owner, target.getLocation())) return false;
        Location eye = pet.getEyeLocation();
        Vector ray = target.getLocation().add(0.5, 0.5, 0.5).toVector().subtract(eye.toVector());
        double distance = ray.length();
        if (distance < 1.0 || distance > 16.0) return false;
        var hit = pet.getWorld().rayTraceBlocks(eye, ray.normalize(), distance, FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlock().equals(target)) return false;
        Block obstruction = hit.getHitBlock();
        if (!digTunnelBlock(owner, obstruction)) return false;
        Block head = obstruction.getRelative(0, 1, 0);
        if (!head.equals(target) && !head.isPassable()) digTunnelBlock(owner, head);
        Location step = obstruction.getLocation().add(0.5, 0, 0.5);
        if (step.getBlock().isPassable() && step.clone().add(0, 1, 0).getBlock().isPassable()
            && !step.clone().add(0, -1, 0).getBlock().isPassable())
            movePetTo(pet, step, 1.0 + intelligence(owner) * 0.025);
        cooldowns.put(owner.getUniqueId(), now + 850L);
        drainEnergy(owner, 0.2);
        playModel(pet, "work", false);
        return true;
    }

    private boolean tunnelIsFarFromPet(Player owner, Mob pet, double radius) {
        List<String> tunnel = data.getStringList(path(owner, "temporary-tunnel"));
        if (tunnel.isEmpty()) return false;
        String[] first = tunnel.get(0).split(",");
        if (first.length != 4) return false;
        try {
            World world = Bukkit.getWorld(UUID.fromString(first[0]));
            if (world == null || world != pet.getWorld()) return true;
            Location origin = new Location(world, Integer.parseInt(first[1]), Integer.parseInt(first[2]), Integer.parseInt(first[3]));
            return pet.getLocation().distanceSquared(origin) > radius * radius;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private void restoreTunnel(Player owner) {
        List<String> tunnel = new ArrayList<>(data.getStringList(path(owner, "temporary-tunnel")));
        if (tunnel.isEmpty()) return;
        List<String> pending = new ArrayList<>();
        for (String entry : tunnel) {
            String[] part = entry.split(",");
            if (part.length != 4) continue;
            try {
                World world = Bukkit.getWorld(UUID.fromString(part[0]));
                if (world == null) { pending.add(entry); continue; }
                int x = Integer.parseInt(part[1]), y = Integer.parseInt(part[2]), z = Integer.parseInt(part[3]);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) { pending.add(entry); continue; }
                Block block = world.getBlockAt(x, y, z);
                if (!block.getType().isAir()) continue;
                boolean occupied = false;
                for (Entity entity : world.getNearbyEntities(block.getLocation().add(0.5, 0.5, 0.5), 0.45, 0.45, 0.45)) {
                    if (entity instanceof LivingEntity) { occupied = true; break; }
                }
                if (occupied) { pending.add(entry); continue; }
                block.setType(Material.SMOOTH_STONE, false);
            } catch (IllegalArgumentException ignored) { }
        }
        data.set(path(owner, "temporary-tunnel"), pending);
        save();
    }

    public void shutdown() {
        for (String key : new ArrayList<>(data.getKeys(false))) {
            try {
                Player owner = Bukkit.getPlayer(UUID.fromString(key));
                if (owner != null) restoreTunnel(owner);
            } catch (IllegalArgumentException ignored) { }
        }
        save();
    }

    private boolean isWorkTarget(Block block, String selected) {
        if (block == null || block.getType().isAir()) return false;
        String n = block.getType().name();
        return n.equalsIgnoreCase(selected)
            || (selected.equals("ORES") && (n.endsWith("_ORE") || n.equals("ANCIENT_DEBRIS")))
            || (selected.equals("WOOD") && (n.endsWith("_LOG") || n.endsWith("_STEM") || n.endsWith("_HYPHAE") || n.equals("BAMBOO_BLOCK")));
    }

    private Location workApproach(Block target, Location from) {
        List<Block> around = List.of(
            target.getRelative(1,0,0), target.getRelative(-1,0,0),
            target.getRelative(0,0,1), target.getRelative(0,0,-1),
            target.getRelative(0,1,0)
        );
        Location best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Block feet : around) {
            Block head = feet.getRelative(0,1,0);
            Block floor = feet.getRelative(0,-1,0);
            if (!feet.isPassable() || !head.isPassable()) continue;
            if (floor.isPassable() && !floor.isLiquid()) continue;
            double distance = feet.getLocation().distanceSquared(from);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = feet.getLocation().add(0.5,0,0.5);
            }
        }
        return best;
    }

    private Block findWorkBlock(Player owner, Location center, String selected, int radius) {
        World world = center.getWorld();
        Block best = null;
        double bestDistance = Double.MAX_VALUE;
        int vertical = 5 + Math.min(6, Math.max(0, (radius - 12) / 4));
        int radiusSquared = radius * radius;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z > radiusSquared) continue;
                int bx = center.getBlockX() + x;
                int bz = center.getBlockZ() + z;
                // Nunca carrega chunks à força só para procurar recursos.
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                for (int y = -vertical; y <= vertical; y++) {
                    int by = center.getBlockY() + y;
                    if (by < world.getMinHeight() || by >= world.getMaxHeight()) continue;
                    Block block = world.getBlockAt(bx, by, bz);
                    if (!isWorkTarget(block, selected) || !claims.canBuildAt(owner, block.getLocation())) continue;

                    double distance = block.getLocation().distanceSquared(center);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = block;
                    }
                }
            }
        }
        return best;
    }

    private boolean isCaveWalkable(Block feet) {
        if (feet == null || !feet.getChunk().isLoaded()) return false;
        Block head = feet.getRelative(0,1,0);
        Block floor = feet.getRelative(0,-1,0);
        if (!feet.isPassable() || !head.isPassable() || !floor.getType().isSolid()) return false;
        if (dangerAt(feet.getLocation())) return false;
        int open = 0;
        for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            if (feet.getRelative(dx,0,dz).isPassable()
                && feet.getRelative(dx,1,dz).isPassable()) open++;
        }
        return open >= 5;
    }

    private Location findCaveToExplore(Location center, int radius) {
        World world = center.getWorld();
        Location best = null;
        double bestScore = Double.MAX_VALUE;
        int minY = Math.max(world.getMinHeight() + 2, center.getBlockY() - 28);
        int maxY = Math.min(world.getMaxHeight() - 3, center.getBlockY() + 2);
        for (int x=-radius; x<=radius; x++) {
            for (int z=-radius; z<=radius; z++) {
                int bx=center.getBlockX()+x, bz=center.getBlockZ()+z;
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                int surface = world.getHighestBlockYAt(bx,bz);
                for (int y=minY; y<=Math.min(maxY,surface-3); y++) {
                    Block feet=world.getBlockAt(bx,y,bz);
                    if (!isCaveWalkable(feet)) continue;
                    // Favorece cavernas com espaço para andar e paredes naturais, não buracos de um bloco.
                    int solidSides=0;
                    for (Block side : List.of(feet.getRelative(1,0,0),feet.getRelative(-1,0,0),
                        feet.getRelative(0,0,1),feet.getRelative(0,0,-1))) {
                        if (!side.isPassable()) solidSides++;
                    }
                    if (solidSides < 1) continue;
                    double distance=feet.getLocation().distanceSquared(center);
                    double depthBonus=Math.max(0,surface-y)*0.18;
                    double score=distance-depthBonus;
                    if (score<bestScore) {
                        bestScore=score;
                        best=feet.getLocation().add(0.5,0,0.5);
                    }
                }
            }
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
        // Cabana avançada 7x7: fundação, estrutura de troncos, paredes, janelas e telhado em duas águas.
        Map<Material,Integer> cost = new java.util.LinkedHashMap<>();
        cost.put(Material.OAK_PLANKS, 99);
        cost.put(Material.OAK_LOG, 16);
        cost.put(Material.OAK_STAIRS, 28);
        cost.put(Material.OAK_SLAB, 21);
        cost.put(Material.GLASS_PANE, 8);
        cost.put(Material.CRAFTING_TABLE, 1);
        cost.put(Material.CHEST, 2);
        List<String> missing = new ArrayList<>();
        for (Map.Entry<Material,Integer> entry : cost.entrySet()) {
            int have=countMaterial(owner,entry.getKey());
            if(have<entry.getValue())missing.add("&f"+(entry.getValue()-have)+"x "+entry.getKey().name());
        }
        if(!missing.isEmpty()){
            owner.sendMessage(prefix()+color("&cFaltam materiais para construir a casinha:"));
            owner.sendMessage(color(String.join("&7, ",missing)));
            owner.sendMessage(color("&7Necessário: 99 tábuas, 16 troncos, 28 escadas, 21 lajes, 8 vidros, 1 bancada e 2 baús."));
            return;
        }
        Vector forward = owner.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() < 0.01) forward = new Vector(0,0,1);
        forward.normalize();
        Vector right = new Vector(-forward.getZ(),0,forward.getX());
        Location base = owner.getLocation().getBlock().getLocation().add(right.multiply(4)).add(forward.multiply(4));
        int minX=base.getBlockX(), minY=base.getBlockY(), minZ=base.getBlockZ();
        List<java.util.function.BooleanSupplier> placements = new ArrayList<>();
        // Foundation and timber corner posts.
        for(int x=0;x<7;x++)for(int z=0;z<7;z++){
            final int fx=x,fz=z;
            placements.add(()->placeOwned(owner,minX+fx,minY,minZ+fz,Material.OAK_PLANKS));
        }
        for(int[] c:new int[][]{{0,0},{0,6},{6,0},{6,6}}){
            for(int y=1;y<=4;y++){final int x=c[0],z=c[1],fy=y;placements.add(()->placeOwned(owner,minX+x,minY+fy,minZ+z,Material.OAK_LOG));}
        }
        // Wall frame and panels, leaving a centered doorway and four window openings.
        for(int y=1;y<=3;y++)for(int x=0;x<7;x++)for(int z=0;z<7;z++){
            boolean perimeter=x==0||x==6||z==0||z==6;
            if(!perimeter || (y==1 && z==0 && x==3) || (y==2 && z==0 && x==3))continue;
            boolean window=y==2 && ((z==0||z==6)&&(x==2||x==4) || (x==0||x==6)&&(z==2||z==4));
            if(window){final int fx=x,fy=y,fz=z;placements.add(()->placeOwned(owner,minX+fx,minY+fy,minZ+fz,Material.GLASS_PANE));}
            else if(!((x==0||x==6)&&(z==0||z==6))){final int fx=x,fy=y,fz=z;placements.add(()->placeOwned(owner,minX+fx,minY+fy,minZ+fz,Material.OAK_PLANKS));}
        }
        // Interior furniture: a crafting table and two storage chests.
        placements.add(()->placeOwned(owner,minX+2,minY+1,minZ+2,Material.CRAFTING_TABLE));
        placements.add(()->placeOwned(owner,minX+3,minY+1,minZ+2,Material.CHEST));
        placements.add(()->placeOwned(owner,minX+4,minY+1,minZ+2,Material.CHEST));
        // Clear only natural vegetation around the footprint so the cabin is not blocked by grass or flowers.
        for(int x=-1;x<=7;x++)for(int z=-1;z<=7;z++){
            final int fx=x,fz=z;
            for(int y=1;y<=7;y++){
                final int fy=y;
                placements.add(()->clearNaturalPlant(owner,minX+fx,minY+fy,minZ+fz));
            }
        }
        // Raised roof ridge and stepped eaves.
        for(int x=0;x<7;x++){
            final int fx=x;
            placements.add(()->placeOwned(owner,minX+fx,minY+4,minZ,Material.OAK_STAIRS));
            placements.add(()->placeOwned(owner,minX+fx,minY+4,minZ+6,Material.OAK_STAIRS));
            placements.add(()->placeOwned(owner,minX+fx,minY+5,minZ+1,Material.OAK_STAIRS));
            placements.add(()->placeOwned(owner,minX+fx,minY+5,minZ+5,Material.OAK_STAIRS));
            placements.add(()->placeOwned(owner,minX+fx,minY+6,minZ+2,Material.OAK_SLAB));
            placements.add(()->placeOwned(owner,minX+fx,minY+6,minZ+3,Material.OAK_SLAB));
            placements.add(()->placeOwned(owner,minX+fx,minY+6,minZ+4,Material.OAK_SLAB));
        }
        int built=0;
        for(java.util.function.BooleanSupplier placement:placements)if(placement.getAsBoolean())built++;
        if(built>0){
            for(Map.Entry<Material,Integer> entry:cost.entrySet())takeMaterial(owner,entry.getKey(),entry.getValue());
            addPetXp(owner,built*3L);drainEnergy(owner,35);
            owner.sendMessage(prefix()+color("&aSeu companheiro construiu uma cabana avançada 7x7 com estrutura, janelas e telhado."));
            emote(getPet(owner),"happy");
        }else owner.sendMessage(prefix()+color("&cNão há espaço livre ou permissão para construir aqui."));
    }

    private boolean placeOwned(Player owner,int x,int y,int z,Material material){
        Block block=owner.getWorld().getBlockAt(x,y,z);
        if((!block.getType().isAir()&&!block.isPassable()) || !claims.canBuildAt(owner,block.getLocation()))return false;
        block.setType(material,false);return true;
    }

    private boolean clearNaturalPlant(Player owner,int x,int y,int z){
        Block block=owner.getWorld().getBlockAt(x,y,z);
        if(!claims.canBuildAt(owner,block.getLocation()))return false;
        Material type=block.getType();
        String name=type.name();
        boolean plant=block.isPassable() && (name.contains("GRASS")||name.contains("FERN")
            ||name.contains("FLOWER")||name.contains("TULIP")||name.contains("ORCHID")
            ||name.contains("BUSH")||name.contains("SAPLING")||name.contains("VINE")
            ||name.contains("MOSS_CARPET")||type==Material.SNOW);
        if(!plant)return false;
        block.setType(Material.AIR,false);
        return true;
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
        // A energia é consumida gradualmente: uma expedição de 64 blocos comuns não deve parar no meio.
        double efficiency = 1.0 - Math.min(0.35, upgrade(owner, "explore") * 0.035);
        data.set(path(owner, "energy"), Math.max(0, energy(owner) - amount * efficiency));
    }

    private void recoverEnergy(Player owner, double amount) {
        // Capacidade ampliada e recuperação eficiente ao descansar.
        data.set(path(owner, "energy"), Math.min(100, energy(owner) + amount));
    }


    private void applyPetAbilities(Player owner, Mob pet, long now) {
        if (owner.getWorld() != pet.getWorld() || owner.getLocation().distanceSquared(pet.getLocation()) > 256) return;
        CombatManager combat = plugin.getCombatManager();
        if (combat != null && combat.isCombatTagged(owner)) { for(PotionEffectType type:petBuffTypes())owner.removePotionEffect(type); return; }
        List<String> abilities = isOwner(owner)
            ? new ArrayList<>(java.util.Arrays.asList(OWNER_FORMS))
            : new ArrayList<>(unlockedTypes(owner));
        if(isVip(owner) && !abilities.contains("WITHER"))abilities.add("WITHER");
        if(abilities.isEmpty())abilities.add(data.getString(path(owner, "pet-type"),pet.getType().name()));
        // Buffs de poção dos pets são permanentes. Não conceder Visão Noturna
        // nem Queda Lenta: esses efeitos foram explicitamente removidos.
        for (String ability : abilities) {
            String key=owner.getUniqueId()+":"+ability;
            long next=abilityCooldowns.getOrDefault(key,0L);
            if (now<next) continue;
            switch (ability) {
                case "ZOMBIE" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+10000L);
                }
                case "SKELETON" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+16000L);
                }
                case "SPIDER" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 0, true, false, true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+10000L);
                }
                case "WOLF" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+15000L);
                }
                case "FOX" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 1, true, false, true));
                    abilityCooldowns.put(key,now+14000L);
                }
                case "BEE" -> {
                    if (owner.getHealth()<owner.getMaxHealth()) owner.setHealth(Math.min(owner.getMaxHealth(),owner.getHealth()+2.0));
                    owner.getWorld().spawnParticle(Particle.HEART,owner.getLocation().add(0,1,0),3,0.4,0.5,0.4,0.02);
                    abilityCooldowns.put(key,now+14000L);
                }
                case "CREEPER" -> {
                    petAbilityPulse(owner,pet,5.0,3.0,false);
                    abilityCooldowns.put(key,now+22000L);
                }
                case "ALLAY" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.LUCK,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+16000L);
                }
                case "AXOLOTL" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+12000L);
                }
                case "TURTLE" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+18000L);
                }
                case "SNOW_GOLEM" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+16000L);
                }
                case "PANDA" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,Integer.MAX_VALUE,1,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+18000L);
                }
                case "SLIME" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST,Integer.MAX_VALUE,1,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+15000L);
                }
                case "MAGMA_CUBE" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+17000L);
                }
                case "HUSK" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+15000L);
                }
                case "CAT" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,Integer.MAX_VALUE,0,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.LUCK,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+15000L);
                }
                case "PHANTOM" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,Integer.MAX_VALUE,1,true,false,true));
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST,Integer.MAX_VALUE,0,true,false,true));
                    abilityCooldowns.put(key,now+16000L);
                }
                case "BLAZE" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+15000L);
                }
                case "IRON_GOLEM" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+16000L);
                }
                case "ENDERMAN" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 0, true, false, true));
                    abilityCooldowns.put(key,now+15000L);
                }
                case "WITHER" -> {
                    owner.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, Integer.MAX_VALUE, 0, true, false, true));
                    petAbilityPulse(owner,pet,5.5,3.0,true);
                    abilityCooldowns.put(key,now+20000L);
                }
            }
        }
    }

    /** A habilidade atinge somente monstros comuns: nunca jogadores, pets ou bosses. */
    private void petAbilityPulse(Player owner, Mob pet, double radius, double damage, boolean heavy) {
        Location center=owner.getLocation();
        for (Entity entity : center.getWorld().getNearbyEntities(center,radius,5,radius)) {
            if (!(entity instanceof Monster monster) || isPet(monster) || isForbidden(monster)) continue;
            monster.damage(damage,pet);
            Vector push=monster.getLocation().toVector().subtract(center.toVector());
            if (push.lengthSquared()>0.01) monster.setVelocity(push.normalize().multiply(heavy?0.9:0.55).setY(0.2));
            monster.getWorld().spawnParticle(Particle.CRIT,monster.getLocation().add(0,1,0),heavy?8:4,0.3,0.3,0.3,0.08);
        }
        owner.getWorld().spawnParticle(Particle.PORTAL,center.clone().add(0,1,0),heavy?24:14,1.0,0.6,1.0,0.08);
    }

    private void registerOwnerWarning(Player owner, Mob pet, boolean directHit) {
        // Não pune cliques acidentais: o companheiro nunca fica agressivo contra o dono.
    }

    private boolean isAngry(Player owner) {
        // Agressividade contra o próprio dono desativada: golpes acidentais nunca tornam o pet hostil.
        angryUntil.remove(owner.getUniqueId());
        data.set(path(owner,"anger-until"),0L);
        data.set(path(owner,"anger"),0);
        return false;
    }

    private void angryBehavior(Player owner, Mob pet, long now) {
        long angerEnd = Math.max(angryUntil.getOrDefault(owner.getUniqueId(), 0L),
            data.getLong(path(owner, "anger-until"), 0L));
        if (now >= angerEnd) {
            angryUntil.remove(owner.getUniqueId());
            data.set(path(owner, "anger-until"), 0L);
            data.set(path(owner, "anger-hit-done"), false);
            owner.sendMessage(prefix() + color("&aSeu companheiro se acalmou e voltou a confiar em você."));
            data.set(path(owner, "anger"), Math.max(0, data.getInt(path(owner, "anger"), 0) - 20));
            data.set(path(owner, "mode"), "FOLLOW");
            emote(pet, "curious");
            save();
            return;
        }
        // Irritado: não recebe ordens, não ataca e não causa dano.
        // Continua seguindo o dono e o menu continua acessível.
        data.set(path(owner, "mode"), "FOLLOW");
        follow(owner, pet);
        updateName(owner, pet);
    }

    private double armorPiecePoints(String material, double helmet, double chest, double legs, double boots) {
        if (material.endsWith("_HELMET")) return helmet;
        if (material.endsWith("_CHESTPLATE")) return chest;
        if (material.endsWith("_LEGGINGS")) return legs;
        if (material.endsWith("_BOOTS")) return boots;
        return 0.0;
    }

    private ChatColor outlineChatColor(Player owner) {
        String selected = data.getString(path(owner, "outline-color"), "AQUA");
        try {
            ChatColor color = ChatColor.valueOf(selected);
            return color.isColor() ? color : ChatColor.AQUA;
        } catch (IllegalArgumentException ex) {
            return ChatColor.AQUA;
        }
    }

    private void clearPetOutline(Mob pet) {
        if (pet == null || Bukkit.getScoreboardManager() == null) return;
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String entry = pet.getUniqueId().toString();
        Team team = board.getEntryTeam(entry);
        if (team != null && team.getName().startsWith("cpet")) {
            team.removeEntry(entry);
            if (team.getEntries().isEmpty()) team.unregister();
        }
    }

    private void applyPetOutline(Player owner, Mob pet, boolean enabled) {
        if (!enabled || "NONE".equalsIgnoreCase(data.getString(path(owner, "outline-color"), "AQUA"))) {
            pet.setGlowing(false);
            clearPetOutline(pet);
            return;
        }
        pet.setGlowing(true);
        if (Bukkit.getScoreboardManager() == null) return;
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String entry = pet.getUniqueId().toString();
        String teamName = "cpet" + entry.replace("-", "").substring(0, 12);
        Team current = board.getEntryTeam(entry);
        Team team = board.getTeam(teamName);
        if (current != null && current != team) {
            if (current.getName().startsWith("cpet")) current.removeEntry(entry);
            else return;
        }
        if (team == null) team = board.registerNewTeam(teamName);
        team.setColor(outlineChatColor(owner));
        team.addEntry(entry);
    }

    private void updateName(Player owner, Mob pet) {
        String suffix = isAngry(owner) ? " &c>:( "
            : energy(owner) < 18 ? " &7zZ"
            : mode(owner).equals("SLEEP") || mode(owner).equals("REST") ? " &bzZ"
            : mode(owner).equals("GUARD") ? " &c!" : " &a♥";
        String nameColor = switch (data.getString(path(owner, "name-color"), "WHITE")) {
            case "AQUA" -> "&b";case "DARK_AQUA" -> "&3";case "BLUE" -> "&9";
            case "DARK_PURPLE" -> "&5";case "GOLD" -> "&6";case "RED" -> "&c";
            case "GREEN" -> "&a";case "LIGHT_PURPLE" -> "&d";case "YELLOW" -> "&e";
            case "GRAY" -> "&7";default -> "&f";
        };
        pet.setCustomName(color("&8[&dPet&8] " + nameColor + name(owner) + suffix));
        pet.setCustomNameVisible(data.getBoolean(path(owner, "name-visible"), true));
        applyPetOutline(owner, pet, data.getBoolean(path(owner, "glowing"), false));
    }

    private void emote(Mob pet, String emote) {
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

    private void applyAura(Player owner, Mob pet) {
        String aura = data.getString(path(owner, "aura"), "NONE");
        Particle particle = switch (aura) {
            case "PURPLE" -> Particle.PORTAL;
            case "GOLD", "ORANGE" -> Particle.FLAME;
            case "BLUE" -> Particle.END_ROD;
            case "CYAN" -> Particle.ELECTRIC_SPARK;
            case "PINK", "RED" -> Particle.HEART;
            case "GREEN" -> Particle.HAPPY_VILLAGER;
            case "WHITE" -> Particle.CLOUD;
            case "SOUL" -> Particle.SOUL_FIRE_FLAME;
            default -> null;
        };
        if (particle != null) pet.getWorld().spawnParticle(particle, pet.getLocation().add(0, 1, 0), 2, 0.3, 0.45, 0.3, 0.01);
    }

    private boolean sunSensitivePet(Entity entity) {
        if (entity == null) return false;
        String type = entity.getType().name();
        return type.contains("ZOMBIE") || type.contains("SKELETON") || type.equals("STRAY")
            || type.equals("BOGGED") || type.equals("HUSK") || type.equals("PHANTOM");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void protectPetDamage(EntityDamageEvent event) {
        if (!isOwnedPet(event.getEntity())) return;
        if (!(event.getEntity() instanceof Mob pet)) return;
        if(pet.getType()==EntityType.AXOLOTL){
            pet.setRemainingAir(pet.getMaximumAir());
            if(event.getCause().name().equals("DRYOUT")){event.setCancelled(true);return;}
        }
        if (sunSensitivePet(pet) && (event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK
            || event.getCause() == EntityDamageEvent.DamageCause.FIRE)) {
            event.setCancelled(true);
            pet.setFireTicks(0);
            return;
        }
        if (event.isCancelled()) return;
        Player owner = ownerOf(pet);
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Player attacker = attackingPlayer(byEntity.getDamager());
            if (attacker != null && (owner == null || !attacker.equals(owner))) {
                event.setCancelled(true);
                return;
            }
            if (attacker != null && owner != null && attacker.equals(owner)) {
                event.setCancelled(true);
                if(attacker.isSneaking())openCosmetics(attacker);
                return;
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
        Entity petSource = isOwnedPet(damager) ? damager : null;
        if (petSource == null && damager instanceof Projectile projectile
            && projectile.getShooter() instanceof Entity shooter && isOwnedPet(shooter)) {
            petSource = shooter;
        }
        if (petSource != null && event.getEntity() instanceof Player) {
            event.setCancelled(true);
        }
    }

    private LivingEntity retaliationTarget(Player owner,Mob pet){
        UUID targetId=retaliationTargets.get(owner.getUniqueId());
        if(targetId==null)return null;
        Entity entity=Bukkit.getEntity(targetId);
        if(!(entity instanceof LivingEntity living)||!living.isValid()||living.isDead()
            ||living.getWorld()!=owner.getWorld()||living.getLocation().distanceSquared(owner.getLocation())>2304
            ||living instanceof Player||isForbidden(living)){
            retaliationTargets.remove(owner.getUniqueId());
            if(pet.getTarget()==entity)pet.setTarget(null);
            return null;
        }
        return living;
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void defendOwnerFromMobs(EntityDamageByEntityEvent event){
        if(!(event.getEntity() instanceof Player owner))return;
        Entity source=event.getDamager();
        if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;
        if(!(source instanceof LivingEntity attacker)||source instanceof Player||source.equals(owner)
            ||isOwnedPet(source)||isForbidden(source))return;
        Mob pet=getPet(owner);
        if(pet==null||!pet.isValid()||pet.isDead()||pet.getWorld()!=owner.getWorld())return;
        if(pet.getType()==EntityType.AXOLOTL)return;
        retaliationTargets.put(owner.getUniqueId(),attacker.getUniqueId());
        pet.setAI(true);pet.setAware(true);pet.setTarget(attacker);
        long now=System.currentTimeMillis();
        if(pet.getLocation().distanceSquared(attacker.getLocation())<=9.0){
            attack(owner,pet,attacker,now);
            cooldowns.put(owner.getUniqueId(),now+1200L);
        }else movePetTo(pet,attacker.getLocation(),1.3);
    }

    private java.util.Set<PotionEffectType> petBuffTypes(){
        return java.util.Set.of(PotionEffectType.REGENERATION,PotionEffectType.HASTE,PotionEffectType.SPEED,
            PotionEffectType.JUMP_BOOST,PotionEffectType.STRENGTH,PotionEffectType.FIRE_RESISTANCE,
            PotionEffectType.RESISTANCE,PotionEffectType.WATER_BREATHING,PotionEffectType.DOLPHINS_GRACE,
            PotionEffectType.ABSORPTION,PotionEffectType.LUCK);
    }

    public void onCombatStarted(Player owner){
        if(owner==null)return;
        for(PotionEffectType type:petBuffTypes())owner.removePotionEffect(type);
        String prefix=owner.getUniqueId()+":";
        abilityCooldowns.keySet().removeIf(key->key.startsWith(prefix));
    }

    public void onCombatEnded(Player owner){
        if(owner==null||!owner.isOnline())return;
        Mob pet=getPet(owner);
        if(pet!=null)applyPetAbilities(owner,pet,System.currentTimeMillis());
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void noPetTargets(EntityTargetEvent event) {
        if (!isOwnedPet(event.getEntity())) return;
        Entity target=event.getTarget();
        Player owner=ownerOf(event.getEntity());
        boolean retaliation=target!=null&&owner!=null&&target.getUniqueId().equals(retaliationTargets.get(owner.getUniqueId()));
        boolean selectedHuntTarget = owner != null && mode(owner).equals("HUNT") && target instanceof LivingEntity
            && target.getType().name().equalsIgnoreCase(data.getString(path(owner,"work-target"),""));
        if (selectedHuntTarget) return;
        // Nenhuma espécie escolhe alvos por conta própria; só reage ao mob que atacou o dono.
        if(target!=null&&(!retaliation || target instanceof Player || isForbidden(target) || target.equals(owner))){
            event.setCancelled(true);
            if(event.getEntity() instanceof Mob mob && mob.getTarget()==target)mob.setTarget(null);
        }
    }

    private boolean petProjectile(Entity entity){
        return entity instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter && isOwnedPet(shooter);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void absoluteOwnerProtection(EntityDamageByEntityEvent event) {
        Entity source=event.getDamager();
        if(source instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter)source=shooter;
        if(!isOwnedPet(source)||!(event.getEntity() instanceof Player victim))return;
        String raw=ownerId(source);
        if(raw!=null&&raw.equals(victim.getUniqueId().toString()))event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void preventPetExplosion(ExplosionPrimeEvent event) {
        if (isPet(event.getEntity())||petProjectile(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void clearPetExplosionBlocks(EntityExplodeEvent event){
        if(isPet(event.getEntity())||petProjectile(event.getEntity())){
            event.blockList().clear();event.setYield(0.0f);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void preventPetBlockChanges(EntityChangeBlockEvent event){
        if(isPet(event.getEntity()))event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void preventPetBlockFormation(EntityBlockFormEvent event){
        if(isPet(event.getEntity()))event.setCancelled(true);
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
        Mob pet = getPet(owner);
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
        Mob pet = active.get(id);
        if (pet != null && pet.isValid()) pet.setVelocity(new Vector(0, 0, 0));
        ownerHits.remove(id);
        retaliationTargets.remove(id);
        cooldowns.remove(id);
        maceCooldowns.remove(id);
        sonicCooldowns.remove(id);
        wanderAt.remove(id);
        angryUntil.remove(id);
        BukkitTask task = slamTasks.remove(id);
        if (task != null) task.cancel();
        restoreTunnel(event.getPlayer());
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
