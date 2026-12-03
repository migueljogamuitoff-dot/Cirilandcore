package br.com.ciriland.core;

import java.util.concurrent.ThreadLocalRandom;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

public final class CirilandCore extends JavaPlugin implements Listener {
    private EconomyMarketKits economyMarketKits;
    private ClaimsManager claimsManager;
    private WorkOrderManager workOrderManager;
    private RentalManager rentalManager;
    private LobbyWorldGenerator lobbyWorldGenerator;
    private ProgressionManager progressionManager;
    private BagManager bagManager;
    private PetManager petManager;
    private ClanManager clanManager;
    private AuctionHouseManager auctionHouseManager;
    private VirtualEnderChestManager virtualEnderChestManager;
    private SpawnerManager spawnerManager;
    private CombatManager combatManager;
    private PvpRegionManager pvpRegionManager;
    private HomeManager homeManager;
    private EnchantManager enchantManager;
    private TpaManager tpaManager;
    private FurnaceCraftManager furnaceCraftManager;
    private StaffToolsManager staffToolsManager;
    private ChunkLoaderManager chunkLoaderManager;
    private ServerMaintenanceManager maintenanceManager;
    private File playerRegistryFile;
    private YamlConfiguration playerRegistry;
    private final java.util.Set<String> processingStoreDeliveries = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final String RTP_TITLE = color("&8✦ &5The World SMP &8- &dEscolha seu destino");
    private static final String MENU_TAG = color("&0CIRILAND_RTP");

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ensureStoreConfigDefaults();
        loadPlayerRegistry();
        syncKnownOfflinePlayers();
        Bukkit.getScheduler().runTaskAsynchronously(this, this::syncRegisteredPlayers);
        // Reenvia periodicamente os jogadores salvos, inclusive offline.
        // Se a API estiver indisponível ou o token ainda não estiver configurado,
        // a próxima tentativa recupera a sincronização sem exigir novo login.
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::syncRegisteredPlayers, 6000L, 6000L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollStoreDeliveries, 200L, 200L);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(new WorldRulesListener(this), this);
        Bukkit.getPluginManager().registerEvents(new SecurityListener(this), this);
        staffToolsManager = new StaffToolsManager(this);
        Bukkit.getPluginManager().registerEvents(staffToolsManager, this);
        combatManager = new CombatManager(this);
        tpaManager = new TpaManager(this);
        Bukkit.getPluginManager().registerEvents(tpaManager, this);
        homeManager = new HomeManager(this);
        enchantManager = new EnchantManager(this);
        Bukkit.getPluginManager().registerEvents(homeManager, this);
        Bukkit.getPluginManager().registerEvents(combatManager, this);
        Bukkit.getPluginManager().registerEvents(new CirilandScoreboard(this), this);
        economyMarketKits = new EconomyMarketKits(this);
        Bukkit.getPluginManager().registerEvents(economyMarketKits, this);
        furnaceCraftManager = new FurnaceCraftManager(this, economyMarketKits);
        Bukkit.getPluginManager().registerEvents(furnaceCraftManager, this);
        spawnerManager = new SpawnerManager(this, economyMarketKits);
        economyMarketKits.setSpawnerManager(spawnerManager);
        Bukkit.getPluginManager().registerEvents(spawnerManager, this);
        auctionHouseManager = new AuctionHouseManager(this, economyMarketKits);
        virtualEnderChestManager = new VirtualEnderChestManager(this);
        Bukkit.getPluginManager().registerEvents(auctionHouseManager, this);
        Bukkit.getPluginManager().registerEvents(virtualEnderChestManager, this);
        claimsManager = new ClaimsManager(this);
        chunkLoaderManager = new ChunkLoaderManager(this, claimsManager);
        workOrderManager = new WorkOrderManager(this, claimsManager);
        claimsManager.setWorkOrderManager(workOrderManager);
        rentalManager = new RentalManager(this, economyMarketKits, claimsManager);
        Bukkit.getPluginManager().registerEvents(workOrderManager, this);
        Bukkit.getPluginManager().registerEvents(rentalManager, this);
        progressionManager = new ProgressionManager(this);
        pvpRegionManager = new PvpRegionManager(this);
        Bukkit.getPluginManager().registerEvents(pvpRegionManager, this);
        bagManager = new BagManager(this);
        Bukkit.getPluginManager().registerEvents(bagManager, this);
        maintenanceManager = new ServerMaintenanceManager(this);
        Bukkit.getPluginManager().registerEvents(maintenanceManager, this);
        petManager = new PetManager(this, claimsManager);
        clanManager = new ClanManager(this);
        Bukkit.getPluginManager().registerEvents(clanManager, this);
        Bukkit.getPluginManager().registerEvents(progressionManager, this);
        Bukkit.getPluginManager().registerEvents(petManager, this);
        lobbyWorldGenerator = new LobbyWorldGenerator(this);
        Bukkit.getPluginManager().registerEvents(claimsManager, this);
        getLogger().info("The World SMP Core ativado.");
    }

    @Override
    public void onDisable() {
        if (petManager != null) petManager.shutdown();
        if (maintenanceManager != null) maintenanceManager.shutdown();
        if (staffToolsManager != null) staffToolsManager.shutdown();
        if (chunkLoaderManager != null) chunkLoaderManager.shutdown();
        if (virtualEnderChestManager != null) virtualEnderChestManager.saveAllOpen();
        if (furnaceCraftManager != null) furnaceCraftManager.shutdown();
        if (combatManager != null) combatManager.shutdown();
        if (tpaManager != null) tpaManager.shutdown();
        if (rentalManager != null) rentalManager.shutdown();
        getLogger().info("The World SMP Core desativado.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("pvp")) {
            if (!(sender instanceof Player player)) { sender.sendMessage(message("player-only")); return true; }
            return pvpRegionManager != null && pvpRegionManager.command(player, args);
        }
        if(command.getName().equalsIgnoreCase("varredura")) {
            boolean authorized=sender.isOp()||sender.hasPermission("ciriland.admin")
                ||(sender instanceof Player player && progressionManager!=null && progressionManager.isServerOwner(player));
            if(!authorized){sender.sendMessage(prefix()+color("&cSomente a equipe autorizada pode iniciar a varredura."));return true;}
            if(maintenanceManager==null||!maintenanceManager.startManualScan(sender))
                sender.sendMessage(prefix()+color("&eUma varredura já está em andamento."));
            return true;
        }
        String name = command.getName().toLowerCase(java.util.Locale.ROOT);
        String usedLabel = label.toLowerCase(java.util.Locale.ROOT);
        if ((name.equals("rankgive") || name.equals("give") || usedLabel.equals("give") || usedLabel.equals("givekit"))
            && args.length > 0 && args[0].equalsIgnoreCase("level")) return handleGiveLevel(sender,args);
        if ((name.equals("rankgive") || name.equals("give") || usedLabel.equals("give") || usedLabel.equals("givekit"))
            && args.length > 1 && args[0].equalsIgnoreCase("pet") && args[1].equalsIgnoreCase("level"))
            return handleGivePetLevel(sender,args);
        if (sender instanceof Player player && furnaceCraftManager != null
            && (name.equals("craft") || name.equals("fornalha")))
            return furnaceCraftManager.command(player, name);
        if (sender instanceof Player player && tpaManager != null
            && java.util.Set.of("tpa","tpaccept","tpdeny","tpacancel").contains(name))
            return tpaManager.command(player, name, args);
        if (sender instanceof Player player && enchantManager != null && name.equals("encantar")) return enchantManager.command(player);
        if (sender instanceof Player player && homeManager != null && (name.equals("home") || name.equals("sethome")))
            return homeManager.command(player, usedLabel, args);
        if (sender instanceof Player player && virtualEnderChestManager != null
            && (name.equals("enderchest") || usedLabel.equals("enderchest")
                || usedLabel.equals("ec") || usedLabel.equals("echest") || usedLabel.equals("endc")))
            return virtualEnderChestManager.command(player, args);
        if (sender instanceof Player player && auctionHouseManager != null
            && (name.equals("mercado") || usedLabel.equals("mercado")
                || usedLabel.equals("ah") || usedLabel.equals("auctionhouse")))
            return auctionHouseManager.command(player, args);
        if (sender instanceof Player player && staffToolsManager != null
            && (name.equals("x-ray") || name.equals("xray") || name.equals("report") || name.equals("reports"))
            && staffToolsManager.command(player, name, args)) return true;
        if (sender instanceof Player player && progressionManager != null
            && progressionManager.command(player, name)) return true;
        if (sender instanceof Player player && bagManager != null && name.equals("bag"))
            return bagManager.command(player, args);
        if (sender instanceof Player player && petManager != null && name.equals("pet"))
            return petManager.command(player, args);
        if (sender instanceof Player player && clanManager != null && name.equals("clan"))
            return clanManager.command(player, args);
        if (sender instanceof Player player && chunkLoaderManager != null
            && (name.equals("set") || name.equals("unset") || name.equals("chunkloader")))
            return chunkLoaderManager.command(player, name, args);
        if (name.equals("terreno")) {
            if (!(sender instanceof Player player)) { sender.sendMessage(message("player-only")); return true; }
            return claimsManager.command(player, args);
        }
        if (name.equals("obra")) {
            if (!(sender instanceof Player player)) { sender.sendMessage(message("player-only")); return true; }
            return workOrderManager.command(player, args);
        }
        if (name.equals("aluguel")) {
            if (!(sender instanceof Player player)) { sender.sendMessage(message("player-only")); return true; }
            return rentalManager.command(player, args);
        }
        if (economyMarketKits != null && economyMarketKits.command(sender, command, label, args)) return true;

        if (name.equals("vincular")) {
            if (!(sender instanceof Player player)) { sender.sendMessage(message("player-only")); return true; }
            if (args.length != 1 || !args[0].matches("[0-9]{6}")) {
                player.sendMessage(prefix() + color("&eUse: /vincular <código de 6 números>"));
                return true;
            }
            confirmStoreLink(player, args[0]);
            return true;
        }
        if (name.equals("ciriland")) {
            return handleAdmin(sender, args);
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(message("player-only"));
            return true;
        }

        switch (name) {
            case "spawn" -> teleportToConfiguredSpawn(player, "main-lobby");
            case "netherlobby" -> teleportToConfiguredSpawn(player, "nether-lobby");
            case "endlobby" -> teleportToConfiguredSpawn(player, "end-lobby");
            case "rtp" -> openRtpMenu(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean handleGiveLevel(CommandSender sender, String[] args) {
        boolean authorized=sender.hasPermission("ciriland.admin") || sender.isOp()
            || (sender instanceof Player player && progressionManager!=null && progressionManager.isServerOwner(player));
        if(!authorized){sender.sendMessage(prefix()+color("&cSomente o dono ou um administrador pode definir levels."));return true;}
        Player target;String skill=null;String rawLevel;
        if(args.length==2 && sender instanceof Player self){
            target=self;rawLevel=args[1];
        }else if(args.length==3){
            target=Bukkit.getPlayerExact(args[1]);rawLevel=args[2];
        }else if(args.length==4){
            target=Bukkit.getPlayerExact(args[1]);skill=normalizeJobSkill(args[2]);rawLevel=args[3];
            if(skill==null && !args[2].equalsIgnoreCase("geral") && !args[2].equalsIgnoreCase("all") && !args[2].equalsIgnoreCase("todos")){
                sender.sendMessage(prefix()+color("&cTrabalho inválido. Use mineração, combate, lenhador, pesca, agricultura ou geral."));return true;
            }
        }else{
            sender.sendMessage(prefix()+color("&eUse: /give level <nível> | /give level <jogador> <nível> | /give level <jogador> <trabalho> <nível>"));return true;
        }
        if(target==null){sender.sendMessage(prefix()+color("&cJogador não encontrado. Ele precisa estar online."));return true;}
        int level;
        if(rawLevel.equalsIgnoreCase("all") || rawLevel.equalsIgnoreCase("max")) level=100;
        else try{level=Integer.parseInt(rawLevel);}catch(NumberFormatException ex){sender.sendMessage(prefix()+color("&cUse um nível de 1 a 100 ou all."));return true;}
        if(level<1 || level>100){sender.sendMessage(prefix()+color("&cO nível permitido vai de 1 a 100 ou all."));return true;}
        if(progressionManager==null || !progressionManager.setLevelsForTesting(target,skill,level)){
            sender.sendMessage(prefix()+color("&cNão foi possível alterar a progressão deste jogador."));return true;
        }
        if(!sender.equals(target))sender.sendMessage(prefix()+color("&aProgressão de &f"+target.getName()+" &aatualizada para o nível &e"+level+"&a."));
        return true;
    }


    private boolean handleGivePetLevel(CommandSender sender,String[] args) {
        boolean authorized=sender.hasPermission("ciriland.admin") || sender.isOp()
            || (sender instanceof Player player && progressionManager!=null && progressionManager.isServerOwner(player));
        if(!authorized){sender.sendMessage(prefix()+color("&cSomente o dono ou um administrador pode definir levels de pets."));return true;}
        Player target;String raw;
        if(args.length==3 && sender instanceof Player self){target=self;raw=args[2];}
        else if(args.length==4){target=Bukkit.getPlayerExact(args[2]);raw=args[3];}
        else {sender.sendMessage(prefix()+color("&eUse: /give pet level <nível|all> ou /give pet level <jogador> <nível|all>"));return true;}
        if(target==null){sender.sendMessage(prefix()+color("&cJogador não encontrado. Ele precisa estar online."));return true;}
        int level;
        if(raw.equalsIgnoreCase("all")||raw.equalsIgnoreCase("max"))level=100;
        else try{level=Integer.parseInt(raw);}catch(NumberFormatException ex){sender.sendMessage(prefix()+color("&cUse um nível de 1 a 100 ou all."));return true;}
        if(level<1||level>100){sender.sendMessage(prefix()+color("&cO nível permitido vai de 1 a 100 ou all."));return true;}
        if(petManager==null||!petManager.setPetLevelForTesting(target,level)){sender.sendMessage(prefix()+color("&cNão foi possível alterar o nível do pet."));return true;}
        sender.sendMessage(prefix()+color("&aPet de &f"+target.getName()+" &aatualizado para o nível &e"+level+"&a."));
        if(!sender.equals(target))target.sendMessage(prefix()+color("&aSeu pet recebeu nível &e"+level+"&a."));
        return true;
    }

    private String normalizeJobSkill(String raw) {
        return switch(raw.toLowerCase(java.util.Locale.ROOT)){
            case "mining","mineracao","mineração","mina" -> "MINING";
            case "combat","combate" -> "COMBAT";
            case "woodcutting","madeira","lenhador" -> "WOODCUTTING";
            case "fishing","pesca" -> "FISHING";
            case "farming","agricultura","fazenda" -> "FARMING";
            case "geral","all","todos" -> null;
            default -> null;
        };
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        boolean namedAdmin = sender instanceof Player player
            && (player.getName().equalsIgnoreCase("Cirilo01") || player.getName().equalsIgnoreCase("Maedocirilo01") || player.getName().equalsIgnoreCase("DreamPvP3617"));
        if (!namedAdmin && !sender.hasPermission("ciriland.admin")) {
            sender.sendMessage(message("no-permission"));
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("regenerarlobbies")) {
            sender.sendMessage(prefix() + color("&eCriando novos lobbies melhorados. Os mundos antigos serão preservados..."));
            int created = lobbyWorldGenerator.regenerateFresh();
            sender.sendMessage(prefix() + color("&aNovos lobbies gerados: &f" + created + "&a. Os comandos agora apontam para os novos mundos."));
            if (sender instanceof Player player) {
                teleportToConfiguredSpawn(player, "main-lobby");
            }
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("exportlobbies")) {
            lobbyWorldGenerator.exportWorlds(sender);
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("gerarlobbies")) {
            sender.sendMessage(prefix() + color("&eCriando somente os lobbies que ainda não existem..."));
            int created = lobbyWorldGenerator.generateMissing();
            sender.sendMessage(prefix() + color("&aProcesso concluído. Mundos novos gerados: &f" + created
                + "&a. Mundos já existentes foram preservados."));
            return true;
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("jogadores")) {
            int page = 1;
            if (args.length >= 2) {
                try { page = Math.max(1, Integer.parseInt(args[1])); }
                catch (NumberFormatException ex) {
                    sender.sendMessage(prefix() + color("&cInforme um número de página válido."));
                    return true;
                }
            }
            showRegisteredPlayers(sender, page);
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("jogador")) {
            showRegisteredPlayer(sender, args[1]);
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage(prefix() + color("&aConfiguracao recarregada."));
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("setspawn")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(message("player-only"));
                return true;
            }

            String key = switch (args[1].toLowerCase()) {
                case "principal", "main", "lobby" -> "main-lobby";
                case "nether" -> "nether-lobby";
                case "end" -> "end-lobby";
                default -> null;
            };

            if (key == null) {
                sender.sendMessage(prefix() + color("&cUse: /theworld setspawn <principal|nether|end>"));
                return true;
            }

            saveSpawn(key, player.getLocation());
            sender.sendMessage(prefix() + color("&aSpawn de &f" + key + " &asalvo neste local."));
            return true;
        }

        sender.sendMessage(prefix() + color("&eComandos:"));
        sender.sendMessage(color("&f/theworld setspawn <principal|nether|end>"));
        sender.sendMessage(color("&f/theworld reload"));
        sender.sendMessage(color("&f/theworld jogadores [pagina]"));
        sender.sendMessage(color("&f/theworld jogador <nick>"));
        sender.sendMessage(color("&f/theworld gerarlobbies"));
        sender.sendMessage(color("&f/theworld exportlobbies"));
        return true;
    }

    private void saveSpawn(String key, Location location) {
        String path = "spawns." + key;
        getConfig().set(path + ".set", true);
        getConfig().set(path + ".x", location.getX());
        getConfig().set(path + ".y", location.getY());
        getConfig().set(path + ".z", location.getZ());
        getConfig().set(path + ".yaw", location.getYaw());
        getConfig().set(path + ".pitch", location.getPitch());
        getConfig().set("worlds." + key, location.getWorld().getName());
        saveConfig();
    }

    private void teleportToConfiguredSpawn(Player player, String key) {
        if (combatManager != null && combatManager.isInCombat(player)) {
            player.sendMessage(prefix() + color("&cVocê não pode usar teleporte durante o combate."));
            return;
        }
        String worldName = getConfig().getString("worlds." + key, "");
        World world = Bukkit.getWorld(worldName);

        if (world == null) {
            player.sendMessage(message("world-not-found").replace("%world%", worldName));
            return;
        }

        String path = "spawns." + key;
        Location target;
        if (getConfig().getBoolean(path + ".set", false)) {
            target = new Location(
                world,
                getConfig().getDouble(path + ".x"),
                getConfig().getDouble(path + ".y"),
                getConfig().getDouble(path + ".z"),
                (float) getConfig().getDouble(path + ".yaw"),
                (float) getConfig().getDouble(path + ".pitch")
            );
        } else {
            target = world.getSpawnLocation();
            player.sendMessage(message("spawn-not-set"));
        }

        player.teleportAsync(target);
        player.sendMessage(message("teleporting"));
    }

    public void openRtpMenuFromLobby(Player player) {
        openRtpMenu(player);
    }

    private void openRtpMenu(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 27, RTP_TITLE);
        inventory.setItem(4, menuItem(Material.COMPASS, "&d&lTELEPORTE ALEATÓRIO",
            "&7Escolha o mundo para explorar", "&8O servidor procura um local seguro."));
        inventory.setItem(11, rtpWorldItem("survival", Material.GRASS_BLOCK, "&a&lSURVIVAL"));
        inventory.setItem(13, rtpWorldItem("nether", Material.NETHERRACK, "&c&lNETHER"));
        inventory.setItem(15, rtpWorldItem("end", Material.END_STONE, "&d&lTHE END"));
        ItemStack filler = menuItem(Material.GRAY_STAINED_GLASS_PANE, "&r", "&8The World SMP");
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            int row = slot / 9, col = slot % 9;
            if ((row == 0 || row == 2 || col == 0 || col == 8) && inventory.getItem(slot) == null)
                inventory.setItem(slot, filler);
        }
        inventory.setItem(22, menuItem(Material.BARRIER, "&cFechar", "&7Fechar este menu"));
        player.openInventory(inventory);
    }

    private ItemStack rtpWorldItem(String key, Material icon, String title) {
        String worldName = getConfig().getString("worlds." + key, "");
        World world = Bukkit.getWorld(worldName);
        boolean enabled = getConfig().getBoolean("rtp.worlds." + key, true) && world != null;
        String terrain = key.equals("survival") ? "&aAtivado" : "&cDesativado";
        String pvp = world != null && world.getPVP() ? "&cAtivado" : "&aDesativado";
        boolean mobs = world != null && Boolean.TRUE.equals(world.getGameRuleValue(GameRule.DO_MOB_SPAWNING));
        String monsters = mobs ? "&aAtivado" : "&cDesativado";
        java.util.List<String> lore = new java.util.ArrayList<>();
        lore.add(enabled ? "&aDisponível para RTP" : "&cDestino indisponível");
        lore.add("&8────────────");
        lore.add("&7World: &f" + (world == null ? worldName : world.getName()));
        lore.add("&7Terrenos: " + terrain);
        lore.add("&7PVP: " + pvp);
        lore.add("&7Monstros: " + monsters);
        if (key.equals("survival")) {
            lore.add("&7Construção: &aPermitida nas áreas livres");
            lore.add("&8Proteções de terreno ativas neste mundo");
        } else if (key.equals("nether")) {
            lore.add("&7Terrenos: &cNão disponíveis aqui");
            lore.add("&cCuidado com lava, fogo e quedas");
            lore.add("&7Camas explodem neste mundo");
        } else {
            lore.add("&7Terrenos: &cNão disponíveis aqui");
            lore.add("&cCuidado com o vazio e as ilhas");
            lore.add("&7O dragão pode estar ativo");
        }
        lore.add("&eClique para iniciar o RTP");
        lore.add(MENU_TAG);
        ItemStack item = new ItemStack(icon);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(title));
        meta.setLore(lore.stream().map(CirilandCore::color).toList());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack menuItem(Material material, String title, String... descriptions) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(title));
        java.util.List<String> lore = new java.util.ArrayList<>();
        for (String description : descriptions) lore.add(color(description));
        lore.add(MENU_TAG);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void loadPlayerRegistry() {
        playerRegistryFile = new File(getDataFolder(), "players.yml");
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().severe("Não foi possível criar a pasta de dados para o registro de jogadores.");
        }
        playerRegistry = playerRegistryFile.exists()
            ? YamlConfiguration.loadConfiguration(playerRegistryFile)
            : new YamlConfiguration();
    }

    private void recordPlayer(Player player) {
        if (playerRegistry == null) loadPlayerRegistry();
        String path = "players." + player.getUniqueId();
        long now = System.currentTimeMillis();
        if (!playerRegistry.contains(path + ".first-seen")) {
            playerRegistry.set(path + ".first-seen", now);
        }
        playerRegistry.set(path + ".name", player.getName());
        playerRegistry.set(path + ".last-seen", now);
        playerRegistry.set(path + ".uuid", player.getUniqueId().toString());
        try {
            playerRegistry.save(playerRegistryFile);
        } catch (IOException ex) {
            getLogger().severe("Falha ao salvar o registro de jogadores: " + ex.getMessage());
        }
        // Sincroniza imediatamente cada entrada, não apenas os jogadores já conhecidos
        // no momento em que o plugin inicia.
        final String playerId = player.getUniqueId().toString();
        final String playerName = player.getName();
        Bukkit.getScheduler().runTaskAsynchronously(this, () ->
            sendPlayerToStore(playerId, playerName, 
                playerRegistry.getLong(path + ".first-seen", now), now));
    }

    private void syncKnownOfflinePlayers() {
        if (playerRegistry == null) loadPlayerRegistry();
        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            String name = offline.getName();
            if (name == null || !name.matches("[A-Za-z0-9_.]{3,20}")) continue;
            String id = offline.getUniqueId().toString();
            String path = "players." + id;
            long first = offline.getFirstPlayed() > 0 ? offline.getFirstPlayed() : System.currentTimeMillis();
            long last = offline.getLastPlayed() > 0 ? offline.getLastPlayed() : first;
            if (!playerRegistry.contains(path + ".first-seen")) playerRegistry.set(path + ".first-seen", first);
            if (last >= playerRegistry.getLong(path + ".last-seen", 0L)) {
                playerRegistry.set(path + ".name", name);
                playerRegistry.set(path + ".last-seen", last);
                playerRegistry.set(path + ".uuid", id);
            }
        }
        try { playerRegistry.save(playerRegistryFile); }
        catch (IOException ex) { getLogger().warning("Não foi possível atualizar o cache de jogadores antigos: " + ex.getMessage()); }
    }

    private void syncRegisteredPlayers() {
        if (playerRegistry == null || playerRegistry.getConfigurationSection("players") == null) return;
        for (String id : playerRegistry.getConfigurationSection("players").getKeys(false)) {
            String name = playerRegistry.getString("players." + id + ".name", "");
            if (name.isBlank()) continue;
            sendPlayerToStore(id, name,
                playerRegistry.getLong("players." + id + ".first-seen", System.currentTimeMillis()),
                playerRegistry.getLong("players." + id + ".last-seen", System.currentTimeMillis()));
        }
    }

    private void ensureStoreConfigDefaults() {
        boolean changed = false;
        if (!getConfig().contains("store.api-url")) {
            getConfig().set("store.api-url", "https://the-world-smp-auth-production.up.railway.app");
            changed = true;
        }
        if (!getConfig().contains("store.api-token")) {
            getConfig().set("store.api-token", "");
            changed = true;
        }
        if (changed) saveConfig();
    }

    private boolean storeConfigured() {
        return !getConfig().getString("store.api-url", "").isBlank()
            && !getConfig().getString("store.api-token", "").isBlank();
    }

    private HttpClient storeHttp() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    }

    private HttpRequest.Builder storeRequest(String path) {
        return HttpRequest.newBuilder()
            .uri(URI.create(getConfig().getString("store.api-url", "https://the-world-smp-auth-production.up.railway.app") + path))
            .timeout(Duration.ofSeconds(12))
            .header("Authorization", "Bearer " + getConfig().getString("store.api-token", ""))
            .header("Content-Type", "application/json");
    }

    private void sendPlayerToStore(String uuid, String name, long firstSeen, long lastSeen) {
        if (!storeConfigured()) return;
        String body = "{\"uuid\":\"" + uuid + "\",\"name\":\"" + name
            + "\",\"firstSeen\":" + firstSeen + ",\"lastSeen\":" + lastSeen + "}";
        try {
            HttpResponse<String> response = storeHttp().send(
                storeRequest("/api/server/players").POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(),
                HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300)
                getLogger().warning("Falha ao sincronizar jogador com a loja. HTTP " + response.statusCode());
        } catch (Exception ex) {
            getLogger().warning("Não foi possível sincronizar jogador com a loja: " + ex.getMessage());
        }
    }

    private void confirmStoreLink(Player player, String code) {
        if (!storeConfigured()) {
            player.sendMessage(prefix() + color("&cA integração da loja ainda não foi configurada neste servidor."));
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            String body = "{\"code\":\"" + code + "\",\"uuid\":\"" + player.getUniqueId() + "\"}";
            String result = "";
            int status = 0;
            try {
                HttpResponse<String> response = storeHttp().send(
                    storeRequest("/api/server/link/confirm").POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString());
                status = response.statusCode();
                result = response.body();
            } catch (Exception ex) {
                getLogger().warning("Falha na verificação de conta da loja: " + ex.getMessage());
            }
            final int httpStatus = status;
            final String responseBody = result;
            Bukkit.getScheduler().runTask(this, () -> {
                if (!player.isOnline()) return;
                if (httpStatus >= 200 && httpStatus < 300 && responseBody.contains("\"ok\":true")) {
                    player.sendMessage(prefix() + color("&aConta Minecraft vinculada com sucesso à loja oficial!"));
                } else if (httpStatus == 400) {
                    player.sendMessage(prefix() + color("&cCódigo inválido ou expirado. Gere outro na loja."));
                } else if (httpStatus == 409) {
                    player.sendMessage(prefix() + color("&cEsta conta da loja já está vinculada a outro jogador."));
                } else {
                    player.sendMessage(prefix() + color("&cNão foi possível confirmar agora. Tente novamente."));
                }
            });
        });
    }

    private void pollStoreDeliveries() {
        if (!storeConfigured()) return;
        try {
            HttpResponse<String> response = storeHttp().send(
                storeRequest("/api/server/deliveries").GET().build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return;
            Matcher objects = Pattern.compile("\\\\{[^{}]*\\\\}").matcher(response.body());
            while (objects.find()) {
                String item = objects.group();
                String id = jsonField(item, "id");
                String name = jsonField(item, "playerName");
                String rank = jsonField(item, "rank");
                String duration = jsonField(item, "duration");
                if (id.isBlank() || !name.matches("[A-Za-z0-9_.]{3,20}")
                    || !(rank.equals("vip") || rank.equals("supervip"))
                    || !duration.matches("[0-9]+[dhm]") || !processingStoreDeliveries.add(id)) continue;
                Bukkit.getScheduler().runTask(this, () -> processStoreDelivery(id, name, rank, duration));
            }
        } catch (Exception ex) {
            getLogger().warning("Falha ao consultar entregas da loja: " + ex.getMessage());
        }
    }

    private void processStoreDelivery(String id, String name, String rank, String duration) {
        Player online = Bukkit.getPlayerExact(name);
        if (online == null) {
            processingStoreDeliveries.remove(id);
            return;
        }
        boolean accepted = Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
            "rankgive cargo " + rank + " " + duration + " " + name);
        if (accepted) acknowledgeDelivery(id);
        else processingStoreDeliveries.remove(id);
    }

    private String jsonField(String json, String field) {
        String key = "\"" + field + "\":\"";
        int start = json.indexOf(key);
        if (start < 0) return "";
        start += key.length();
        int end = json.indexOf('"', start);
        return end < 0 ? "" : json.substring(start, end);
    }

    private void acknowledgeDelivery(String id) {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                HttpResponse<String> response = storeHttp().send(
                    storeRequest("/api/server/deliveries/" + java.net.URLEncoder.encode(id, StandardCharsets.UTF_8) + "/ack")
                        .POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) getLogger().warning("Não foi possível confirmar entrega " + id);
            } catch (Exception ex) {
                getLogger().warning("Falha ao confirmar entrega da loja: " + ex.getMessage());
            } finally {
                processingStoreDeliveries.remove(id);
            }
        });
    }

    private void showRegisteredPlayers(CommandSender sender, int page) {
        if (playerRegistry == null) loadPlayerRegistry();
        java.util.List<String> ids = new java.util.ArrayList<>(playerRegistry.getConfigurationSection("players") == null
            ? java.util.Set.of() : playerRegistry.getConfigurationSection("players").getKeys(false));
        ids.sort((a, b) -> Long.compare(
            playerRegistry.getLong("players." + b + ".last-seen"),
            playerRegistry.getLong("players." + a + ".last-seen")));
        int perPage = 10;
        int totalPages = Math.max(1, (ids.size() + perPage - 1) / perPage);
        if (page > totalPages) page = totalPages;
        sender.sendMessage(prefix() + color("&d&lJOGADORES REGISTRADOS &7(" + ids.size() + ")"));
        if (ids.isEmpty()) {
            sender.sendMessage(prefix() + color("&7Nenhum jogador registrado ainda."));
            return;
        }
        int start = (page - 1) * perPage;
        for (int i = start; i < Math.min(start + perPage, ids.size()); i++) {
            String id = ids.get(i);
            String name = playerRegistry.getString("players." + id + ".name", "Desconhecido");
            long lastSeen = playerRegistry.getLong("players." + id + ".last-seen", 0L);
            String status = Bukkit.getPlayer(java.util.UUID.fromString(id)) != null ? "&aONLINE" : "&7offline";
            sender.sendMessage(color("&f" + (i + 1) + ". &e" + name + " &8- " + status
                + " &8- &7Última entrada: &f" + (lastSeen > 0 ? new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(new java.util.Date(lastSeen)) : "N/D")));
        }
        sender.sendMessage(prefix() + color("&7Página &f" + page + "&7/&f" + totalPages + " &8| &e/theworld jogadores " + (page + 1)));
    }

    private void showRegisteredPlayer(CommandSender sender, String requestedName) {
        if (playerRegistry == null) loadPlayerRegistry();
        var section = playerRegistry.getConfigurationSection("players");
        if (section == null) {
            sender.sendMessage(prefix() + color("&cAinda não há jogadores registrados."));
            return;
        }
        for (String id : section.getKeys(false)) {
            String name = playerRegistry.getString("players." + id + ".name", "");
            if (!name.equalsIgnoreCase(requestedName)) continue;
            long first = playerRegistry.getLong("players." + id + ".first-seen", 0L);
            long last = playerRegistry.getLong("players." + id + ".last-seen", 0L);
            sender.sendMessage(prefix() + color("&d&lREGISTRO DE JOGADOR"));
            sender.sendMessage(color("&7Nome: &f" + name));
            sender.sendMessage(color("&7UUID: &f" + id));
            sender.sendMessage(color("&7Primeira entrada: &f" + (first > 0 ? new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(new java.util.Date(first)) : "N/D")));
            sender.sendMessage(color("&7Última entrada: &f" + (last > 0 ? new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(new java.util.Date(last)) : "N/D")));
            return;
        }
        sender.sendMessage(prefix() + color("&cNão encontrei esse jogador no registro."));
    }

    // Todos os jogadores entram pelo ponto panorâmico do lobby principal.
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        recordPlayer(player);
        if (getConfig().getBoolean("spawn.main-lobby-on-join", true)) {
            Bukkit.getScheduler().runTask(this, () -> teleportToConfiguredSpawn(player, "main-lobby"));
        }
    }

    // Ao morrer, o jogador também retorna ao lobby principal.
    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (!getConfig().getBoolean("spawn.main-lobby-on-respawn", true)) return;
        Location target = configuredSpawn("main-lobby");
        if (target != null) event.setRespawnLocation(target);
    }

    private Location configuredSpawn(String key) {
        String worldName = getConfig().getString("worlds." + key, "");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        String path = "spawns." + key;
        if (!getConfig().getBoolean(path + ".set", false)) return world.getSpawnLocation();
        return new Location(world, getConfig().getDouble(path + ".x"), getConfig().getDouble(path + ".y"),
            getConfig().getDouble(path + ".z"), (float) getConfig().getDouble(path + ".yaw"),
            (float) getConfig().getDouble(path + ".pitch"));
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!RTP_TITLE.equals(event.getView().getTitle())) {
            return;
        }

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) {
            return;
        }
        if (clicked.getType() == Material.BARRIER) {
            player.closeInventory();
            return;
        }
        if (!clicked.getItemMeta().getLore().contains(MENU_TAG)) {
            return;
        }

        String destination = switch (clicked.getType()) {
            case GRASS_BLOCK -> "survival";
            case NETHERRACK -> "nether";
            case END_STONE -> "end";
            default -> null;
        };

        if (destination == null) return;
        if (!getConfig().getBoolean("rtp.worlds." + destination, true)
            || Bukkit.getWorld(getConfig().getString("worlds." + destination, "")) == null) {
            player.sendMessage(prefix() + color("&cEste destino está indisponível no momento."));
            return;
        }

        player.closeInventory();
        if (tpaManager != null) tpaManager.startCountdown(player, "&5RTP", 5,
            () -> randomTeleport(player, destination));
        else randomTeleport(player, destination);
    }

    private void randomTeleport(Player player, String destination) {
        if (combatManager != null && combatManager.isInCombat(player)) {
            player.sendMessage(prefix() + color("&cVocê não pode usar RTP durante o combate."));
            return;
        }
        FileConfiguration config = getConfig();
        if (!config.getBoolean("rtp.worlds." + destination, true)) {
            player.sendMessage(prefix() + color("&cEste destino esta desativado."));
            return;
        }

        String worldName = config.getString("worlds." + destination, "");
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            player.sendMessage(message("world-not-found").replace("%world%", worldName));
            return;
        }

        int min = Math.max(1, config.getInt("rtp.min-radius", 500));
        int max = Math.max(min, config.getInt("rtp.max-radius", 5000));
        int attempts = Math.max(1, config.getInt("rtp.attempts", 40));

        player.sendMessage(message("teleporting"));
        for (int i = 0; i < attempts; i++) {
            int radius = ThreadLocalRandom.current().nextInt(min, max + 1);
            double angle = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2);
            int x = (int) Math.round(Math.cos(angle) * radius);
            int z = (int) Math.round(Math.sin(angle) * radius);

            Location safe = findSafeLocation(world, x, z, destination.equals("nether"));
            if (safe != null) {
                player.teleportAsync(safe).thenAccept(success -> {
                    if (!success) {
                        player.sendMessage(message("teleport-failed"));
                    } else {
                        player.sendMessage(prefix() + color("&aVoce chegou ao destino: &f" + destination + "&a."));
                    }
                });
                return;
            }
        }

        player.sendMessage(message("teleport-failed"));
    }

    private Location findSafeLocation(World world, int x, int z, boolean nether) {
        int minY = world.getMinHeight() + 2;
        int maxY = world.getMaxHeight() - 2;

        // No Nether, tenta alturas variadas para evitar ficar preso no teto.
        for (int attempt = 0; attempt < 12; attempt++) {
            int y;
            if (nether) {
                y = ThreadLocalRandom.current().nextInt(Math.max(minY, 10), Math.max(minY + 1, maxY));
            } else {
                y = world.getHighestBlockYAt(x, z) + 1;
            }

            Location feet = new Location(world, x + 0.5, y, z + 0.5);
            Block floor = world.getBlockAt(x, y - 1, z);
            Block body = world.getBlockAt(x, y, z);
            Block head = world.getBlockAt(x, y + 1, z);

            if (!floor.getType().isSolid() || !body.isPassable() || !head.isPassable()) {
                continue;
            }
            if (isHazard(floor.getType()) || isHazard(body.getType()) || isHazard(head.getType())) {
                continue;
            }
            if (world.getEnvironment() == World.Environment.NORMAL && y < world.getSeaLevel() - 5) {
                continue;
            }
            return feet;
        }
        return null;
    }

    private boolean isHazard(Material material) {
        return switch (material) {
            case LAVA, FIRE, SOUL_FIRE, MAGMA_BLOCK, CACTUS, CAMPFIRE, SOUL_CAMPFIRE,
                 POWDER_SNOW, SWEET_BERRY_BUSH, WITHER_ROSE, POINTED_DRIPSTONE -> true;
            default -> false;
        };
    }

    public EconomyMarketKits getEconomyMarketKits() {
        return economyMarketKits;
    }
    public SpawnerManager getSpawnerManager() { return spawnerManager; }
    public CombatManager getCombatManager() { return combatManager; }
    public PvpRegionManager getPvpRegionManager() { return pvpRegionManager; }
    public PetManager getPetManager() { return petManager; }
    public ClaimsManager getClaimsManager() { return claimsManager; }
    public ClanManager getClanManager() { return clanManager; }

    public ProgressionManager getProgressionManager() {
        return progressionManager;
    }

    public BagManager getBagManager() { return bagManager; }

    public WorkOrderManager getWorkOrderManager() {
        return workOrderManager;
    }

    public TpaManager getTpaManager() { return tpaManager; }

    public RentalManager getRentalManager() {
        return rentalManager;
    }

    public double getBalance(Player player) {
        return economyMarketKits == null ? 0.0 : economyMarketKits.balance(player.getUniqueId());
    }

    private String prefix() {
        return color(getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private String message(String key) {
        return prefix() + color(getConfig().getString("messages." + key, "&cMensagem nao configurada."));
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
