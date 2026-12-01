package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class ProgressionManager implements Listener {
    private final CirilandCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey menuKey;

    private static final String JOBS_TITLE = color("&8✦ &5THE WORLD SMP &8- &dTrabalhos &7/ &dProgressão");
    private static final String TAGS_TITLE = color("&8✦ &5THE WORLD SMP &8- &eSuas Tags");
    private static final String HIDDEN = color("&0TWSMP_");

    private static final String[] SKILLS = {"MINING","COMBAT","WOODCUTTING","FISHING","FARMING"};
    private static final Material[] SKILL_ICONS = {
        Material.DIAMOND_PICKAXE, Material.IRON_SWORD, Material.IRON_AXE,
        Material.FISHING_ROD, Material.GOLDEN_HOE
    };

    public ProgressionManager(CirilandCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "progression.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        this.menuKey = new NamespacedKey(plugin, "progression_menu");
        Bukkit.getScheduler().runTaskTimer(plugin, this::applySkillAbilities, 20L, 40L);
    }

    public boolean command(Player player, String command) {
        if (command.equals("jobs") || command.equals("trabalho")) {
            openJobs(player);
            return true;
        }
        if (command.equals("tags") || command.equals("tag")) {
            openTags(player);
            return true;
        }
        return false;
    }

    private void openJobs(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, JOBS_TITLE);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&lTHE WORLD SMP",
            List.of("&7Sua jornada, seus níveis e suas especializações",
                "&7Ganhe XP jogando normalmente e desbloqueie bônus."), "HEADER"));
        int[] slots = {10,12,14,16,29};
        for (int i = 0; i < SKILLS.length; i++) {
            String skill = SKILLS[i];
            int level = level(player.getUniqueId(), skill);
            long totalXp = xp(player.getUniqueId(), skill);
            long currentXp = xpIntoLevel(totalXp);
            long next = xpForNext(level);
            inv.setItem(slots[i], icon(SKILL_ICONS[i], "&f&l" + label(skill),
                List.of("&7Nível: &e" + level + "&7/&e100",
                    "&7XP: &f" + currentXp + "&7/&f" + next,
                    "&7Progresso: &a" + Math.min(100, (int)(currentXp * 100L / Math.max(1L, next))) + "%",
                    "&8Trabalhe nesta área para evoluir."), "SKILL:" + skill));
        }
        int total = overallLevel(player.getUniqueId());
        inv.setItem(31, icon(Material.EXPERIENCE_BOTTLE, "&a&lNÍVEL GERAL",
            List.of("&7Nível: &f" + total, "&7XP total: &f" + overallXp(player.getUniqueId()),
                "&7O nível geral desbloqueia títulos."), "PROFILE"));
        inv.setItem(49, icon(Material.NAME_TAG, "&e&lTAGS",
            List.of("&7Escolha seu título exibido acima do nome", "&eClique para abrir"), "OPEN_TAGS"));
        fillFrame(inv);
        inv.setItem(4, icon(Material.NETHER_STAR, "&d&lTHE WORLD SMP",
            List.of("&7Sua jornada, seus níveis e suas especializações",
                "&7Ganhe XP jogando normalmente e desbloqueie bônus."), "HEADER"));
        inv.setItem(31, icon(Material.EXPERIENCE_BOTTLE, "&a&lNÍVEL GERAL",
            List.of("&7Nível: &f" + total, "&7XP total: &f" + overallXp(player.getUniqueId()),
                "&7O nível geral desbloqueia títulos."), "PROFILE"));
        inv.setItem(49, icon(Material.NAME_TAG, "&e&lTAGS",
            List.of("&7Escolha seu título exibido acima do nome", "&eClique para abrir"), "OPEN_TAGS"));
        player.openInventory(inv);
    }

    private void openTags(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, TAGS_TITLE);
        inv.setItem(4, icon(Material.NAME_TAG, "&e&lSUAS TAGS",
            List.of("&7Nível geral: &f" + overallLevel(player.getUniqueId()),
                "&7Tag equipada: &f" + activeTag(player.getUniqueId())), "HEADER"));
        String[][] tags = {
            {"NOVATO","&7[Novato] ","5","PAPER"},
            {"AVENTUREIRO","&a[Aventureiro] ","10","IRON_SWORD"},
            {"EXPLORADOR","&b[Explorador] ","15","COMPASS"},
            {"MESTRE","&d[Mestre] ","25","ENCHANTED_BOOK"},
            {"LENDA","&6[Lenda] ","40","NETHER_STAR"},
            {"IMORTAL","&c[Imortal] ","60","TOTEM_OF_UNDYING"}
        };
        int[] slots = {10,11,12,14,15,16};
        for (int i = 0; i < tags.length; i++) {
            int required = Integer.parseInt(tags[i][2]);
            boolean unlocked = overallLevel(player.getUniqueId()) >= required;
            Material material = Material.matchMaterial(tags[i][3]);
            if (material == null) material = Material.NAME_TAG;
            inv.setItem(slots[i], icon(material, tags[i][1] + "&f" + tags[i][0],
                List.of("&7Requisito: nível &e" + required,
                    unlocked ? "&aDesbloqueada" : "&cBloqueada",
                    "&eClique para equipar"), "TAG:" + tags[i][0]));
        }
        inv.setItem(22, icon(Material.ARROW, "&eVoltar", List.of("&7Voltar aos trabalhos"), "BACK_JOBS"));
        fillFrame(inv);
        inv.setItem(4, icon(Material.NAME_TAG, "&e&lSUAS TAGS",
            List.of("&7Nível geral: &f" + overallLevel(player.getUniqueId()),
                "&7Tag equipada: &f" + activeTag(player.getUniqueId())), "HEADER"));
        inv.setItem(22, icon(Material.ARROW, "&eVoltar", List.of("&7Voltar aos trabalhos"), "BACK_JOBS"));
        player.openInventory(inv);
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

    private void fillFrame(Inventory inv) {
        ItemStack pane = icon(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), "FRAME");
        for (int slot = 0; slot < inv.getSize(); slot++) {
            int row = slot / 9, col = slot % 9;
            if ((row == 0 || row == inv.getSize()/9-1 || col == 0 || col == 8) && inv.getItem(slot) == null)
                inv.setItem(slot, pane);
        }
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!title.equals(JOBS_TITLE) && !title.equals(TAGS_TITLE)) return;
        event.setCancelled(true);
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= event.getView().getTopInventory().getSize()) return;
        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return;
        String action = item.getItemMeta().getLore().stream()
            .filter(line -> line.startsWith(HIDDEN)).map(line -> line.substring(HIDDEN.length()))
            .findFirst().orElse("");
        if (action.equals("OPEN_TAGS")) openTags(player);
        else if (action.equals("BACK_JOBS")) openJobs(player);
        else if (action.startsWith("TAG:")) {
            String tag = action.substring(4);
            int required = switch (tag) {
                case "NOVATO" -> 5;
                case "AVENTUREIRO" -> 10;
                case "EXPLORADOR" -> 15;
                case "MESTRE" -> 25;
                case "LENDA" -> 40;
                case "IMORTAL" -> 60;
                default -> Integer.MAX_VALUE;
            };
            if (overallLevel(player.getUniqueId()) < required) {
                player.sendMessage(prefix() + color("&cVocê ainda não desbloqueou esta tag."));
                return;
            }
            data.set(path(player, "tag"), tag);
            save();
            applyTag(player);
            player.sendMessage(prefix() + color("&aTag equipada: &f" + tag));
            openTags(player);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Material m = event.getBlock().getType();
        String skill = null;
        long amount = 0;
        if (isOre(m)) { skill = "MINING"; amount = 8; }
        else if (isLog(m)) { skill = "WOODCUTTING"; amount = 6; }
        else if (isCrop(m)) { skill = "FARMING"; amount = 3; }
        if (skill != null) award(player, skill, amount);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) award(event.getPlayer(), "FISHING", 15);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMobKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !(event.getEntity() instanceof Monster)) return;
        award(killer, "COMBAT", 12);
    }

    @EventHandler(ignoreCancelled = true)
    public void combatBonus(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof Monster)) return;
        int level = level(player.getUniqueId(), "COMBAT");
        if (level < 5) return;
        double multiplier = 1.0 + Math.min(0.25, level * 0.0025);
        event.setDamage(event.getDamage() * multiplier);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        applyTag(event.getPlayer());
    }

    private void award(Player player, String skill, long amount) {
        UUID id = player.getUniqueId();
        String p = "players." + id + ".skills." + skill;
        long before = data.getLong(p + ".xp", 0);
        int oldLevel = calculateLevel(before);
        data.set(p + ".xp", before + amount);
        long after = before + amount;
        int newLevel = calculateLevel(after);
        String overallPath = "players." + id + ".overall-xp";
        data.set(overallPath, data.getLong(overallPath, 0) + amount);
        save();
        if (newLevel > oldLevel) {
            player.sendMessage(prefix() + color("&a&lLEVEL UP! &f" + label(skill) + " &7agora está no nível &e" + newLevel));
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
            if (newLevel == 10 || newLevel == 20 || newLevel == 35 || newLevel == 50 || newLevel == 75) {
                player.sendMessage(prefix() + color("&dHabilidade especial desbloqueada! &7Confira seu painel /jobs."));
            }
        }
    }

    private long xpIntoLevel(long totalXp) {
        long remaining = totalXp;
        int current = 1;
        while (current < 100) {
            long requirement = xpForNext(current);
            if (remaining < requirement) break;
            remaining -= requirement;
            current++;
        }
        return remaining;
    }

    private void applySkillAbilities() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            int mining = level(player.getUniqueId(), "MINING");
            int wood = level(player.getUniqueId(), "WOODCUTTING");
            int farming = level(player.getUniqueId(), "FARMING");
            int fishing = level(player.getUniqueId(), "FISHING");
            String hand = player.getInventory().getItemInMainHand().getType().name();

            if (hand.endsWith("_PICKAXE") && mining >= 10) {
                int amplifier = mining >= 75 ? 2 : mining >= 35 ? 1 : 0;
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 80, amplifier, true, false, true));
            }
            if (hand.endsWith("_AXE") && wood >= 10) {
                int amplifier = wood >= 75 ? 2 : wood >= 35 ? 1 : 0;
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 80, amplifier, true, false, true));
            }
            if (farming >= 25) {
                int amplifier = farming >= 75 ? 1 : 0;
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 80, amplifier, true, false, true));
            }
            if (fishing >= 25) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 80, 0, true, false, true));
            }
        }
    }

    private int level(UUID id, String skill) {
        return calculateLevel(xp(id, skill));
    }

    private long xp(UUID id, String skill) {
        return data.getLong("players." + id + ".skills." + skill + ".xp", 0);
    }

    private int overallLevel(UUID id) {
        return calculateLevel(overallXp(id));
    }

    private long overallXp(UUID id) {
        return data.getLong("players." + id + ".overall-xp", 0);
    }

    private int calculateLevel(long xp) {
        int level = 1;
        long spent = 0;
        while (level < 100) {
            long requirement = xpForNext(level);
            if (xp < spent + requirement) break;
            spent += requirement;
            level++;
        }
        return level;
    }

    private long xpForNext(int level) {
        return 75L + (long)level * 35L + (long)level * level * 5L;
    }

    private boolean isOre(Material m) {
        String n = m.name();
        return n.endsWith("_ORE") || n.equals("ANCIENT_DEBRIS") || n.equals("RAW_IRON_BLOCK")
            || n.equals("RAW_GOLD_BLOCK") || n.equals("RAW_COPPER_BLOCK");
    }
    private boolean isLog(Material m) {
        String n = m.name();
        return n.endsWith("_LOG") || n.endsWith("_WOOD") || n.endsWith("_STEM") || n.endsWith("_HYPHAE");
    }
    private boolean isCrop(Material m) {
        return switch (m) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART, COCOA, SWEET_BERRY_BUSH,
                 PUMPKIN, MELON, SUGAR_CANE, CACTUS -> true;
            default -> false;
        };
    }

    private String activeTag(UUID id) {
        return data.getString("players." + id + ".tag", "NOVATO");
    }

    private void applyTag(Player player) {
        UUID id = player.getUniqueId();
        String tag = activeTag(id);
        String text = switch (tag) {
            case "AVENTUREIRO" -> color("&a[Aventureiro] ");
            case "EXPLORADOR" -> color("&b[Explorador] ");
            case "MESTRE" -> color("&d[Mestre] ");
            case "LENDA" -> color("&6[Lenda] ");
            case "IMORTAL" -> color("&c[Imortal] ");
            default -> color("&7[Novato] ");
        };
        player.setDisplayName(text + player.getName());
        player.setPlayerListName(text + player.getName());
        // A tag precisa ser adicionada ao scoreboard de CADA observador,
        // pois o The World SMP usa um scoreboard individual por jogador.
        String teamName = "tw" + id.toString().replace("-", "").substring(0, 14);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            org.bukkit.scoreboard.Scoreboard board = viewer.getScoreboard();
            org.bukkit.scoreboard.Team team = board.getTeam(teamName);
            if (team == null) team = board.registerNewTeam(teamName);
            team.setPrefix(text);
            team.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.ALWAYS);
            if (!team.hasEntry(player.getName())) team.addEntry(player.getName());
        }
    }

    private String path(Player p, String suffix) {
        return "players." + p.getUniqueId() + "." + suffix;
    }

    private void save() {
        try { data.save(file); }
        catch (Exception ex) { plugin.getLogger().severe("Falha ao salvar progression.yml: " + ex.getMessage()); }
    }

    private String label(String skill) {
        return switch (skill) {
            case "MINING" -> "Mineração";
            case "COMBAT" -> "Combate";
            case "WOODCUTTING" -> "Lenhador";
            case "FISHING" -> "Pesca";
            default -> "Agricultura";
        };
    }
    private String prefix() { return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r")); }
    private static String color(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }
}
