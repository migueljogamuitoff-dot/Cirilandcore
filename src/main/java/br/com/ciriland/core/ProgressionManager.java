package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Monster;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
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
    private static final String TREE_TITLE = color("&8✦ &5Árvore de Habilidades");
    private static final String HIDDEN = color("&0TWSMP_");

    private static final String[] SKILLS = {"MINING","COMBAT","WOODCUTTING","FISHING","FARMING"};
    private static final int[] TREE_SLOTS = {10,12,14,19,21,23,28,30,32};
    private record Upgrade(String id,String name,Material icon,String description,
                           PotionEffectType effect,int amplifier,int cost,int requiredLevel) { }
    private final Map<UUID,String> openTrees = new HashMap<>();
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
                List.of("&7Pontos disponíveis: &a"+availablePoints(player.getUniqueId(),skill),
                    "&7Nível: &e" + level + "&7/&e100",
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
        inv.setItem(40, icon(Material.FEATHER, "&b&lVOO PERMANENTE",
            List.of("&7Desbloqueio definitivo de voo",
                "&7Preço: &e100.000.000 moedas",
                "&7Custo: &b10 pontos de habilidade",
                "&7Pontos somados entre todos os Jobs",
                hasJobFlight(player) ? "&aDESBLOQUEADO" : "&eClique para comprar",
                "&7Jogadores comuns voam somente no próprio terreno",
                "&7Dono/Admin pode voar em qualquer lugar."),
            hasJobFlight(player) ? "JOB_FLIGHT_OWNED" : "BUY_JOB_FLIGHT"));
        inv.setItem(49, icon(Material.NAME_TAG, "&e&lTAGS",
            List.of("&7Escolha seu título exibido acima do nome", "&eClique para abrir"), "OPEN_TAGS"));
        player.openInventory(inv);
    }

    private void openTags(Player player) { openTags(player, 0); }

    private void openTags(Player player, int page) {
        page = Math.max(0, page);
        Inventory inv = Bukkit.createInventory(null, 54, TAGS_TITLE);
        UUID id = player.getUniqueId();
        inv.setItem(4, icon(Material.NAME_TAG, "&d&lCENTRAL DE TAGS",
            List.of("&7Escolha um título para aparecer acima do seu nome",
                "&7Blocos: &f" + stat(id, "blocks-broken") + " &8| &7Mobs: &f" + stat(id, "mobs-killed"),
                "&7Bosses: &f" + stat(id, "bosses-killed") + " &8| &7Nível: &f" + overallLevel(id),
                "&7Tag equipada: &f" + activeTag(id)), "HEADER"));

        List<String[]> tags = new ArrayList<>();
        tags.addAll(List.of(
            new String[]{"NOVATO","Novato","&7","0","always","PAPER"},
            new String[]{"VIP","VIP","&e","rank","rank","GOLD_INGOT"},
            new String[]{"SUPERVIP","SuperVIP","&6","rank","rank","NETHERITE_INGOT"},
            new String[]{"AVENTUREIRO","Aventureiro","&a","5","level","IRON_SWORD"},
            new String[]{"EXPLORADOR","Explorador","&b","15","level","COMPASS"},
            new String[]{"MESTRE","Mestre","&d","25","level","ENCHANTED_BOOK"},
            new String[]{"LENDA","Lenda","&6","40","level","NETHER_STAR"},
            new String[]{"IMORTAL","Imortal","&c","60","level","TOTEM_OF_UNDYING"},
            new String[]{"MINERADOR","Minerador","&e","100","mining","IRON_PICKAXE"},
            new String[]{"CONSTRUTOR","Construtor","&b","500","blocks","BRICKS"},
            new String[]{"CACADOR","Caçador","&2","100","mobs","BOW"},
            new String[]{"EXTERMINADOR","Exterminador","&c","500","mobs","NETHERITE_SWORD"},
            new String[]{"MATADOR_BOSS","Matador de Boss","&5","1","bosses","WITHER_SKELETON_SKULL"},
            new String[]{"LENDARIO_BOSS","Lenda dos Bosses","&6","10","bosses","DRAGON_HEAD"},
            new String[]{"PESCADOR","Pescador","&3","100","fish","FISHING_ROD"},
            new String[]{"AGRICULTOR","Agricultor","&a","250","crops","GOLDEN_HOE"},
            new String[]{"MAE_DO_CIRILO01","Mãe do Cirilo01","&d","1","special","NETHER_STAR"},
            new String[]{"CONTENT_CREATOR","Content Creator","&d","admin","special","DIAMOND"},
            new String[]{"PROMOTOR","Promotor","&6","admin","special","FIREWORK_ROCKET"},
            new String[]{"AJUDANTE","Ajudante","&a","admin","special","LIME_DYE"},
            new String[]{"MOD","Moderador","&c","admin","special","IRON_SWORD"})
        );
        String[] prefixes = {"Lendário","Mítico","Celestial","Sombrio","Dourado","Cósmico","Épico","Ancestral","Supremo","Arcano",
            "Eterno","Radiante","Fantasma","Abissal","Glacial","Flamejante","Veloz","Invencível","Mestre","Real",
            "Divino","Enigmático","Guardião","Imortal","Estelar"};
        String[] nouns = {"Guerreiro","Guardião","Dragão","Fênix","Cavaleiro","Caçador","Construtor","Minerador","Explorador","Mago",
            "Assassino","Titã","Lobo","Rei","Imperador","Viajante","Sentinela","Campeão","Protetor","Sobrevivente"};
        String[] colors = {"&6","&d","&b","&5","&c","&e","&a","&3","&f","&2"};
        Material[] icons = {Material.NETHER_STAR,Material.DIAMOND,Material.AMETHYST_SHARD,Material.BLAZE_POWDER,
            Material.ENDER_EYE,Material.GOLD_INGOT,Material.EMERALD,Material.HEART_OF_THE_SEA,Material.TOTEM_OF_UNDYING,Material.DRAGON_BREATH};
        for (int i=0;i<500;i++) {
            String title = prefixes[i / nouns.length] + " " + nouns[i % nouns.length];
            tags.add(new String[]{"CUSTOM_"+String.format(Locale.ROOT,"%03d",i+1),title,colors[i%colors.length],"give","special",icons[i%icons.length].name()});
        }
        int perPage = 28;
        int pages = (tags.size() + perPage - 1) / perPage;
        page = Math.min(page, pages - 1);
        int[] slots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43};
        for (int i=page*perPage; i<Math.min(tags.size(),(page+1)*perPage); i++) {
            String[] t = tags.get(i);
            boolean unlocked = tagUnlocked(player, t[0]);
            Material material = Material.matchMaterial(t[5]);
            if (material == null) material = Material.NAME_TAG;
            String current = t[0].equals(activeTag(id)) ? " &a(EQUIPADA)" : "";
            String requirement = t[0].equals("CONTENT_CREATOR") ? "exclusiva para criadores aprovados pelo dono"
                : t[0].startsWith("CUSTOM_") ? "concedida pela administração" : tagRequirement(t[0]);
            inv.setItem(slots[i-page*perPage], icon(material, color(t[2] + "&l[" + t[1] + "]") + current,
                List.of("&7Requisito: &f" + requirement,
                    unlocked ? "&aDesbloqueada" : "&cBloqueada",
                    "&eClique para equipar"), "TAG:" + t[0]));
        }
        inv.setItem(45, icon(Material.ARROW, "&ePágina anterior", List.of(), "PAGE:" + Math.max(0,page-1)));
        inv.setItem(49, icon(Material.ARROW, "&eVoltar", List.of("&7Voltar aos trabalhos"), "BACK_JOBS"));
        inv.setItem(53, icon(Material.ARROW, "&ePróxima página", List.of(), "PAGE:" + Math.min(pages-1,page+1)));
        inv.setItem(4, icon(Material.NAME_TAG, "&d&lCENTRAL DE TAGS",
            List.of("&7Página &f"+(page+1)+"&7/&f"+pages, "&7Total: &f"+tags.size()+" tags",
                "&7Tag equipada: &f"+activeTag(id)), "HEADER"));
        fillFrame(inv);
        player.openInventory(inv);
    }

    private long stat(UUID id, String key) {
        return data.getLong("players." + id + ".stats." + key, 0L);
    }

    private boolean tagUnlocked(Player player, String tag) {
        UUID id = player.getUniqueId();
        if (data.getStringList("players." + id + ".granted-tags").contains(tag)) return true;
        if (tag.equals("CONTENT_CREATOR") || tag.equals("PROMOTOR") || tag.equals("AJUDANTE") || tag.equals("MOD")) return false;
        if (tag.startsWith("CUSTOM_")) return customTagUnlocked(player, tag);
        return switch (tag) {
            case "NOVATO" -> true;
            case "VIP" -> hasRankTag(player, "vip");
            case "SUPERVIP" -> hasRankTag(player, "supervip");
            case "MAE_DO_CIRILO01" -> player.getName().equalsIgnoreCase("Maedocirilo01");
            case "AVENTUREIRO" -> overallLevel(id) >= 5;
            case "EXPLORADOR" -> overallLevel(id) >= 15;
            case "MESTRE" -> overallLevel(id) >= 25;
            case "LENDA" -> overallLevel(id) >= 40;
            case "IMORTAL" -> overallLevel(id) >= 60;
            case "MINERADOR" -> stat(id, "mining-blocks") >= 100;
            case "CONSTRUTOR" -> stat(id, "blocks-broken") >= 500;
            case "CACADOR" -> stat(id, "mobs-killed") >= 100;
            case "EXTERMINADOR" -> stat(id, "mobs-killed") >= 500;
            case "MATADOR_BOSS" -> stat(id, "bosses-killed") >= 1;
            case "LENDARIO_BOSS" -> stat(id, "bosses-killed") >= 10;
            case "PESCADOR" -> stat(id, "fish-caught") >= 100;
            case "AGRICULTOR" -> stat(id, "crops-harvested") >= 250;
            default -> false;
        };
    }

    private boolean hasRankTag(Player player, String rank) {
        if (player.hasPermission("ciriland.rank." + rank)) return true;
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if (economy == null) return false;
        String current = economy.storedRank(player);
        return rank.equalsIgnoreCase(current) || (rank.equals("vip") && current.equalsIgnoreCase("supervip"));
    }

    private String customTagStatKey(int index) {
        return switch (index % 10) {
            case 0 -> "overall-level";
            case 1 -> "mining-blocks";
            case 2 -> "mobs-killed";
            case 3 -> "players-killed";
            case 4 -> "blocks-broken";
            case 5 -> "fish-caught";
            case 6 -> "crops-harvested";
            case 7 -> "wood-chopped";
            case 8 -> "bosses-killed";
            default -> "blocks-placed";
        };
    }

    private long customTagAmount(int index) {
        int tier = index / 10 + 1;
        return (long) tier * switch (index % 10) {
            case 0, 3, 8 -> 1;
            case 1, 7 -> 50;
            case 2 -> 25;
            case 4 -> 250;
            case 5 -> 10;
            case 6 -> 25;
            default -> 100;
        };
    }

    private boolean customTagUnlocked(Player player, String tag) {
        try {
            int index = Integer.parseInt(tag.substring("CUSTOM_".length())) - 1;
            if (index < 0 || index >= 500) return false;
            String key = customTagStatKey(index);
            long current = key.equals("overall-level") ? overallLevel(player.getUniqueId())
                : stat(player.getUniqueId(), key);
            return current >= customTagAmount(index);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String tagRequirement(String tag) {
        if (tag.startsWith("CUSTOM_")) {
            try {
                int index = Integer.parseInt(tag.substring("CUSTOM_".length())) - 1;
                if (index < 0 || index >= 500) return "tag inexistente";
                String key = customTagStatKey(index);
                long amount = customTagAmount(index);
                String action = switch (key) {
                    case "overall-level" -> "alcançar nível geral";
                    case "mining-blocks" -> "minerar blocos";
                    case "mobs-killed" -> "derrotar mobs";
                    case "players-killed" -> "vencer jogadores diferentes no PvP";
                    case "blocks-broken" -> "quebrar blocos";
                    case "fish-caught" -> "pescar itens";
                    case "crops-harvested" -> "colher plantações";
                    case "wood-chopped" -> "cortar madeiras";
                    case "bosses-killed" -> "derrotar bosses";
                    default -> "colocar blocos";
                };
                return action + " (" + amount + ")";
            } catch (RuntimeException ex) {
                return "requisito inválido";
            }
        }
        return switch (tag) {
            case "NOVATO" -> "sem requisito";
            case "VIP" -> "ter o cargo VIP ativo";
            case "SUPERVIP" -> "ter o cargo SuperVIP ativo";
            case "MAE_DO_CIRILO01" -> "exclusiva da conta Maedocirilo01";
            case "AVENTUREIRO" -> "nível geral 5";
            case "EXPLORADOR" -> "nível geral 15";
            case "MESTRE" -> "nível geral 25";
            case "LENDA" -> "nível geral 40";
            case "IMORTAL" -> "nível geral 60";
            case "MINERADOR" -> "minerar 100 blocos de pedra ou minério";
            case "CONSTRUTOR" -> "quebrar 500 blocos";
            case "CACADOR" -> "matar 100 mobs";
            case "EXTERMINADOR" -> "matar 500 mobs";
            case "MATADOR_BOSS" -> "derrotar 1 boss";
            case "LENDARIO_BOSS" -> "derrotar 10 bosses";
            case "PESCADOR" -> "pescar 100 itens";
            case "AGRICULTOR" -> "colher 250 plantações";
            case "CONTENT_CREATOR" -> "concedida pelo dono";
            case "PROMOTOR" -> "concedida pelo dono";
            case "AJUDANTE" -> "concedida pelo dono";
            case "MOD" -> "concedida pelo dono";
            default -> "requisito especial";
        };
    }

    private String tagPrefix(String tag) {
        return switch (tag) {
            case "AVENTUREIRO" -> color("&a&l[Aventureiro] ");
            case "EXPLORADOR" -> color("&b&l[Explorador] ");
            case "MESTRE" -> color("&d&l[Mestre] ");
            case "LENDA" -> color("&6&l[Lenda] ");
            case "IMORTAL" -> color("&c&l[Imortal] ");
            case "MAE_DO_CIRILO01" -> color("&d&l[MÃE DO CIRILO01] ");
            case "CONTENT_CREATOR" -> color("&d&l[CONTENT CREATOR] ");
            case "PROMOTOR" -> color("&6&l[PROMOTOR] ");
            case "AJUDANTE" -> color("&a&l[AJUDANTE] ");
            case "MOD" -> color("&c&l[MOD] ");
            case "MINERADOR" -> color("&e&l[Minerador] ");
            case "CONSTRUTOR" -> color("&b&l[Construtor] ");
            case "CACADOR" -> color("&2&l[Caçador] ");
            case "EXTERMINADOR" -> color("&c&l[Exterminador] ");
            case "MATADOR_BOSS" -> color("&5&l[Matador de Boss] ");
            case "LENDARIO_BOSS" -> color("&6&l[Lenda dos Bosses] ");
            case "PESCADOR" -> color("&3&l[Pescador] ");
            case "AGRICULTOR" -> color("&a&l[Agricultor] ");
            default -> tag.startsWith("CUSTOM_")
                ? color("&6&l[" + generatedTagName(tag) + "] ") : color("&7&l[Novato] ");
        };
    }

    private String generatedTagName(String id) {
        try {
            int index = Integer.parseInt(id.substring("CUSTOM_".length())) - 1;
            String[] prefixes = {"Lendário","Mítico","Celestial","Sombrio","Dourado","Cósmico","Épico","Ancestral","Supremo","Arcano",
                "Eterno","Radiante","Fantasma","Abissal","Glacial","Flamejante","Veloz","Invencível","Mestre","Real",
                "Divino","Enigmático","Guardião","Imortal","Estelar"};
            String[] nouns = {"Guerreiro","Guardião","Dragão","Fênix","Cavaleiro","Caçador","Construtor","Minerador","Explorador","Mago",
                "Assassino","Titã","Lobo","Rei","Imperador","Viajante","Sentinela","Campeão","Protetor","Sobrevivente"};
            if(index<0||index>=500)return "Novato";
            return prefixes[index/20]+" "+nouns[index%20];
        } catch (Exception ex) { return "Novato"; }
    }

    public long getStat(Player player, String key) { return stat(player.getUniqueId(), key); }

    public boolean hasProKitRequirements(Player player) {
        return stat(player.getUniqueId(), "mobs-killed") >= 1000
            && stat(player.getUniqueId(), "players-killed") >= 50;
    }

    private boolean isKnownTag(String tag) {
        if (tag == null) return false;
        if (List.of("NOVATO","VIP","SUPERVIP","AVENTUREIRO","EXPLORADOR","MESTRE","LENDA","IMORTAL",
            "MINERADOR","CONSTRUTOR","CACADOR","EXTERMINADOR","MATADOR_BOSS","LENDARIO_BOSS",
            "PESCADOR","AGRICULTOR","MAE_DO_CIRILO01","CONTENT_CREATOR","PROMOTOR","AJUDANTE","MOD").contains(tag)) return true;
        if (!tag.startsWith("CUSTOM_")) return false;
        try { int n = Integer.parseInt(tag.substring(7)); return n >= 1 && n <= 500; }
        catch (NumberFormatException ex) { return false; }
    }

    public boolean grantTag(Player target, String rawTag) {
        if (target == null || rawTag == null) return false;
        String tag = rawTag.trim().toUpperCase(Locale.ROOT);
        if (!isKnownTag(tag)) return false;
        String base = "players." + target.getUniqueId() + ".granted-tags";
        List<String> granted = new ArrayList<>(data.getStringList(base));
        if (!granted.contains(tag)) granted.add(tag);
        data.set(base, granted);
        if (!save()) return false;
        target.sendMessage(prefix() + color("&dVocê recebeu a tag &f[" + tag + "]&d. Use /tags para equipar."));
        return true;
    }

    public boolean hasStaffTag(Player player, String role) {
        String id = role.toUpperCase(Locale.ROOT);
        return data.getStringList("players." + player.getUniqueId() + ".granted-tags").contains(id);
    }

    public boolean grantStaffTag(Player target, String role) {
        String id = role.toUpperCase(Locale.ROOT);
        if (!id.equals("AJUDANTE") && !id.equals("MOD") && !id.equals("PROMOTOR")) return false;
        String base = "players." + target.getUniqueId() + ".granted-tags";
        List<String> granted = new ArrayList<>(data.getStringList(base));
        if (!granted.contains(id)) granted.add(id);
        data.set(base, granted);
        if (!save()) return false;
        if (!id.equals("PROMOTOR")) {
            target.setAllowFlight(true);
            target.setFlying(true);
        }
        String notice = switch (id) {
            case "MOD" -> "&c&lVocê recebeu a tag [MOD]! Suas permissões e voo foram ativados imediatamente.";
            case "AJUDANTE" -> "&a&lVocê recebeu a tag [AJUDANTE]! Suas permissões e voo foram ativados imediatamente.";
            default -> "&6&lVocê recebeu a tag [PROMOTOR]! Organize eventos e use /kit promotor.";
        };
        target.sendMessage(prefix() + color(notice));
        if (!id.equals("PROMOTOR"))
            target.sendMessage(prefix() + color("&eLimite de doações: &f10 kits VIP/SuperVIP por dia. Exceder o limite remove sua TAG."));
        return true;
    }

    public boolean revokeStaffTag(Player target, String role, String reason) {
        String id = role.toUpperCase(Locale.ROOT);
        if (!id.equals("AJUDANTE") && !id.equals("MOD") && !id.equals("PROMOTOR")) return false;
        String base = "players." + target.getUniqueId() + ".granted-tags";
        List<String> granted = new ArrayList<>(data.getStringList(base));
        if (!granted.remove(id)) return false;
        data.set(base, granted);
        if (!save()) return false;
        if (!hasStaffTag(target, "AJUDANTE") && !hasStaffTag(target, "MOD")
            && !target.isOp() && !target.hasPermission("ciriland.admin")) {
            target.setFlying(false);
            target.setAllowFlight(false);
        }
        target.sendMessage(prefix() + color("&cSua TAG [" + id + "] foi removida. Motivo: " + reason));
        return true;
    }

    public String staffRole(Player player) {
        if (hasStaffTag(player, "MOD")) return "MOD";
        if (hasStaffTag(player, "AJUDANTE")) return "AJUDANTE";
        return "";
    }

    public boolean isServerOwner(Player player) {
        return player.getName().equalsIgnoreCase("Cirilo01")
            || player.getName().equalsIgnoreCase("DreamPvP3617")
            || player.getName().equalsIgnoreCase("Maedocirilo01");
    }

    public boolean canCreateNetherEndClaims(Player player) {
        if (player == null) return false;
        String tag = activeTag(player.getUniqueId());
        return isServerOwner(player)
            || tag.equalsIgnoreCase("DONO") || tag.equalsIgnoreCase("ADMIN")
            || player.hasPermission("ciriland.rank.dono")
            || player.hasPermission("ciriland.rank.admin")
            || player.hasPermission("ciriland.admin") || player.isOp();
    }

    public boolean isStaff(Player player) {
        return player != null && (isServerOwner(player)
            || player.hasPermission("ciriland.admin") || player.isOp()
            || hasStaffTag(player, "AJUDANTE") || hasStaffTag(player, "MOD"));
    }

    public boolean canManagePvp(Player player) {
        return player != null && (isServerOwner(player)
            || player.hasPermission("ciriland.admin") || player.hasPermission("ciriland.rank.admin")
            || player.isOp() || hasStaffTag(player, "MOD") || hasStaffTag(player, "AJUDANTE")
            || hasStaffTag(player, "PROMOTOR")
            || data.getStringList("players." + player.getUniqueId() + ".granted-tags").contains("CONTENT_CREATOR"));
    }

    public boolean grantContentCreatorTag(Player target) {
        String base = "players." + target.getUniqueId() + ".granted-tags";
        List<String> granted = new ArrayList<>(data.getStringList(base));
        if (!granted.contains("CONTENT_CREATOR")) granted.add("CONTENT_CREATOR");
        data.set(base, granted);
        save();
        target.sendMessage(prefix() + color("&d&lVocê recebeu a tag exclusiva [CONTENT CREATOR]! Use /tags para equipar."));
        return true;
    }

    public String getNameplatePrefix(Player player) {
        String name=player.getName();
        String stored=plugin.getEconomyMarketKits()==null?"":plugin.getEconomyMarketKits().storedRank(player);
        if(name.equalsIgnoreCase("Maedocirilo01")) return color("&8[&d✦ MÃE&8] ");
        if(name.equalsIgnoreCase("Cirilo01") || name.equalsIgnoreCase("DreamPvP3617")
            || player.hasPermission("ciriland.rank.dono") || player.hasPermission("ciriland.kit.dono"))
            return color("&8[&d✦ DONO&8] ");
        if(player.hasPermission("ciriland.admin") || player.hasPermission("ciriland.rank.admin") || player.isOp())
            return color("&8[&c◆ ADM&8] ");
        if(hasStaffTag(player,"MOD")) return color("&8[&c◆ MOD&8] ");
        if(hasStaffTag(player,"AJUDANTE")) return color("&8[&a◆ AJD&8] ");
        if(hasStaffTag(player,"PROMOTOR")) return color("&8[&6◆ PROMOTOR&8] ");
        if(stored.equals("supervip") || player.hasPermission("ciriland.rank.supervip"))
            return color("&8[&6✦ SVIP&8] ");
        if(stored.equals("vip") || player.hasPermission("ciriland.rank.vip"))
            return color("&8[&e✦ VIP&8] ");
        String selected=activeTag(player.getUniqueId());
        if(selected.equals("NOVATO")) return color("&8[&7✧ NOV&8] ");
        return color("&8[&b✧ "+compactTagLabel(selected)+"&8] ");
    }

    private String compactTagLabel(String tag) {
        return switch(tag){
            case "VIP" -> "VIP";
            case "SUPERVIP" -> "SVIP";
            case "AVENTUREIRO" -> "AVENT.";
            case "EXPLORADOR" -> "EXPL.";
            case "MESTRE" -> "MESTRE";
            case "LENDA" -> "LENDA";
            case "IMORTAL" -> "IMORTAL";
            case "MINERADOR" -> "MINER.";
            case "CONSTRUTOR" -> "CONST.";
            case "CACADOR" -> "CAÇADOR";
            case "EXTERMINADOR" -> "EXTERM.";
            case "MATADOR_BOSS" -> "BOSS";
            case "LENDARIO_BOSS" -> "L.BOSS";
            case "PESCADOR" -> "PESCA";
            case "AGRICULTOR" -> "AGRO";
            case "MAE_DO_CIRILO01" -> "MÃE";
            case "CONTENT_CREATOR" -> "CC";
            case "PROMOTOR" -> "PROMOTOR";
            case "AJUDANTE" -> "AJD";
            case "MOD" -> "MOD";
            default -> tag.startsWith("CUSTOM_") ? "ESPECIAL" : "NOVATO";
        };
    }

    public String getNameplateSuffix(Player player) {
        return plugin.getClanManager()==null?"":
            plugin.getClanManager().getRoleSuffix(player)+plugin.getClanManager().getTagSuffix(player);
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
        if (!title.equals(JOBS_TITLE) && !title.equals(TAGS_TITLE) && !title.equals(TREE_TITLE)) return;
        event.setCancelled(true);
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= event.getView().getTopInventory().getSize()) return;
        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return;
        String action = item.getItemMeta().getLore().stream()
            .filter(line -> line.startsWith(HIDDEN)).map(line -> line.substring(HIDDEN.length()))
            .findFirst().orElse("");
        if (title.equals(TREE_TITLE)) {
            String skill=openTrees.get(player.getUniqueId());
            if(action.equals("BACK_JOBS"))openJobs(player);
            else if(action.startsWith("BUY_SKILL:")&&skill!=null)buyUpgrade(player,skill,action.substring(10));
            return;
        }
        if (action.equals("OPEN_TAGS")) openTags(player);
        else if (action.startsWith("PAGE:")) openTags(player, Integer.parseInt(action.substring(5)));
        else if (action.equals("BACK_JOBS")) openJobs(player);
        else if (action.equals("BUY_JOB_FLIGHT")) buyJobFlight(player);
        else if (action.startsWith("SKILL:")) openTree(player,action.substring(6));
        else if (action.startsWith("TAG:")) {
            String tag = action.substring(4);
            if (tag.equals("CONTENT_CREATOR") || tag.equals("PROMOTOR") || tag.equals("AJUDANTE") || tag.equals("MOD")) {
                if (!tagUnlocked(player, tag)) {
                    player.sendMessage(prefix() + color("&cEsta tag só pode ser concedida pela administração."));
                    return;
                }
            }
            if (!tagUnlocked(player, tag)) {
                player.sendMessage(prefix() + color("&cVocê ainda não desbloqueou esta tag. Requisito: &f" + tagRequirement(tag)));
                return;
            }
            data.set(path(player, "tag"), tag);
            save();
            applyTag(player);
            player.sendMessage(prefix() + color("&aTag equipada: &f" + tag));
            player.setDisplayName(getNameplatePrefix(player) + player.getName());
            openTags(player);
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        // Não concede XP, estatísticas ou tags ao quebrar blocos em terrenos de terceiros.
        if (plugin.getClaimsManager() != null && !plugin.getClaimsManager().canEarnProgressAt(player, event.getBlock().getLocation())) return;
        Material m = event.getBlock().getType();
        String skill = null;
        long amount = 0;
        if (isOre(m)) { skill = "MINING"; amount = 8; }
        else if (isLog(m)) { skill = "WOODCUTTING"; amount = 6; }
        else if (isCrop(m)) { skill = "FARMING"; amount = 3; }
        incrementStat(player, "blocks-broken", 1);
        if (isMiningBlock(m)) incrementStat(player, "mining-blocks", 1);
        if (isCrop(m)) incrementStat(player, "crops-harvested", 1);
        if (isLog(m)) incrementStat(player, "wood-chopped", 1);
        if (skill != null) award(player, skill, amount);
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (plugin.getClaimsManager() != null && !plugin.getClaimsManager().canEarnProgressAt(player, event.getBlock().getLocation())) return;
        incrementStat(player, "blocks-placed", 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            incrementStat(event.getPlayer(), "fish-caught", 1);
            award(event.getPlayer(), "FISHING", 15);
        }
    }

    @EventHandler
    public void onMobKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (event.getEntity() instanceof Player victim) {
            if (killer == null || killer.equals(victim)) return;
            String key = "players." + killer.getUniqueId() + ".unique-player-kills";
            List<String> victims = new ArrayList<>(data.getStringList(key));
            String victimId = victim.getUniqueId().toString();
            if (victims.contains(victimId)) return;
            victims.add(victimId);
            data.set(key, victims);
            save();
            incrementStat(killer, "players-killed", 1);
            return;
        }
        if (killer == null) return;
        if (event.getEntity() instanceof EnderDragon || event.getEntity() instanceof Wither
            || event.getEntity() instanceof Warden) {
            incrementStat(killer, "bosses-killed", 1);
            award(killer, "COMBAT", 150);
        } else if (event.getEntity() instanceof Monster) {
            incrementStat(killer, "mobs-killed", 1);
            award(killer, "COMBAT", 12);
        }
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
        Player player = event.getPlayer();
        applyTag(player);
        syncAchievementTags(player);
    }

    private void syncAchievementTags(Player player) {
        List<String> eligible = new ArrayList<>(List.of(
            "AVENTUREIRO", "EXPLORADOR", "MESTRE", "LENDA", "IMORTAL",
            "MINERADOR", "CONSTRUTOR", "CACADOR", "EXTERMINADOR",
            "MATADOR_BOSS", "LENDARIO_BOSS", "PESCADOR", "AGRICULTOR"
        ));
        List<String> unlockedNow = new ArrayList<>();
        for (String tag : eligible) {
            if (tagUnlocked(player, tag) && markAchievementNotified(player, tag)) unlockedNow.add(tag);
        }
        for (int i = 0; i < 500; i++) {
            String tag = "CUSTOM_" + String.format(Locale.ROOT, "%03d", i + 1);
            if (customTagUnlocked(player, tag) && markAchievementNotified(player, tag))
                unlockedNow.add(generatedTagName(tag));
        }
        if (unlockedNow.isEmpty()) return;
        save();
        String preview = String.join(", ", unlockedNow.subList(0, Math.min(3, unlockedNow.size())));
        player.sendMessage(prefix() + color("&d&lCONQUISTAS SINCRONIZADAS! &f" + unlockedNow.size()
            + " tag(s) desbloqueada(s). &7" + preview + (unlockedNow.size() > 3 ? "..." : "") + " Abra /tags."));
        player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
    }

    private boolean markAchievementNotified(Player player, String tag) {
        String notified = path(player, "tag-notified." + tag);
        if (data.getBoolean(notified, false)) return false;
        data.set(notified, true);
        return true;
    }

    private void incrementStat(Player player, String key, long amount) {
        String path = "players." + player.getUniqueId() + ".stats." + key;
        long before = data.getLong(path, 0L);
        long after = before + amount;
        data.set(path, after);
        save();
        if (key.equals("blocks-broken")) {
            // A tag Minerador é validada separadamente por blocos de mineração reais.
            notifyStatTag(player, "CONSTRUTOR", before, after, 500);
        } else if (key.equals("mining-blocks")) {
            notifyStatTag(player, "MINERADOR", before, after, 100);
        } else if (key.equals("mobs-killed")) {
            notifyStatTag(player, "CACADOR", before, after, 100);
            notifyStatTag(player, "EXTERMINADOR", before, after, 500);
        } else if (key.equals("bosses-killed")) {
            notifyStatTag(player, "MATADOR_BOSS", before, after, 1);
            notifyStatTag(player, "LENDARIO_BOSS", before, after, 10);
        } else if (key.equals("fish-caught")) {
            notifyStatTag(player, "PESCADOR", before, after, 100);
        } else if (key.equals("crops-harvested")) {
            notifyStatTag(player, "AGRICULTOR", before, after, 250);
        }
        notifyCustomTagsForStat(player, key);
    }

    private void notifyCustomTagsForStat(Player player, String statKey) {
        int category = switch (statKey) {
            case "overall-level" -> 0;
            case "mining-blocks" -> 1;
            case "mobs-killed" -> 2;
            case "players-killed" -> 3;
            case "blocks-broken" -> 4;
            case "fish-caught" -> 5;
            case "crops-harvested" -> 6;
            case "wood-chopped" -> 7;
            case "bosses-killed" -> 8;
            case "blocks-placed" -> 9;
            default -> -1;
        };
        if (category < 0) return;
        for (int tier = 0; tier < 50; tier++) {
            int index = tier * 10 + category;
            String tag = "CUSTOM_" + String.format(Locale.ROOT, "%03d", index + 1);
            if (!customTagUnlocked(player, tag)) continue;
            String notified = path(player, "tag-notified." + tag);
            if (data.getBoolean(notified, false)) continue;
            data.set(notified, true);
            save();
            player.sendMessage(prefix() + color("&d&lCONQUISTA DESBLOQUEADA! &f[" + generatedTagName(tag) + "] &7- abra /tags."));
            player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
        }
    }

    private void notifyStatTag(Player player, String tag, long before, long after, long required) {
        String notified = path(player, "tag-notified." + tag);
        if (before < required && after >= required && !data.getBoolean(notified, false)) {
            data.set(notified, true);
            save();
            player.sendMessage(prefix() + color("&d&lNOVA TAG DESBLOQUEADA! &f" + tag
                + " &7- abra &f/tags &7para equipar."));
            player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
        }
    }

    private void notifyLevelTags(Player player, int before, int after) {
        int[] levels = {5, 15, 25, 40, 60};
        String[] tags = {"AVENTUREIRO", "EXPLORADOR", "MESTRE", "LENDA", "IMORTAL"};
        for (int i = 0; i < levels.length; i++) {
            String notified = path(player, "tag-notified." + tags[i]);
            if (before < levels[i] && after >= levels[i] && !data.getBoolean(notified, false)) {
                data.set(notified, true);
                player.sendMessage(prefix() + color("&d&lNOVA TAG DESBLOQUEADA! &f" + tags[i]
                    + " &7- abra &f/tags &7para equipar."));
                player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
            }
        }
        save();
    }

    private void award(Player player, String skill, long amount) {
        UUID id = player.getUniqueId();
        String p = "players." + id + ".skills." + skill;
        long before = data.getLong(p + ".xp", 0);
        int oldLevel = calculateLevel(before);
        int oldOverallLevel = overallLevel(id);
        data.set(p + ".xp", before + amount);
        long after = before + amount;
        int newLevel = calculateLevel(after);
        String overallPath = "players." + id + ".overall-xp";
        data.set(overallPath, data.getLong(overallPath, 0) + amount);
        int newOverallLevel = overallLevel(id);
        save();
        notifyLevelTags(player, oldOverallLevel, newOverallLevel);
        notifyCustomTagsForStat(player, "overall-level");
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


    private List<Upgrade> upgrades(String skill) {
        return switch(skill) {
            case "MINING" -> List.of(
                new Upgrade("MINING_EFFICIENCY_IV","Eficiência IV",Material.DIAMOND_PICKAXE,"Haste II permanente",PotionEffectType.HASTE,3,5,25),
                new Upgrade("MINING_STAMINA","Vigor da Mina",Material.SHIELD,"Resistência I permanente",PotionEffectType.RESISTANCE,0,3,10),
                new Upgrade("MINING_POWER","Força do Minerador",Material.IRON_SWORD,"Força I permanente",PotionEffectType.STRENGTH,0,3,15),
                new Upgrade("MINING_REGEN","Regeneração Subterrânea",Material.GOLDEN_APPLE,"Regeneração I permanente",PotionEffectType.REGENERATION,0,4,20),
                new Upgrade("MINING_SPEED","Passos de Caverna",Material.FEATHER,"Velocidade I permanente",PotionEffectType.SPEED,0,3,20),
                new Upgrade("MINING_LUCK","Sorte Mineral",Material.EMERALD,"Sorte II permanente",PotionEffectType.LUCK,1,4,30),
                new Upgrade("MINING_FIRE","Resistência Ígnea",Material.MAGMA_BLOCK,"Resistência ao fogo permanente",PotionEffectType.FIRE_RESISTANCE,0,4,35),
                new Upgrade("MINING_JUMP","Salto em Cavernas",Material.RABBIT_FOOT,"Pulo I permanente",PotionEffectType.JUMP_BOOST,0,3,40),
                new Upgrade("MINING_EFFICIENCY_V","Eficiência V",Material.NETHERITE_PICKAXE,"Haste II permanente",PotionEffectType.HASTE,4,7,60)
            );
            case "COMBAT" -> List.of(
                new Upgrade("COMBAT_STRENGTH_II","Força II",Material.NETHERITE_SWORD,"Força II permanente",PotionEffectType.STRENGTH,1,5,20),
                new Upgrade("COMBAT_RESISTANCE_II","Resistência II",Material.SHIELD,"Resistência II permanente",PotionEffectType.RESISTANCE,1,5,25),
                new Upgrade("COMBAT_SPEED_II","Reflexos de Batalha",Material.FEATHER,"Velocidade II permanente",PotionEffectType.SPEED,1,4,15),
                new Upgrade("COMBAT_REGEN_II","Regeneração II",Material.GOLDEN_APPLE,"Regeneração II permanente",PotionEffectType.REGENERATION,1,6,35),
                new Upgrade("COMBAT_HASTE","Golpe Rápido",Material.IRON_AXE,"Pressa I permanente",PotionEffectType.HASTE,0,3,10),
                new Upgrade("COMBAT_FIRE","Fúria Flamejante",Material.BLAZE_POWDER,"Resistência ao fogo permanente",PotionEffectType.FIRE_RESISTANCE,0,3,30),
                new Upgrade("COMBAT_JUMP","Salto de Combate",Material.RABBIT_FOOT,"Pulo II permanente",PotionEffectType.JUMP_BOOST,1,4,40),
                new Upgrade("COMBAT_ABSORPTION","Coração Extra",Material.TOTEM_OF_UNDYING,"Absorção II permanente",PotionEffectType.ABSORPTION,1,6,50),
                new Upgrade("COMBAT_LUCK","Instinto de Caçador",Material.EMERALD,"Sorte II permanente",PotionEffectType.LUCK,1,4,60)
            );
            case "WOODCUTTING" -> List.of(
                new Upgrade("WOOD_EFFICIENCY_IV","Eficiência IV",Material.DIAMOND_AXE,"Haste II permanente",PotionEffectType.HASTE,3,5,20),
                new Upgrade("WOOD_SPEED_II","Corrida do Lenhador",Material.FEATHER,"Velocidade II permanente",PotionEffectType.SPEED,1,4,15),
                new Upgrade("WOOD_STRENGTH","Braços Fortes",Material.IRON_AXE,"Força I permanente",PotionEffectType.STRENGTH,0,3,10),
                new Upgrade("WOOD_RESISTANCE","Casca Resistente",Material.SHIELD,"Resistência I permanente",PotionEffectType.RESISTANCE,0,3,25),
                new Upgrade("WOOD_REGEN","Recuperação Natural",Material.GOLDEN_APPLE,"Regeneração I permanente",PotionEffectType.REGENERATION,0,4,30),
                new Upgrade("WOOD_JUMP","Agilidade nas Árvores",Material.RABBIT_FOOT,"Pulo II permanente",PotionEffectType.JUMP_BOOST,1,4,35),
                new Upgrade("WOOD_LUCK","Sorte do Lenhador",Material.EMERALD,"Sorte I permanente",PotionEffectType.LUCK,0,3,40),
                new Upgrade("WOOD_FIRE","Coração da Floresta",Material.BLAZE_POWDER,"Resistência ao fogo permanente",PotionEffectType.FIRE_RESISTANCE,0,4,50),
                new Upgrade("WOOD_EFFICIENCY_V","Eficiência V",Material.NETHERITE_AXE,"Haste II permanente",PotionEffectType.HASTE,4,7,65)
            );
            case "FISHING" -> List.of(
                new Upgrade("FISH_WATER","Respiração Aquática",Material.TURTLE_HELMET,"Respiração subaquática permanente",PotionEffectType.WATER_BREATHING,0,4,10),
                new Upgrade("FISH_DOLPHIN","Graça do Golfinho",Material.PRISMARINE_SHARD,"Nado veloz permanente",PotionEffectType.DOLPHINS_GRACE,0,5,20),
                new Upgrade("FISH_LUCK_II","Sorte do Pescador",Material.HEART_OF_THE_SEA,"Sorte II permanente",PotionEffectType.LUCK,1,4,15),
                new Upgrade("FISH_RESISTANCE","Pele de Escamas",Material.TURTLE_SCUTE,"Resistência I permanente",PotionEffectType.RESISTANCE,0,3,25),
                new Upgrade("FISH_REGEN","Recuperação das Marés",Material.GOLDEN_APPLE,"Regeneração I permanente",PotionEffectType.REGENERATION,0,4,30),
                new Upgrade("FISH_SPEED","Correnteza",Material.FEATHER,"Velocidade I permanente",PotionEffectType.SPEED,0,3,35),
                new Upgrade("FISH_JUMP","Salto de Onda",Material.RABBIT_FOOT,"Pulo I permanente",PotionEffectType.JUMP_BOOST,0,3,40),
                new Upgrade("FISH_FIRE","Proteção Térmica",Material.MAGMA_BLOCK,"Resistência ao fogo permanente",PotionEffectType.FIRE_RESISTANCE,0,4,50),
                new Upgrade("FISH_HASTE","Mãos Rápidas",Material.FISHING_ROD,"Pressa I permanente",PotionEffectType.HASTE,0,3,60)
            );
            case "FARMING" -> List.of(
                new Upgrade("FARM_SPEED_II","Passos Ligeiros",Material.FEATHER,"Velocidade II permanente",PotionEffectType.SPEED,1,4,10),
                new Upgrade("FARM_JUMP","Pulo do Campo",Material.RABBIT_FOOT,"Pulo I permanente",PotionEffectType.JUMP_BOOST,0,3,15),
                new Upgrade("FARM_REGEN","Colheita Revigorante",Material.GOLDEN_APPLE,"Regeneração I permanente",PotionEffectType.REGENERATION,0,4,20),
                new Upgrade("FARM_RESISTANCE","Raízes Fortes",Material.SHIELD,"Resistência I permanente",PotionEffectType.RESISTANCE,0,3,25),
                new Upgrade("FARM_HASTE","Mãos de Agricultor",Material.GOLDEN_HOE,"Pressa II permanente",PotionEffectType.HASTE,1,4,30),
                new Upgrade("FARM_LUCK","Sorte da Colheita",Material.EMERALD,"Sorte II permanente",PotionEffectType.LUCK,1,4,35),
                new Upgrade("FARM_ABSORPTION","Energia Natural",Material.HONEY_BOTTLE,"Absorção I permanente",PotionEffectType.ABSORPTION,0,4,40),
                new Upgrade("FARM_FIRE","Proteção Solar",Material.BLAZE_POWDER,"Resistência ao fogo permanente",PotionEffectType.FIRE_RESISTANCE,0,4,50),
                new Upgrade("FARM_STRENGTH","Força da Terra",Material.IRON_AXE,"Força I permanente",PotionEffectType.STRENGTH,0,4,60)
            );
            default -> List.of();
        };
    }
    private int pointsSpent(UUID id,String skill){return Math.max(0,data.getInt("players."+id+".skills."+skill+".points-spent",0));}
    private int availablePoints(UUID id,String skill){return Math.max(0,level(id,skill)-1-pointsSpent(id,skill));}

    private int totalAvailableSkillPoints(UUID id) {
        int total = 0;
        for (String skill : SKILLS) total += availablePoints(id, skill);
        return total;
    }

    public boolean hasJobFlight(Player player) {
        return player != null && data.getBoolean("players." + player.getUniqueId() + ".unlocks.JOB_FLIGHT", false);
    }

    private void buyJobFlight(Player player) {
        UUID id = player.getUniqueId();
        String unlockPath = "players." + id + ".unlocks.JOB_FLIGHT";
        if (data.getBoolean(unlockPath, false)) {
            player.sendMessage(prefix() + color("&aVocê já desbloqueou o voo permanente."));
            openJobs(player);
            return;
        }
        int points = totalAvailableSkillPoints(id);
        if (points < 10) {
            player.sendMessage(prefix() + color("&cVocê precisa de 10 pontos de habilidade somando todos os Jobs. Disponíveis: &e" + points));
            return;
        }
        EconomyMarketKits economy = plugin.getEconomyMarketKits();
        if (economy == null || economy.balance(id) < 100_000_000D) {
            player.sendMessage(prefix() + color("&cVocê precisa de &e100.000.000 moedas &cpara desbloquear o voo."));
            return;
        }
        if (!economy.withdrawBalance(id, 100_000_000D)) {
            player.sendMessage(prefix() + color("&cNão foi possível debitar as moedas. A compra foi cancelada."));
            return;
        }
        Map<String, Integer> oldSpent = new HashMap<>();
        int remaining = 10;
        for (String skill : SKILLS) {
            int available = availablePoints(id, skill);
            if (available <= 0 || remaining <= 0) continue;
            int take = Math.min(available, remaining);
            oldSpent.put(skill, pointsSpent(id, skill));
            data.set("players." + id + ".skills." + skill + ".points-spent", pointsSpent(id, skill) + take);
            remaining -= take;
        }
        data.set(unlockPath, true);
        if (!save()) {
            data.set(unlockPath, false);
            for (Map.Entry<String, Integer> entry : oldSpent.entrySet())
                data.set("players." + id + ".skills." + entry.getKey() + ".points-spent", entry.getValue());
            if (!economy.depositBalance(id, 100_000_000D))
                plugin.getLogger().severe("Falha ao devolver 100.000.000 moedas após falha ao salvar voo de " + id);
            player.sendMessage(prefix() + color("&cA compra falhou ao salvar. O sistema tentou devolver seu dinheiro."));
            return;
        }
        player.sendMessage(prefix() + color("&a&lVOO DESBLOQUEADO! &7Você gastou 100.000.000 moedas e 10 pontos de habilidade."));
        player.sendMessage(prefix() + color("&eSeu voo funciona no seu próprio terreno. Dono/Admin mantém voo livre em qualquer lugar."));
        if (plugin.getClaimsManager() != null) plugin.getClaimsManager().refreshFlightPermission(player);
        player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
        openJobs(player);
    }
    private boolean hasUpgrade(UUID id,String upgrade){return data.getBoolean("players."+id+".unlocks."+upgrade,false);}
    private void openTree(Player player,String skill) {
        if(!List.of(SKILLS).contains(skill))return;
        openTrees.put(player.getUniqueId(),skill);
        Inventory inv=Bukkit.createInventory(null,54,TREE_TITLE);
        UUID id=player.getUniqueId();
        inv.setItem(4,icon(Material.NETHER_STAR,"&d&lÁRVORE: "+label(skill).toUpperCase(Locale.ROOT),
            List.of("&7Nível do trabalho: &e"+level(id,skill)+"&7/100",
                "&7Pontos disponíveis: &a"+availablePoints(id,skill),
                "&8Ganhe níveis neste trabalho para receber pontos."),"TREE_HEADER"));
        List<Upgrade> options=upgrades(skill);
        for(int i=0;i<options.size()&&i<TREE_SLOTS.length;i++){
            Upgrade u=options.get(i);boolean bought=hasUpgrade(id,u.id());
            int points=availablePoints(id,skill);boolean canAfford=points>=u.cost();
            inv.setItem(TREE_SLOTS[i],icon(bought?Material.ENCHANTED_BOOK:u.icon(),
                (bought?"&a✔ ":"&e")+u.name(),
                List.of("&7"+u.description(),"&7Custo: &b"+u.cost()+" pontos",
                    bought?"&aDESBLOQUEADA":canAfford?"&eClique para desbloquear":"&cPontos insuficientes",
                    bought?"&7Habilidade permanente":"&7Disponíveis: &a"+points),
                bought?"OWNED":"BUY_SKILL:"+u.id()));
        }
        inv.setItem(49,icon(Material.ARROW,"&eVoltar aos trabalhos",List.of(),"BACK_JOBS"));
        fillFrame(inv);
        inv.setItem(4,icon(Material.NETHER_STAR,"&d&lÁRVORE: "+label(skill).toUpperCase(Locale.ROOT),
            List.of("&7Nível do trabalho: &e"+level(id,skill)+"&7/100",
                "&7Pontos disponíveis: &a"+availablePoints(id,skill),
                "&8Ganhe níveis neste trabalho para receber pontos."),"TREE_HEADER"));
        inv.setItem(49,icon(Material.ARROW,"&eVoltar aos trabalhos",List.of(),"BACK_JOBS"));
        player.openInventory(inv);
    }
    private void buyUpgrade(Player player,String skill,String upgradeId) {
        Upgrade selected=upgrades(skill).stream().filter(u->u.id().equals(upgradeId)).findFirst().orElse(null);
        if(selected==null)return;
        UUID id=player.getUniqueId();
        if(hasUpgrade(id,selected.id())){player.sendMessage(prefix()+color("&eVocê já desbloqueou essa habilidade."));openTree(player,skill);return;}
        int points=availablePoints(id,skill);
        if(points<selected.cost()){
            player.sendMessage(prefix()+color("&cPontos insuficientes. Você tem &e"+points+" &ce precisa de &e"+selected.cost()+"."));return;
        }
        data.set("players."+id+".skills."+skill+".points-spent",pointsSpent(id,skill)+selected.cost());
        data.set("players."+id+".unlocks."+selected.id(),true);
        save();
        player.sendMessage(prefix()+color("&aHabilidade desbloqueada: &e"+selected.name()+" &7(-"+selected.cost()+" pontos)."));
        player.playSound(player.getLocation(),org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE,0.8f,1.2f);
        applySkillAbilities();openTree(player,skill);
    }


    private Set<PotionEffectType> jobEffectTypes() {
        Set<PotionEffectType> types=new HashSet<>(Set.of(PotionEffectType.HASTE,PotionEffectType.SPEED,PotionEffectType.LUCK));
        for(String skill:SKILLS)for(Upgrade u:upgrades(skill))types.add(u.effect());
        return types;
    }

    private void removeJobEffects(Player player) {
        for(PotionEffectType type:jobEffectTypes())player.removePotionEffect(type);
    }

    public void onCombatStarted(Player player) {
        if(player!=null)removeJobEffects(player);
    }

    public void onCombatEnded(Player player) {
        if(player!=null&&player.isOnline())applySkillAbilities();
    }

    private void applySkillAbilities() {
        for(Player player:Bukkit.getOnlinePlayers()){
            if(plugin.getCombatManager()!=null&&plugin.getCombatManager().isCombatTagged(player)){
                removeJobEffects(player);
                continue;
            }
            UUID id=player.getUniqueId();
            Map<PotionEffectType,Integer> effects=new HashMap<>();
            for(String skill:SKILLS)for(Upgrade u:upgrades(skill))
                if(hasUpgrade(id,u.id())) {
                    int amplifier = u.effect().equals(PotionEffectType.HASTE)
                        ? Math.min(1, u.amplifier()) : u.amplifier();
                    effects.merge(u.effect(), amplifier, Math::max);
                }
            int mining=level(id,"MINING"),wood=level(id,"WOODCUTTING"),farming=level(id,"FARMING"),fishing=level(id,"FISHING");
            String hand=player.getInventory().getItemInMainHand().getType().name();
            if(hand.endsWith("_PICKAXE")&&mining>=10)
                effects.merge(PotionEffectType.HASTE,Math.min(1,mining>=75?2:mining>=35?1:0),Math::max);
            if(hand.endsWith("_AXE")&&wood>=10)
                effects.merge(PotionEffectType.HASTE,Math.min(1,wood>=75?2:wood>=35?1:0),Math::max);
            if(farming>=25)effects.merge(PotionEffectType.SPEED,farming>=75?1:0,Math::max);
            if(fishing>=25)effects.merge(PotionEffectType.LUCK,0,Math::max);
            for(Map.Entry<PotionEffectType,Integer> effect:effects.entrySet()){
                PotionEffect current=player.getPotionEffect(effect.getKey());
                // Haste proveniente de Jobs nunca ultrapassa Haste II (amplifier 1).
                if(effect.getKey().equals(PotionEffectType.HASTE)&&current!=null&&current.getAmplifier()>1){
                    player.removePotionEffect(PotionEffectType.HASTE);
                    current=null;
                }
                if(current==null||current.getAmplifier()<effect.getValue()||current.getDuration()<120000)
                    player.addPotionEffect(new PotionEffect(effect.getKey(),Integer.MAX_VALUE,effect.getValue(),true,false,true),true);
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

    public int getOverallLevel(Player player) { return overallLevel(player.getUniqueId()); }
    public long getOverallXp(Player player) { return overallXp(player.getUniqueId()); }
    public long getOverallXpIntoLevel(Player player) { return xpIntoLevel(overallXp(player.getUniqueId())); }
    public long getOverallXpForNextLevel(Player player) { return xpForNext(overallLevel(player.getUniqueId())); }

    /** Define níveis para testes administrativos e concede os pontos correspondentes. */
    public boolean setLevelsForTesting(Player target, String skill, int requestedLevel) {
        if(target==null || !target.isOnline() || requestedLevel<1 || requestedLevel>100) return false;
        String selected=skill==null?null:skill.toUpperCase(Locale.ROOT);
        if(selected!=null && !List.of(SKILLS).contains(selected)) return false;
        long requiredXp=totalXpForLevel(requestedLevel);
        int oldOverall=overallLevel(target.getUniqueId());
        if(selected==null){
            for(String job:SKILLS)data.set("players."+target.getUniqueId()+".skills."+job+".xp",requiredXp);
        }else{
            data.set("players."+target.getUniqueId()+".skills."+selected+".xp",requiredXp);
        }
        data.set("players."+target.getUniqueId()+".overall-xp",requiredXp);
        if(!save())return false;
        notifyLevelTags(target,oldOverall,overallLevel(target.getUniqueId()));
        applySkillAbilities();
        if(selected==null){
            target.sendMessage(prefix()+color("&aNíveis de todos os trabalhos definidos para &e"+requestedLevel+"&a. Cada profissão recebeu &e"+(requestedLevel-1)+" pontos disponíveis.&r"));
        }else{
            target.sendMessage(prefix()+color("&aTrabalho &e"+label(selected)+" &adefinido no nível &e"+requestedLevel+"&a. Pontos disponíveis: &e"+availablePoints(target.getUniqueId(),selected)+"&a."));
        }
        return true;
    }

    private long totalXpForLevel(int targetLevel) {
        long total=0L;
        for(int current=1;current<targetLevel;current++) total+=xpForNext(current);
        return total;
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

    private boolean isMiningBlock(Material m) {
        if (isOre(m)) return true;
        String n = m.name();
        return n.equals("STONE") || n.equals("DEEPSLATE") || n.equals("COBBLESTONE")
            || n.equals("COBBLED_DEEPSLATE") || n.equals("TUFF") || n.equals("CALCITE")
            || n.equals("GRANITE") || n.equals("DIORITE") || n.equals("ANDESITE")
            || n.equals("BLACKSTONE") || n.equals("BASALT") || n.equals("SMOOTH_BASALT")
            || n.equals("NETHERRACK") || n.equals("END_STONE") || n.equals("TUFF_BRICKS")
            || n.equals("DRIPSTONE_BLOCK") || n.equals("OBSIDIAN") || n.equals("CRYING_OBSIDIAN");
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
        String selected = activeTag(player.getUniqueId());
        if (!tagUnlocked(player, selected)) {
            data.set(path(player, "tag"), "NOVATO");
            save();
        }
        String text = getNameplatePrefix(player);
        player.setDisplayName(text + player.getName());
        player.setPlayerListName(text + player.getName());
    }

    private String path(Player p, String suffix) {
        return "players." + p.getUniqueId() + "." + suffix;
    }

    private boolean save() {
        try { data.save(file); return true; }
        catch (Exception ex) {
            plugin.getLogger().severe("Falha ao salvar progression.yml: " + ex.getMessage());
            return false;
        }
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
