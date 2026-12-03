package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

public final class EconomyMarketKits implements Listener {
    private final CirilandCore plugin;
    private SpawnerManager spawnerManager;
    public void setSpawnerManager(SpawnerManager manager) { this.spawnerManager = manager; }
    private final File economyFile, marketFile;
    private YamlConfiguration economy, market;
    private static final String SHOP = color("&8✦ &5THE WORLD SMP &8- &dCategorias da Loja");
    private static final String SHOP_PAGE = color("&8✦ &5THE WORLD SMP &8- &dCatálogo");
    private static final String SELL_TITLE = color("&8✦ &5THE WORLD SMP &8- &cCentral de Vendas");
    private static final String KIT_SELL_CONFIRM_TITLE = color("&8Confirmar venda de item de kit");
    private final Map<UUID, Runnable> pendingKitSales = new HashMap<>();
    private static final String TRADE_TITLE = color("&8✦ &5THE WORLD SMP &8- &dComprar / Vender");
    private final Map<UUID, Material> tradeMaterialByPlayer = new HashMap<>();
    private final Map<UUID, String> shopCategoryByPlayer = new HashMap<>();
    private final Map<UUID, Integer> shopPageByPlayer = new HashMap<>();
    private static final String[] SHOP_CATEGORIES = {
        "BUILDING","WOOD","STONE","NETHER","END","ORES","DECORATION","TOOLS","COMBAT","FOOD","FARMING","REDSTONE","MOB_DROPS","OTHER","BAGS"
    };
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
        if (name.equals("prazo")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage(prefix() + color("&cUse /prazo dentro do jogo."));
                return true;
            }
            if (args.length != 0) {
                p.sendMessage(prefix() + color("&eUse: /prazo"));
                return true;
            }
            showRankExpiry(p);
            return true;
        }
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
        if (name.equals("give") || name.equals("rankgive") || name.equals("givekit")) {
            giveRank(sender, args);
            return true;
        }
        return false;
    }

    private void openShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, SHOP);
        inv.setItem(4, named(Material.NETHER_STAR, "&d&lTHE WORLD SMP", List.of(
            "&7Mercado completo de sobrevivência",
            "&7Escolha uma categoria para começar"
        )));
        Material[] icons = {
            Material.BRICKS, Material.OAK_LOG, Material.STONE_BRICKS, Material.NETHERRACK,
            Material.END_STONE, Material.DIAMOND_ORE, Material.LANTERN, Material.DIAMOND_PICKAXE,
            Material.NETHERITE_SWORD, Material.COOKED_BEEF, Material.WHEAT, Material.REDSTONE,
            Material.BONE, Material.CHEST, Material.ENDER_CHEST
        };
        String[] labels = {
            "&aConstrução", "&6Madeiras", "&7Pedras e minerais", "&cNether",
            "&dEnd", "&bMinérios e metais", "&dDecoração", "&eFerramentas",
            "&cCombate e armaduras", "&6Comida", "&2Fazenda", "&cRedstone",
            "&5Drops de monstros", "&fOutros itens", "&6Bags"
        };
        int[] slots = {10,12,14,16,19,21,23,25,28,30,32,34,37,39,43};
        for (int i = 0; i < SHOP_CATEGORIES.length; i++) {
            String category = SHOP_CATEGORIES[i];
            int count = category.equals("BAGS") ? 5 : shopItems(category).size();
            List<String> lore = List.of("&7Clique para explorar", "&8Itens disponíveis: &f" + count,
                "&8Organizados por categoria", TAG + "CATEGORY:" + category);
            inv.setItem(slots[i], named(icons[i], labels[i], lore));
        }
        inv.setItem(41, named(Material.SPAWNER, "&6Spawners de Mobs", List.of(
            "&7Do Zombie ao Iron Golem",
            "&7Todos os spawners sem bosses",
            "&eClique para abrir a loja",
            TAG + "CATEGORY:SPAWNERS"
        )));
        inv.setItem(49, named(Material.GOLD_INGOT, "&e&lSeu saldo", List.of(
            "&7Saldo atual: &a" + balance(p.getUniqueId()) + " moedas",
            "&7Os preços de compra e venda são diferentes"
        )));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Fechar a loja")));
        decorateFrame(inv);
        // Controles fixos: saldo no centro inferior e fechar no canto inferior direito.
        inv.setItem(4, named(Material.NETHER_STAR, "&d&lTHE WORLD SMP", List.of(
            "&7Loja organizada por categoria",
            "&7Clique em um grupo para abrir o catálogo"
        )));
        inv.setItem(49, named(Material.GOLD_INGOT, "&e&lSeu saldo", List.of(
            "&7Saldo atual: &a" + balance(p.getUniqueId()) + " moedas",
            "&7Compra e venda possuem valores separados"
        )));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Fechar a loja")));
        p.openInventory(inv);
    }

    private void openShopCategory(Player p, String category, int page) {
        List<Material> items = shopItems(category);
        int maxPage = Math.max(0, (items.size() - 1) / 45);
        int safePage = Math.max(0, Math.min(page, maxPage));
        shopCategoryByPlayer.put(p.getUniqueId(), category);
        shopPageByPlayer.put(p.getUniqueId(), safePage);

        Inventory inv = Bukkit.createInventory(null, 54, SHOP_PAGE);
        int from = safePage * 45;
        int to = Math.min(items.size(), from + 45);
        for (int index = from; index < to; index++) {
            Material material = items.get(index);
            ItemStack display = new ItemStack(material, 1);
            ItemMeta meta = display.getItemMeta();
            meta.setDisplayName(color("&f" + prettyMaterial(material)));
            meta.setLore(List.of(
                color("&7Comprar: &a" + money(buyPrice(material)) + " moedas/un."),
                color("&7Vender: &e" + money(sellPrice(material)) + " moedas/un."),
                color("&8Clique esquerdo: comprar 1"),
                color("&8Shift + esquerdo: comprar uma pilha"),
                color("&8Direito: vender 1 | Shift + direito: vender tudo"),
                TAG + "SHOPITEM:" + material.name()
            ));
            display.setItemMeta(meta);
            inv.setItem(index - from, display);
        }

        inv.setItem(45, named(Material.ARROW, "&ePágina anterior", List.of("&7Voltar uma página")));
        inv.setItem(49, named(Material.BOOK, "&d&l" + categoryLabel(category), List.of(
            "&7Página: &f" + (safePage + 1) + "&7/&f" + (maxPage + 1),
            "&7Itens nesta categoria: &f" + items.size(),
            "&7Saldo: &a" + money(balance(p.getUniqueId()))
        )));
        inv.setItem(53, named(Material.ARROW, "&ePróxima página", List.of("&7Avançar uma página")));
        p.openInventory(inv);
    }

    private List<Material> shopItems(String category) {
        List<Material> result = new ArrayList<>();
        for (Material material : Material.values()) {
            if (!isShopMaterial(material)) continue;
            if (categoryFor(material).equals(category)) result.add(material);
        }
        result.sort(java.util.Comparator
            .comparingInt(this::shopFamilyOrder)
            .thenComparingInt(this::shopTierOrder)
            .thenComparing(Material::name));
        return result;
    }

    private int shopFamilyOrder(Material material) {
        String n = material.name();
        if (n.endsWith("_PICKAXE")) return 0;
        if (n.endsWith("_AXE")) return 1;
        if (n.endsWith("_SHOVEL")) return 2;
        if (n.endsWith("_HOE")) return 3;
        if (n.endsWith("_SWORD")) return 4;
        if (n.endsWith("_HELMET")) return 5;
        if (n.endsWith("_CHESTPLATE")) return 6;
        if (n.endsWith("_LEGGINGS")) return 7;
        if (n.endsWith("_BOOTS")) return 8;
        if (n.equals("BOW")) return 9;
        if (n.equals("CROSSBOW")) return 10;
        if (n.equals("SHIELD")) return 11;
        return 20;
    }

    private int shopTierOrder(Material material) {
        String n = material.name();
        if (n.startsWith("WOODEN_") || n.startsWith("OAK_") || n.startsWith("SPRUCE_")) return 0;
        if (n.startsWith("STONE_") || n.startsWith("COBBLED_DEEPSLATE_")) return 1;
        if (n.startsWith("IRON_")) return 2;
        if (n.startsWith("GOLDEN_")) return 3;
        if (n.startsWith("DIAMOND_")) return 4;
        if (n.startsWith("NETHERITE_")) return 5;
        return 10;
    }

    private boolean isShopMaterial(Material material) {
        if (material == null || material.isAir() || !material.isItem()) return false;
        if (material.name().endsWith("_BOAT") || material.name().endsWith("_CHEST_BOAT")) return false;
        String name = material.name();
        if (name.endsWith("_SPAWN_EGG") || name.equals("EGG") || name.equals("TURTLE_EGG")
            || name.equals("DRAGON_EGG") || name.equals("NETHER_STAR") || name.equals("DRAGON_HEAD")
            || name.equals("SPAWNER") || name.equals("TRIAL_SPAWNER")
            || name.equals("VAULT") || name.equals("END_CRYSTAL")
            || name.endsWith("_BOAT") || name.endsWith("_CHEST_BOAT")) return false;
        return switch (material) {
            case BEDROCK, BARRIER, COMMAND_BLOCK, CHAIN_COMMAND_BLOCK, REPEATING_COMMAND_BLOCK,
                 COMMAND_BLOCK_MINECART, STRUCTURE_BLOCK, STRUCTURE_VOID, JIGSAW, LIGHT,
                 DEBUG_STICK, KNOWLEDGE_BOOK, END_PORTAL, END_GATEWAY, NETHER_PORTAL -> false;
            default -> true;
        };
    }

    private String categoryFor(Material material) {
        String n = material.name();
        if (n.endsWith("_SHULKER_BOX") || n.equals("SHULKER_SHELL")) return "END";
        if (n.contains("ORE") || n.startsWith("RAW_") || n.endsWith("_INGOT") || n.endsWith("_NUGGET")
            || n.equals("DIAMOND") || n.equals("EMERALD") || n.equals("LAPIS_LAZULI")
            || n.equals("COAL") || n.equals("QUARTZ") || n.contains("AMETHYST")
            || n.equals("ANCIENT_DEBRIS")) return "ORES";
        if (n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")
            || n.equals("SHEARS") || n.equals("FISHING_ROD") || n.equals("FLINT_AND_STEEL")
            || n.equals("COMPASS") || n.equals("CLOCK") || n.equals("SPYGLASS") || n.equals("LEAD")) return "TOOLS";
        if (n.endsWith("_SWORD") || n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE")
            || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") || n.equals("BOW") || n.equals("CROSSBOW")
            || n.equals("TRIDENT") || n.equals("SHIELD") || n.equals("MACE") || n.contains("ARROW")) return "COMBAT";
        if (material.isEdible() || n.contains("POTION") || n.equals("MILK_BUCKET")) return "FOOD";
        if (n.contains("SEEDS") || n.contains("SAPLING") || n.contains("CROP") || n.contains("WHEAT")
            || n.contains("CARROT") || n.contains("POTATO") || n.contains("BEETROOT") || n.contains("FARMLAND")
            || n.contains("COMPOSTER") || n.contains("SUGAR_CANE") || n.contains("BONE_MEAL")) return "FARMING";
        if (n.contains("REDSTONE") || n.contains("REPEATER") || n.contains("COMPARATOR") || n.contains("PISTON")
            || n.contains("HOPPER") || n.contains("OBSERVER") || n.contains("DISPENSER") || n.contains("DROPPER")
            || n.contains("DAYLIGHT_DETECTOR") || n.contains("TARGET") || n.contains("LEVER") || n.contains("BUTTON")) return "REDSTONE";
        if (n.contains("BONE") || n.contains("GUNPOWDER") || n.contains("STRING") || n.contains("ROTTEN_FLESH")
            || n.contains("ENDER_PEARL") || n.contains("SLIME_BALL") || n.contains("SPIDER_EYE")
            || n.contains("BLAZE_ROD") || n.contains("GHAST_TEAR") || n.contains("SHULKER_SHELL")
            || n.contains("PHANTOM_MEMBRANE") || n.contains("PRISMARINE_SHARD") || n.contains("INK_SAC")) return "MOB_DROPS";
        if (n.contains("WOOL") || n.contains("CARPET") || n.contains("GLASS") || n.contains("CANDLE")
            || n.contains("FLOWER") || n.contains("TULIP") || n.contains("ORCHID") || n.contains("ROSE")
            || n.contains("BANNER") || n.contains("POT") || n.contains("HEAD") || n.contains("SKULL")
            || n.contains("PAINTING") || n.contains("FRAME") || n.contains("LANTERN") || n.contains("TORCH")
            || n.contains("BED") || n.contains("HANGING_SIGN")) return "DECORATION";
        if (n.endsWith("_LOG") || n.endsWith("_WOOD") || n.endsWith("_PLANKS")
            || n.endsWith("_LEAVES") || n.endsWith("_SAPLING") || n.endsWith("_HANGING_SIGN")
            || n.endsWith("_BOAT") || n.endsWith("_CHEST_BOAT")) return "WOOD";
        if (n.startsWith("NETHER_") || n.startsWith("CRIMSON_") || n.startsWith("WARPED_")
            || n.contains("NETHERRACK") || n.contains("BASALT") || n.contains("BLACKSTONE")
            || n.contains("GLOWSTONE") || n.contains("SOUL_")) return "NETHER";
        if (n.startsWith("END_") || n.startsWith("PURPUR") || n.startsWith("CHORUS")
            || n.contains("SHULKER")) return "END";
        if (n.contains("STONE") || n.contains("COBBLE") || n.contains("DEEPSLATE")
            || n.contains("GRANITE") || n.contains("DIORITE") || n.contains("ANDESITE")
            || n.contains("TUFF") || n.contains("CALCITE") || n.contains("DRIPSTONE")
            || n.contains("BRICKS") || n.contains("SANDSTONE") || n.contains("CONCRETE")
            || n.contains("TERRACOTTA")) return "STONE";
        if (material.isBlock()) return "BUILDING";
        return "OTHER";
    }

    private String categoryLabel(String category) {
        return switch (category) {
            case "BUILDING" -> "Construção";
            case "WOOD" -> "Madeiras";
            case "STONE" -> "Pedras e minerais";
            case "NETHER" -> "Nether";
            case "END" -> "End";
            case "ORES" -> "Minérios e metais";
            case "DECORATION" -> "Decoração";
            case "TOOLS" -> "Ferramentas";
            case "COMBAT" -> "Combate e armaduras";
            case "FOOD" -> "Comida";
            case "FARMING" -> "Fazenda";
            case "REDSTONE" -> "Redstone";
            case "MOB_DROPS" -> "Drops de monstros";
            default -> "Outros itens";
        };
    }

    private String prettyMaterial(Material material) {
        String[] words = material.name().toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (result.length() > 0) result.append(' ');
            result.append(word.substring(0, 1).toUpperCase(java.util.Locale.ROOT)).append(word.substring(1));
        }
        return result.toString();
    }

    private double buyPrice(Material material) {
        String n = material.name();
        if (n.endsWith("_SHULKER_BOX")) return 2200;
        String path = "shop-prices." + material.name() + ".buy";
        if (plugin.getConfig().contains(path)) return Math.max(1.0, plugin.getConfig().getDouble(path));
        if (n.endsWith("_SHULKER_BOX")) return 2200;
        if (n.equals("SUGAR")) return 40;
        if (n.equals("SUGAR_CANE")) return 30;
        if (n.equals("BEACON")) return 12000;
        if (n.equals("ELYTRA")) return 18000;
        if (n.equals("TOTEM_OF_UNDYING")) return 8000;
        if (n.equals("ENCHANTED_GOLDEN_APPLE")) return 4500;
        if (n.equals("NETHER_STAR")) return 7500;
        if (n.equals("NETHERITE_BLOCK")) return 25000;
        if (n.equals("NETHERITE_INGOT")) return 3200;
        if (n.equals("NETHERITE_SCRAP") || n.equals("ANCIENT_DEBRIS")) return 900;
        if (n.startsWith("NETHERITE_")) return 6500;
        if (n.equals("DIAMOND_BLOCK")) return 1800;
        if (n.equals("DIAMOND") || n.contains("DIAMOND_ORE")) return n.equals("DIAMOND") ? 220 : 260;
        if (n.equals("EMERALD_BLOCK")) return 1100;
        if (n.equals("EMERALD") || n.contains("EMERALD_ORE")) return n.equals("EMERALD") ? 130 : 170;
        if (n.equals("SHULKER_SHELL")) return 1400;
        if (n.equals("SHULKER_BOX")) return 2200;
        if (n.equals("GOLD_INGOT") || n.equals("RAW_GOLD")) return 42;
        if (n.equals("IRON_INGOT") || n.equals("RAW_IRON")) return 28;
        if (n.equals("COPPER_INGOT") || n.equals("RAW_COPPER")) return 14;
        if (n.equals("GOLD_BLOCK")) return 360;
        if (n.equals("IRON_BLOCK")) return 240;
        if (n.equals("COAL")) return 9;
        if (n.equals("REDSTONE")) return 12;
        if (n.equals("LAPIS_LAZULI")) return 18;
        if (n.equals("QUARTZ")) return 16;
        if (categoryFor(material).equals("ORES")) return 20;
        if (material.isEdible()) return n.contains("GOLDEN") ? 35 : 7;
        if (categoryFor(material).equals("COMBAT") || categoryFor(material).equals("TOOLS")) {
            if (n.startsWith("NETHERITE_") || n.equals("MACE") || n.equals("TRIDENT")) return 6500;
            if (n.startsWith("DIAMOND_")) return 950;
            if (n.startsWith("IRON_")) return 220;
            if (n.startsWith("GOLDEN_")) return 150;
            if (n.startsWith("STONE_")) return 65;
            if (n.startsWith("WOODEN_")) return 35;
            return 90;
        }
        if (n.endsWith("_LOG") || n.endsWith("_WOOD") || n.endsWith("_STEM") || n.endsWith("_HYPHAE")) return 14;
        if (n.endsWith("_PLANKS")) return 6;
        if (n.endsWith("_SHULKER_BOX")) return 2200;
        if (n.equals("DIRT") || n.equals("COARSE_DIRT") || n.equals("ROOTED_DIRT")) return 2;
        if (n.equals("COBBLESTONE") || n.equals("COBBLED_DEEPSLATE")) return 3;
        if (n.equals("GRAVEL") || n.equals("SAND")) return 4;
        if (n.equals("STONE") || n.equals("DEEPSLATE")) return 5;
        if (n.contains("BRICKS") || n.contains("GLASS") || n.contains("CONCRETE")) return 12;
        if (categoryFor(material).equals("DECORATION")) return 18;
        if (material.isBlock()) return 8;
        return 12;
    }

    private double sellPrice(Material material) {
        if (material.name().endsWith("_SHULKER_BOX")) return 1210.0;
        String path = "shop-prices." + material.name() + ".sell";
        if (plugin.getConfig().contains(path)) return Math.max(1.0, plugin.getConfig().getDouble(path));
        return Math.max(1.0, Math.round(Math.max(1.0, buyPrice(material) * 0.55) * 100.0) / 100.0);
    }

    private double kitTaggedUnitPrice(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta() || !stack.getItemMeta().hasDisplayName()) return -1.0;
        String display = org.bukkit.ChatColor.stripColor(stack.getItemMeta().getDisplayName());
        if (display == null) return -1.0;
        String kit = display.toUpperCase(java.util.Locale.ROOT);
        if (!kit.contains("[INICIANTE]") && !kit.contains("[VIP]") && !kit.contains("[SUPERVIP]")) return -1.0;
        Material material = stack.getType();
        boolean beginner = kit.contains("[INICIANTE]");
        boolean vip = !beginner && kit.contains("[VIP]");
        if (material.name().endsWith("_HELMET") || material.name().endsWith("_CHESTPLATE")
            || material.name().endsWith("_LEGGINGS") || material.name().endsWith("_BOOTS"))
            return beginner ? 300.0 : vip ? 3000.0 : 10000.0;
        if (material.name().endsWith("_PICKAXE")) return beginner ? 300.0 : vip ? 3000.0 : 10000.0;
        if (material.name().endsWith("_AXE")) return beginner ? 250.0 : vip ? 2500.0 : 7000.0;
        if (material.name().endsWith("_SWORD")) return beginner ? 250.0 : vip ? 2500.0 : 9000.0;
        if (material.name().endsWith("_SPEAR")) return beginner ? 200.0 : vip ? 1500.0 : 6000.0;
        if (material == Material.BREAD) return beginner ? 5.0 : 25.0;
        if (material == Material.COOKED_BEEF) return beginner ? 8.0 : 40.0;
        if (material == Material.GOLDEN_APPLE) return vip ? 500.0 : 400.0;
        if (material == Material.ENCHANTED_GOLDEN_APPLE) return 600.0;
        if (material == Material.ENDER_PEARL) return vip ? 250.0 : 200.0;
        if (material == Material.TOTEM_OF_UNDYING) return vip ? 2000.0 : 2000.0;
        if (material == Material.SHULKER_BOX) return 3000.0;
        if (material == Material.NETHERITE_BLOCK) return 1000.0;
        if (material == Material.BEACON) return 2000.0;
        if (material == Material.MACE) return 9000.0;
        if (material == Material.TRIDENT) return vip ? 0.0 : 7000.0;
        if (material == Material.BOW || material == Material.CROSSBOW) return 7000.0;
        if (material == Material.ELYTRA) return 8000.0;
        if (material == Material.FIREWORK_ROCKET) return beginner ? 5.0 : vip ? 100.0 : 50.0;
        if (material == Material.WIND_CHARGE) return beginner ? 10.0 : vip ? 200.0 : 100.0;
        return beginner ? 10.0 : vip ? 50.0 : 100.0;
    }

    private double sellPrice(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return 0.0;
        double kitUnit = kitTaggedUnitPrice(stack);
        if (kitUnit >= 0.0) return Math.round(kitUnit * 100.0) / 100.0;
        double base = sellPrice(stack.getType());
        if (!stack.hasItemMeta() || stack.getEnchantments().isEmpty()) return base;

        // Encantamentos fortes valorizam exponencialmente o item; níveis acima do vanilla
        // também contam. O limite evita overflow e mantém preços calculáveis.
        double power = 0.0;
        for (Map.Entry<org.bukkit.enchantments.Enchantment, Integer> entry : stack.getEnchantments().entrySet()) {
            int level = Math.max(0, Math.min(32767, entry.getValue()));
            double rarity = entry.getKey().isTreasure() ? 1.35 : 1.0;
            power += (double) level * level * rarity;
            if (power >= 3000.0) { power = 3000.0; break; }
        }
        double multiplier = 1.0 + (power * power * 0.5);
        double value = Math.min(1.0e12, base * multiplier);
        String display = stack.getItemMeta().hasDisplayName()
            ? org.bukkit.ChatColor.stripColor(stack.getItemMeta().getDisplayName()) : "";
        // Cada peça encantada do Kit Dono tem piso de 1 milhão; o conjunto completo
        // ultrapassa com folga os 10 milhões pedidos, mesmo sem depender do preço base.
        if (display != null && display.contains("[DONO]")) value = Math.max(value, 1_000_000.0);
        return Math.round(value * 100.0) / 100.0;
    }

    private String money(double value) {
        return String.format(java.util.Locale.US, "%.2f", value);
    }

    private boolean isPlainSellable(ItemStack stack) {
        if(stack==null||stack.getType().isAir()||!stack.getType().isItem())return false;
        String name=stack.getType().name();
        if(name.equals("NETHER_STAR")||name.equals("DRAGON_HEAD")||name.equals("DRAGON_EGG"))return false;
        if(name.endsWith("_BOAT")||name.endsWith("_CHEST_BOAT"))return false;
        if(stack.hasItemMeta()){
            for(NamespacedKey key:stack.getItemMeta().getPersistentDataContainer().getKeys()){
                String id=key.getKey();
                if(id.equals("player_bag")||id.equals("furnace_item_type"))return false;
            }
        }
        if(!stack.hasItemMeta())return true;
        // Nomes, lore e encantamentos de kits são vendáveis; PDC continua protegido
        // para evitar vender ferramentas de terreno, aluguel e itens especiais vinculados.
        return stack.getItemMeta().getPersistentDataContainer().getKeys().isEmpty();
    }

    /** Returns true for recognizable kit equipment that must require explicit sale confirmation. */
    public boolean requiresSaleConfirmation(ItemStack stack) {
        if(stack==null||stack.getType().isAir()||!stack.hasItemMeta()||!stack.getItemMeta().hasDisplayName())return false;
        String display=ChatColor.stripColor(stack.getItemMeta().getDisplayName());
        if(display==null)return false;
        String upper=display.toUpperCase(java.util.Locale.ROOT);
        boolean kit=upper.contains("[INICIANTE]")||upper.contains("[VIP]")||upper.contains("[SUPERVIP]")
            ||upper.contains("[DONO]")||upper.contains("[AJUDANTE]")||upper.contains("[MOD]");
        return kit&&isPlainSellable(stack)&&sellPrice(stack)>0.0;
    }

    /** Opens a separate confirmation before selling kit equipment. */
    public void confirmKitSale(Player player,Runnable confirmedSale) {
        if(player==null||confirmedSale==null)return;
        pendingKitSales.put(player.getUniqueId(),confirmedSale);
        Inventory inv=Bukkit.createInventory(null,27,KIT_SELL_CONFIRM_TITLE);
        inv.setItem(11,named(Material.LIME_CONCRETE,"&a&lCONFIRMAR VENDA",List.of(
            "&7Você está prestes a vender um item de kit.",
            "&cDepois da venda, não será possível recuperar o item.",
            "&eClique para confirmar"
        )));
        inv.setItem(15,named(Material.RED_CONCRETE,"&c&lCANCELAR",List.of("&7Manter o item e voltar")));
        inv.setItem(4,named(Material.GOLD_INGOT,"&6&lATENÇÃO: ITEM DE KIT",List.of(
            "&7Confira o item e o valor antes de continuar.",
            "&7A venda só acontece após sua confirmação."
        )));
        player.openInventory(inv);
    }

    /** Shared sale policy for stored inventories such as Bags and custom furnaces. */
    public boolean isSellableItem(ItemStack stack) {
        return isPlainSellable(stack);
    }

    /** Full sale value of a stack using the same prices as /vender. */
    public double saleValue(ItemStack stack) {
        return isPlainSellable(stack) ? sellPrice(stack) * stack.getAmount() : 0.0;
    }

    private void openSellMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, SELL_TITLE);
        ItemStack[] contents = p.getInventory().getStorageContents();
        int shown = 0;
        for (int slot = 0; slot < contents.length && shown < 45; slot++) {
            ItemStack stack = contents[slot];
            if (!isPlainSellable(stack)) continue;
            ItemStack display = stack.clone();
            ItemMeta meta = display.getItemMeta();
            meta.setLore(List.of(
                color("&7Quantidade: &f" + stack.getAmount()),
                color("&7Valor por unidade: &e" + money(sellPrice(stack))),
                color("&aClique para vender esta pilha"),
                TAG + "SELLSLOT:" + slot
            ));
            display.setItemMeta(meta);
            inv.setItem(shown++, display);
        }
        if (shown == 0) inv.setItem(22, named(Material.BARRIER, "&cNenhum item vendável", List.of("&7Coloque itens comuns no inventário.")));
        inv.setItem(49, named(Material.GOLD_INGOT, "&a&lVENDER TUDO", List.of(
            "&7Vende todos os itens vanilla permitidos",
            "&7no seu inventário.",
            "&eClique para confirmar a venda"
        )));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Fechar a central de vendas")));
        decorateFrame(inv);
        inv.setItem(49, named(Material.GOLD_INGOT, "&a&lVENDER TUDO", List.of(
            "&7Vende todos os itens vanilla permitidos",
            "&7no seu inventário.",
            "&eClique para confirmar a venda"
        )));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Fechar a central de vendas")));
        p.openInventory(inv);
    }

    private void sellSlot(Player p, int slot) {
        if (slot < 0 || slot >= 36) return;
        ItemStack candidate=p.getInventory().getItem(slot);
        if(requiresSaleConfirmation(candidate)){
            confirmKitSale(p,()->sellSlotConfirmed(p,slot));
            return;
        }
        sellSlotConfirmed(p,slot);
    }

    private void sellSlotConfirmed(Player p,int slot) {
        if (slot < 0 || slot >= 36) return;
        ItemStack stack = p.getInventory().getItem(slot);
        if (!isPlainSellable(stack)) return;
        ItemStack original = stack.clone();
        double total = sellPrice(stack) * stack.getAmount();
        p.getInventory().setItem(slot, null);
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) + total);
        if (!saveChecked(economy, economyFile)) {
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - total);
            p.getInventory().setItem(slot, original);
            p.sendMessage(prefix() + color("&cA venda falhou e os itens foram devolvidos."));
            return;
        }
        p.sendMessage(prefix() + color("&aVenda concluída: &e" + money(total) + " moedas."));
        openSellMenu(p);
    }

    private void sellAll(Player p) {
        for(int slot=0;slot<36;slot++){
            if(requiresSaleConfirmation(p.getInventory().getItem(slot))){
                confirmKitSale(p,()->sellAllConfirmed(p));
                return;
            }
        }
        sellAllConfirmed(p);
    }

    private void sellAllConfirmed(Player p) {
        Map<Integer, ItemStack> backup = new HashMap<>();
        double total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            if (!isPlainSellable(stack)) continue;
            backup.put(slot, stack.clone());
            total += sellPrice(stack) * stack.getAmount();
            p.getInventory().setItem(slot, null);
        }
        if (backup.isEmpty()) {
            p.sendMessage(prefix() + color("&cVocê não tem itens vendáveis."));
            return;
        }
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) + total);
        if (!saveChecked(economy, economyFile)) {
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - total);
            for (Map.Entry<Integer, ItemStack> entry : backup.entrySet()) p.getInventory().setItem(entry.getKey(), entry.getValue());
            p.sendMessage(prefix() + color("&cA venda falhou e todos os itens foram devolvidos."));
            return;
        }
        p.sendMessage(prefix() + color("&aInventário vendido por &e" + money(total) + " moedas."));
        openSellMenu(p);
    }

    private void buyMaterial(Player p, Material material, int amount) {
        if (!isShopMaterial(material)) return;
        int quantity = Math.max(1, amount);
        double total = buyPrice(material) * quantity;
        if (balance(p.getUniqueId()) + 0.000001 < total) {
            p.sendMessage(prefix() + color("&cSaldo insuficiente. Você precisa de &e" + money(total) + " moedas."));
            return;
        }
        if (!canFitMaterialCount(p, material, quantity)) {
            p.sendMessage(prefix() + color("&cNão há espaço suficiente no inventário para essa quantidade."));
            return;
        }
        double previous = balance(p.getUniqueId());
        setBalance(p.getUniqueId(), previous - total);
        if (!saveChecked(economy, economyFile)) {
            setBalance(p.getUniqueId(), previous);
            p.sendMessage(prefix() + color("&cFalha ao salvar a compra."));
            return;
        }
        int remaining = quantity;
        while (remaining > 0) {
            int part = Math.min(remaining, material.getMaxStackSize());
            p.getInventory().addItem(new ItemStack(material, part));
            remaining -= part;
        }
        p.sendMessage(prefix() + color("&aComprado: &f" + quantity + "x " + prettyMaterial(material)
            + " &apor &e" + money(total) + " moedas."));
    }

    private boolean canFitMaterialCount(Player p, Material material, int amount) {
        int remaining = amount;
        for (ItemStack content : p.getInventory().getStorageContents()) {
            if (content == null || content.getType().isAir()) remaining -= material.getMaxStackSize();
            else if (content.getType() == material && !content.hasItemMeta())
                remaining -= Math.max(0, material.getMaxStackSize() - content.getAmount());
            if (remaining <= 0) return true;
        }
        return false;
    }

    private int maxBuyable(Player p, Material material) {
        double unit = buyPrice(material);
        if (unit <= 0) return 0;
        int affordable = (int)Math.min(Integer.MAX_VALUE, Math.floor(balance(p.getUniqueId()) / unit));
        int capacity = 0;
        for (ItemStack content : p.getInventory().getStorageContents()) {
            if (content == null || content.getType().isAir()) capacity += material.getMaxStackSize();
            else if (content.getType() == material && !content.hasItemMeta())
                capacity += Math.max(0, material.getMaxStackSize() - content.getAmount());
        }
        return Math.min(affordable, capacity);
    }

    private void openTradeMenu(Player p, Material material) {
        if (!isShopMaterial(material)) return;
        tradeMaterialByPlayer.put(p.getUniqueId(), material);
        Inventory inv = Bukkit.createInventory(null, 54, TRADE_TITLE);
        inv.setItem(4, named(material, "&d&l" + prettyMaterial(material), List.of(
            "&7Escolha a quantidade que deseja negociar",
            "&7Compra: &a" + money(buyPrice(material)) + " moedas/un.",
            "&7Venda: &e" + money(sellPrice(material)) + " moedas/un."
        )));
        int[] sellSlots = {10,19,28,37};
        int[] buySlots = {16,25,34,43};
        int[] amounts = {1,16,64,-1};
        String[] labels = {"1 unidade","16 unidades","64 unidades","Todos"};
        Material[] icons = {Material.PAPER,Material.CHEST,Material.SHULKER_BOX,Material.HOPPER};
        for (int i=0;i<4;i++) {
            String amount = amounts[i] < 0 ? "TODOS" : String.valueOf(amounts[i]);
            inv.setItem(sellSlots[i], named(icons[i], "&c&lVENDER " + labels[i], List.of(
                "&7Quantidade: &f" + amount,
                "&7Você recebe: &e" + (amounts[i] < 0 ? "todo o estoque deste item" : money(sellPrice(material) * amounts[i]) + " moedas"),
                "&eClique para vender",
                TAG + "TRADE:SELL:" + (amounts[i] < 0 ? "ALL" : amounts[i])
            )));
            inv.setItem(buySlots[i], named(icons[i], "&a&lCOMPRAR " + labels[i], List.of(
                "&7Quantidade: &f" + amount,
                "&7Custo: &a" + (amounts[i] < 0 ? "todo o possível" : money(buyPrice(material) * amounts[i]) + " moedas"),
                "&7Máximo agora: &f" + maxBuyable(p, material),
                "&eClique para comprar",
                TAG + "TRADE:BUY:" + (amounts[i] < 0 ? "ALL" : amounts[i])
            )));
        }
        inv.setItem(22, named(Material.NETHER_STAR, "&d✦ THE WORLD SMP ✦", List.of(
            "&7Central de negociação",
            "&7Escolha vender à esquerda",
            "&7ou comprar à direita"
        )));
        inv.setItem(31, named(Material.EMERALD, "&e&lResumo da negociação", List.of(
            "&7Saldo: &a" + money(balance(p.getUniqueId())),
            "&7Unidade de compra: &a" + money(buyPrice(material)),
            "&7Unidade de venda: &e" + money(sellPrice(material))
        )));
        inv.setItem(45, named(Material.ARROW, "&eVoltar à loja", List.of("&7Retornar ao catálogo")));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Fechar este menu")));
        decorateFrame(inv);
        // Reaplica os itens funcionais depois da moldura decorativa.
        inv.setItem(4, named(material, "&d&l" + prettyMaterial(material), List.of(
            "&7Escolha a quantidade que deseja negociar",
            "&7Compra: &a" + money(buyPrice(material)) + " moedas/un.",
            "&7Venda: &e" + money(sellPrice(material)) + " moedas/un."
        )));
        for (int i=0;i<4;i++) {
            String amount = amounts[i] < 0 ? "TODOS" : String.valueOf(amounts[i]);
            inv.setItem(sellSlots[i], named(icons[i], "&c&lVENDER " + labels[i], List.of(
                "&7Quantidade: &f" + amount,
                "&7Você recebe: &e" + (amounts[i] < 0 ? "todo o estoque deste item" : money(sellPrice(material) * amounts[i]) + " moedas"),
                "&eClique para vender", TAG + "TRADE:SELL:" + (amounts[i] < 0 ? "ALL" : amounts[i])
            )));
            inv.setItem(buySlots[i], named(icons[i], "&a&lCOMPRAR " + labels[i], List.of(
                "&7Quantidade: &f" + amount,
                "&7Custo: &a" + (amounts[i] < 0 ? "todo o possível" : money(buyPrice(material) * amounts[i]) + " moedas"),
                "&7Máximo agora: &f" + maxBuyable(p, material),
                "&eClique para comprar", TAG + "TRADE:BUY:" + (amounts[i] < 0 ? "ALL" : amounts[i])
            )));
        }
        inv.setItem(45, named(Material.ARROW, "&eVoltar à loja", List.of("&7Retornar ao catálogo")));
        inv.setItem(53, named(Material.BARRIER, "&cFechar", List.of("&7Fechar este menu")));
        p.openInventory(inv);
    }

    private void sellMaterial(Player p, Material material, int requested) {
        int remaining=requested;
        for(int slot=0;slot<36&&remaining>0;slot++){
            ItemStack stack=p.getInventory().getItem(slot);
            if(stack==null||stack.getType()!=material||!isPlainSellable(stack))continue;
            int take=Math.min(remaining,stack.getAmount());
            if(take>0&&requiresSaleConfirmation(stack)){
                confirmKitSale(p,()->{
                    sellMaterialConfirmed(p,material,requested);
                    openTradeMenu(p,material);
                });
                return;
            }
            remaining-=take;
        }
        sellMaterialConfirmed(p,material,requested);
    }

    private void sellMaterialConfirmed(Player p, Material material, int requested) {
        double unit = sellPrice(material);
        if (unit <= 0) {
            p.sendMessage(prefix() + color("&cEste item não pode ser vendido."));
            return;
        }
        int remaining = requested;
        Map<Integer, ItemStack> backup = new HashMap<>();
        int sold = 0;
        for (int slot = 0; slot < 36 && remaining > 0; slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            if (stack == null || stack.getType() != material || !isPlainSellable(stack)) continue;
            backup.put(slot, stack.clone());
            int take = Math.min(remaining, stack.getAmount());
            sold += take;
            remaining -= take;
            if (take == stack.getAmount()) p.getInventory().setItem(slot, null);
            else {
                ItemStack updated = stack.clone();
                updated.setAmount(stack.getAmount() - take);
                p.getInventory().setItem(slot, updated);
            }
        }
        if (sold == 0) {
            p.sendMessage(prefix() + color("&cVocê não tem esse item em formato vendável."));
            return;
        }
        double total = unit * sold;
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) + total);
        if (!saveChecked(economy, economyFile)) {
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - total);
            for (Map.Entry<Integer, ItemStack> entry : backup.entrySet()) p.getInventory().setItem(entry.getKey(), entry.getValue());
            p.sendMessage(prefix() + color("&cFalha na venda. Seus itens foram devolvidos."));
            return;
        }
        p.sendMessage(prefix() + color("&aVendidos &f" + sold + "x " + prettyMaterial(material)
            + " &apor &e" + money(total) + " moedas."));
    }

    private void sellHand(Player p) {
        openSellMenu(p);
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
        ItemStack hand=p.getInventory().getItemInMainHand();
        if(requiresSaleConfirmation(hand)){
            confirmKitSale(p,()->createListingConfirmed(p,price));
            return;
        }
        createListingConfirmed(p,price);
    }

    private void createListingConfirmed(Player p,double price) {
        if (price <= 0 || price > 100000000) { p.sendMessage(prefix() + color("&cPreço inválido.")); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(prefix() + color("&cSegure o item que deseja anunciar.")); return; }
        if (!isPlainSellable(hand)) {
            p.sendMessage(prefix() + color("&cEsse item é especial/protegido e não pode ser vendido."));
            return;
        }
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
        if (!title.equals(SHOP) && !title.equals(SHOP_PAGE) && !title.equals(TRADE_TITLE) && !title.equals(SELL_TITLE)
            && !title.equals(MARKET) && !title.equals(KIT_TITLE) && !title.equals(KIT_SELL_CONFIRM_TITLE)) return;
        e.setCancelled(true);
        int raw = e.getRawSlot();
        if (raw < 0 || raw >= e.getView().getTopInventory().getSize()) return;

        if(title.equals(KIT_SELL_CONFIRM_TITLE)){
            if(raw==11){
                Runnable action=pendingKitSales.remove(p.getUniqueId());
                p.closeInventory();
                if(action!=null)action.run();
            }else if(raw==15){
                pendingKitSales.remove(p.getUniqueId());
                p.closeInventory();
                p.sendMessage(prefix()+color("&eVenda cancelada. Seu item de kit foi mantido."));
            }
            return;
        }

        if (title.equals(SHOP)) {
            if (raw == 53) { p.closeInventory(); return; }
            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
            String tag = clicked.getItemMeta().getLore().stream().filter(line -> line.startsWith(TAG)).findFirst().orElse("");
            if (tag.startsWith(TAG + "CATEGORY:")) {
                String category = tag.substring((TAG + "CATEGORY:").length());
                if (category.equals("SPAWNERS") && spawnerManager != null) spawnerManager.openShop(p);
                else if (category.equals("BAGS") && plugin.getBagManager() != null) plugin.getBagManager().openShopMenu(p);
                else openShopCategory(p, category, 0);
            }
            return;
        }

        if (title.equals(SHOP_PAGE)) {
            String category = shopCategoryByPlayer.getOrDefault(p.getUniqueId(), "BLOCKS");
            int page = shopPageByPlayer.getOrDefault(p.getUniqueId(), 0);
            if (raw == 45) { openShopCategory(p, category, page - 1); return; }
            if (raw == 49) { openShop(p); return; }
            if (raw == 53) { openShopCategory(p, category, page + 1); return; }

            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
            String tag = clicked.getItemMeta().getLore().stream().filter(line -> line.startsWith(TAG)).findFirst().orElse("");
            if (!tag.startsWith(TAG + "SHOPITEM:")) return;
            Material material = Material.matchMaterial(tag.substring((TAG + "SHOPITEM:").length()));
            if (material == null) return;
            openTradeMenu(p, material);
            return;
        }

        if (title.equals(TRADE_TITLE)) {
            if (raw == 53) { p.closeInventory(); return; }
            if (raw == 45) {
                openShopCategory(p, shopCategoryByPlayer.getOrDefault(p.getUniqueId(), "BUILDING"),
                    shopPageByPlayer.getOrDefault(p.getUniqueId(), 0));
                return;
            }
            ItemStack selected = e.getCurrentItem();
            if (selected == null || !selected.hasItemMeta() || selected.getItemMeta().getLore() == null) return;
            String tag = selected.getItemMeta().getLore().stream()
                .filter(line -> line.startsWith(TAG + "TRADE:")).findFirst().orElse("");
            if (!tag.startsWith(TAG + "TRADE:")) return;
            Material material = tradeMaterialByPlayer.get(p.getUniqueId());
            if (material == null) { p.closeInventory(); return; }
            String[] parts = tag.substring((TAG + "TRADE:").length()).split(":");
            if (parts.length != 2) return;
            boolean sell = parts[0].equals("SELL");
            int amount;
            if (parts[1].equals("ALL")) {
                if (sell) {
                    amount = 0;
                    for (int slot=0;slot<36;slot++) {
                        ItemStack stack=p.getInventory().getItem(slot);
                        if (stack!=null && stack.getType()==material && isPlainSellable(stack)) amount+=stack.getAmount();
                    }
                } else amount = maxBuyable(p, material);
            } else {
                try { amount = Integer.parseInt(parts[1]); } catch (NumberFormatException ex) { return; }
            }
            if (amount <= 0) {
                p.sendMessage(prefix() + color("&cNão há quantidade disponível para essa operação."));
                openTradeMenu(p, material);
                return;
            }
            if (sell) sellMaterial(p, material, amount);
            else buyMaterial(p, material, amount);
            if (p.getOpenInventory().getTitle().equals(SHOP_PAGE)
                || p.getOpenInventory().getTitle().equals(KIT_SELL_CONFIRM_TITLE)) return;
            openTradeMenu(p, material);
            return;
        }

        if (title.equals(SELL_TITLE)) {
            if (raw == 53) { p.closeInventory(); return; }
            if (raw == 49) { sellAll(p); return; }
            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
            for (String line : clicked.getItemMeta().getLore()) {
                if (line.startsWith(TAG + "SELLSLOT:")) {
                    try { sellSlot(p, Integer.parseInt(line.substring((TAG + "SELLSLOT:").length()))); }
                    catch (NumberFormatException ignored) { }
                    return;
                }
            }
            return;
        }

        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
        String tag = clicked.getItemMeta().getLore().stream().filter(line -> line.startsWith(TAG)).findFirst().orElse("");
        if (title.equals(KIT_TITLE) && tag.startsWith(TAG + "KIT:")) {
            String kit = tag.substring((TAG + "KIT:").length());
            giveKit(p, new String[]{kit});
            return;
        }
        if (title.equals(MARKET) && tag.startsWith(TAG + "MARKET:")) {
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

    @EventHandler
    public void closeKitSaleConfirmation(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if(event.getView().getTitle().equals(KIT_SELL_CONFIRM_TITLE))
            pendingKitSales.remove(event.getPlayer().getUniqueId());
    }

    private void giveKit(Player p, String[] args) {
        if (args.length == 0) { openKitMenu(p); return; }
        String kit = args[0].toLowerCase(java.util.Locale.ROOT);
        if (kit.equals("meu")) kit = "dono";
        if (kit.equals("iniciante")) kit = "inicial";
        String role = plugin.getProgressionManager() == null ? "" : plugin.getProgressionManager().staffRole(p);
        boolean ownerIdentity = plugin.getProgressionManager() != null
            && plugin.getProgressionManager().isServerOwner(p);
        String permission = switch (kit) {
            case "inicial", "comida", "protecao" -> "ciriland.kit." + kit;
            case "vip" -> "ciriland.rank.vip";
            case "supervip" -> "ciriland.rank.supervip";
            case "dono" -> "ciriland.kit.dono";
            case "ajudante", "mod", "pro", "promotor" -> null;
            default -> null;
        };
        boolean ownerAccess = ownerIdentity || p.hasPermission("ciriland.kit.dono")
            || p.hasPermission("ciriland.rank.dono") || p.hasPermission("ciriland.admin") || p.isOp();
        boolean promotorAccess = plugin.getProgressionManager() != null
            && plugin.getProgressionManager().hasStaffTag(p, "PROMOTOR");
        boolean staffKitAllowed = (kit.equals("ajudante") && (role.equals("AJUDANTE") || role.equals("MOD")))
            || (kit.equals("mod") && role.equals("MOD"));
        boolean staffGeneralKit = !role.isEmpty() && !kit.equals("dono");
        if (kit.equals("pro") && !ownerAccess && (plugin.getProgressionManager() == null
            || !plugin.getProgressionManager().hasProKitRequirements(p))) {
            long mobs = plugin.getProgressionManager() == null ? 0L : plugin.getProgressionManager().getStat(p, "mobs-killed");
            long players = plugin.getProgressionManager() == null ? 0L : plugin.getProgressionManager().getStat(p, "players-killed");
            p.sendMessage(prefix() + color("&cKit PRO bloqueado. Requisitos: &f1000 mobs &7(&e" + mobs
                + "&7/1000) e &f50 jogadores diferentes no PvP &7(&e" + players + "&7/50)."));
            return;
        }
        if (permission == null && !kit.equals("ajudante") && !kit.equals("mod") && !kit.equals("pro") && !kit.equals("promotor")) {
            p.sendMessage(prefix() + color("&cKit não encontrado.")); return;
        }
        if (kit.equals("dono") && !ownerAccess) {
            p.sendMessage(prefix() + color("&cO Kit Dono é exclusivo do proprietário.")); return;
        }
        if ((kit.equals("ajudante") || kit.equals("mod")) && !ownerAccess && !staffKitAllowed) {
            p.sendMessage(prefix() + color("&cVocê não tem acesso a esse kit de equipe.")); return;
        }
        if (kit.equals("promotor") && !ownerAccess && !promotorAccess) {
            p.sendMessage(prefix() + color("&cO Kit Promotor é exclusivo de quem possui a TAG PROMOTOR.")); return;
        }
        if (!ownerAccess && !staffGeneralKit && !hasStoredRank(p, kit)
            && (permission == null || !p.hasPermission(permission))
            && !(kit.equals("promotor") && promotorAccess)) {
            p.sendMessage(prefix() + color("&cVocê não tem acesso a esse kit.")); return;
        }
        long cooldown = plugin.getConfig().getLong("kits.cooldowns-seconds." + kit,
            switch (kit) {
                case "inicial", "iniciante" -> 3600L;
                case "comida" -> 7200L;
                case "protecao" -> 1800L;
                case "vip" -> 604800L;
                case "supervip" -> 1209600L;
                case "pro" -> 86400L;
                default -> plugin.getConfig().getLong("kits.cooldown-seconds", 86400L);
            });
        // As contas proprietárias Cirilo01 e Maedocirilo01 não têm cooldown de kits.
        if (ownerAccess || !role.isEmpty()) cooldown = 0L; // Dono/Admin podem resgatar qualquer kit sem cooldown.
        String cooldownPath = "kit-cooldowns." + p.getUniqueId() + "." + kit;
        long now = System.currentTimeMillis() / 1000L;
        long next = economy.getLong(cooldownPath, 0);
        // Corrige registros antigos gravados com recargas maiores que a configuração atual.
        if (next > now && next - now > cooldown + 60L) {
            next = 0L;
            economy.set(cooldownPath, 0L);
            save(economy, economyFile);
        }
        if (!ownerAccess && role.isEmpty() && now < next) {
            long remaining = next - now;
            p.sendMessage(prefix() + color("&cAguarde ") + (remaining / 3600) + "h " + ((remaining % 3600) / 60) + "m para pegar este kit novamente.");
            return;
        }
        switch (kit) {
            case "inicial" -> {
                giveKitEnchanted(p, kit, Material.STONE_SWORD, 1, "sharpness:1", "unbreaking:1");
                giveKitEnchanted(p, kit, Material.IRON_PICKAXE, 1, "efficiency:1", "unbreaking:1");
                giveKitEnchanted(p, kit, Material.IRON_AXE, 1, "efficiency:1", "unbreaking:1");
                giveKitEnchanted(p, kit, Material.IRON_SHOVEL, 1, "efficiency:1", "unbreaking:1");
                giveKitEnchanted(p, kit, Material.IRON_HOE, 1, "efficiency:1", "unbreaking:1");
                giveArmor(p, kit, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, 1, 1);
                giveKitItem(p, Material.BREAD, 24, kit);
                giveKitItem(p, Material.COOKED_BEEF, 16, kit);
                giveKitByMaterialName(p, kit, "WOODEN_SPEAR", 1, "sharpness:1", "unbreaking:1");
                giveKitItem(p, Material.FIREWORK_ROCKET, 8, kit);
                giveKitItem(p, Material.WIND_CHARGE, 4, kit);
            }
            case "comida" -> { giveKitItem(p, Material.COOKED_BEEF, 32, kit); giveKitItem(p, Material.GOLDEN_CARROT, 16, kit); }
            case "protecao" -> { p.getInventory().addItem(createProtectionShovel()); }
            case "vip" -> {
                giveKitEnchanted(p, kit, Material.DIAMOND_SWORD, 1, "sharpness:3", "unbreaking:2", "fire_aspect:1", "looting:2");
                giveKitEnchanted(p, kit, Material.DIAMOND_PICKAXE, 1, "efficiency:3", "unbreaking:2", "fortune:2");
                giveKitEnchanted(p, kit, Material.DIAMOND_AXE, 1, "efficiency:3", "unbreaking:2");
                giveKitEnchanted(p, kit, Material.DIAMOND_SHOVEL, 1, "efficiency:3", "unbreaking:2");
                giveKitEnchanted(p, kit, Material.DIAMOND_HOE, 1, "efficiency:3", "unbreaking:2");
                giveArmor(p, kit, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 3, 2);
                giveKitItem(p, Material.GOLDEN_APPLE, 8, kit);
                giveKitItem(p, Material.ENDER_PEARL, 8, kit);
                giveKitItem(p, Material.TOTEM_OF_UNDYING, 1, kit);
                giveKitByMaterialName(p, kit, "IRON_SPEAR", 1, "sharpness:2", "unbreaking:2", "lunge:2");
                giveKitItem(p, Material.FIREWORK_ROCKET, 16, kit);
                giveKitItem(p, Material.WIND_CHARGE, 8, kit);
            }
            case "supervip" -> {
                giveKitEnchanted(p, kit, Material.NETHERITE_SWORD, 1, "sharpness:5", "unbreaking:3", "fire_aspect:2", "looting:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_PICKAXE, 1, "efficiency:5", "unbreaking:3", "fortune:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_AXE, 1, "efficiency:5", "unbreaking:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_SHOVEL, 1, "efficiency:5", "unbreaking:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_HOE, 1, "efficiency:5", "unbreaking:3", "mending:1");
                giveArmor(p, kit, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, 4, 3);
                giveKitEnchanted(p, kit, Material.MACE, 1, "density:4", "wind_burst:2", "unbreaking:3", "mending:1");
                giveKitEnchanted(p, kit, Material.TRIDENT, 1, "impaling:5", "loyalty:3", "channeling:1", "unbreaking:3", "mending:1");
                giveKitItem(p, Material.SHULKER_BOX, 1, kit);
                giveKitItem(p, Material.TOTEM_OF_UNDYING, 2, kit);
                giveKitItem(p, Material.GOLDEN_APPLE, 16, kit);
                giveKitItem(p, Material.ENDER_PEARL, 16, kit);
                giveKitByMaterialName(p, kit, "DIAMOND_SPEAR", 1, "sharpness:4", "unbreaking:3", "mending:1", "lunge:3");
                giveKitItem(p, Material.FIREWORK_ROCKET, 32, kit);
                giveKitItem(p, Material.WIND_CHARGE, 16, kit);
            }
            case "ajudante" -> giveStaffKitLoadout(p, kit, 6);
            case "mod" -> giveStaffKitLoadout(p, kit, 8);
            case "promotor" -> giveStaffKitLoadout(p, kit, 10, 5);
            case "pro" -> {
                // Kit PRO: mesmo patamar de encantamentos do SuperVIP, liberado por feitos de PvE e PvP.
                giveKitEnchanted(p, kit, Material.NETHERITE_SWORD, 1, "sharpness:5", "unbreaking:3", "fire_aspect:2", "looting:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_PICKAXE, 1, "efficiency:5", "unbreaking:3", "fortune:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_AXE, 1, "efficiency:5", "unbreaking:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_SHOVEL, 1, "efficiency:5", "unbreaking:3", "mending:1");
                giveKitEnchanted(p, kit, Material.NETHERITE_HOE, 1, "efficiency:5", "unbreaking:3", "mending:1");
                giveArmor(p, kit, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, 4, 3);
                giveKitEnchanted(p, kit, Material.MACE, 1, "density:4", "wind_burst:2", "unbreaking:3", "mending:1");
                giveKitEnchanted(p, kit, Material.TRIDENT, 1, "impaling:5", "loyalty:3", "channeling:1", "unbreaking:3", "mending:1");
                giveKitItem(p, Material.TOTEM_OF_UNDYING, 1, kit);
                giveKitItem(p, Material.GOLDEN_APPLE, 16, kit);
                giveKitItem(p, Material.ENDER_PEARL, 16, kit);
                giveKitItem(p, Material.FIREWORK_ROCKET, 32, kit);
                giveKitItem(p, Material.WIND_CHARGE, 16, kit);
            }
            case "dono" -> {
                giveKitEnchanted(p, kit, Material.NETHERITE_SWORD, 1, "sharpness:10", "unbreaking:10", "fire_aspect:10", "looting:10", "mending:10");
                giveKitEnchanted(p, kit, Material.NETHERITE_PICKAXE, 1, "efficiency:10", "unbreaking:10", "fortune:10", "mending:10");
                giveKitEnchanted(p, kit, Material.NETHERITE_AXE, 1, "efficiency:10", "unbreaking:10", "sharpness:10", "mending:10");
                giveKitEnchanted(p, kit, Material.NETHERITE_SHOVEL, 1, "efficiency:10", "unbreaking:10", "silk_touch:10", "mending:10");
                giveKitEnchanted(p, kit, Material.NETHERITE_HOE, 1, "efficiency:10", "unbreaking:10", "fortune:10", "mending:10");
                giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_HELMET, 1, "SILENCE", "AMETHYST", "protection:10", "unbreaking:10", "mending:10", "respiration:10", "aqua_affinity:10");
                giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_CHESTPLATE, 1, "SILENCE", "AMETHYST", "protection:10", "unbreaking:10", "mending:10", "thorns:10");
                giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_LEGGINGS, 1, "SILENCE", "AMETHYST", "protection:10", "unbreaking:10", "mending:10", "swift_sneak:10");
                giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_BOOTS, 1, "SILENCE", "AMETHYST", "protection:10", "unbreaking:10", "mending:10", "feather_falling:10", "depth_strider:10", "soul_speed:10");
                giveKitEnchanted(p, kit, Material.MACE, 1, "density:10", "wind_burst:4", "breach:10", "unbreaking:10", "mending:10");
                giveKitEnchanted(p, kit, Material.TRIDENT, 1, "impaling:10", "loyalty:10", "channeling:10", "unbreaking:10", "mending:10");
                giveKitEnchanted(p, kit, Material.BOW, 1, "power:10", "punch:10", "flame:10", "infinity:10", "unbreaking:10");
                giveKitEnchanted(p, kit, Material.CROSSBOW, 1, "quick_charge:10", "multishot:10", "piercing:10", "unbreaking:10", "mending:10");
                giveKitEnchanted(p, kit, Material.ELYTRA, 1, "unbreaking:10", "mending:10");
                giveKitItem(p, Material.SHULKER_BOX, 3, kit);
                giveKitItem(p, Material.TOTEM_OF_UNDYING, 8, kit);
                giveKitItem(p, Material.ENCHANTED_GOLDEN_APPLE, 16, kit);
                giveKitItem(p, Material.GOLDEN_APPLE, 32, kit);
                giveKitItem(p, Material.ENDER_PEARL, 32, kit);
                giveKitItem(p, Material.NETHERITE_BLOCK, 8, kit);
                giveKitItem(p, Material.BEACON, 2, kit);
                giveKitByMaterialName(p, kit, "NETHERITE_SPEAR", 1, "sharpness:10", "unbreaking:10", "mending:10", "fire_aspect:10", "lunge:3");
                giveKitItem(p, Material.FIREWORK_ROCKET, 64, kit);
                giveKitItem(p, Material.WIND_CHARGE, 32, kit);
            }
        }
        if (plugin.getBagManager() != null) {
            if (kit.equals("dono") || kit.equals("ajudante") || kit.equals("mod") || kit.equals("promotor")) {
                plugin.getBagManager().giveKitBag(p);
            } else if (kit.equals("vip") || kit.equals("supervip") || kit.equals("pro")) {
                // VIP, SuperVIP e PRO recebem sua Bag ao resgatar o kit.
                // PRO e SuperVIP usam a capacidade de 50 baús solicitada.
                plugin.getBagManager().giveRankBag(p, 50);
            }
        }
        economy.set(cooldownPath, now + cooldown);
        save(economy, economyFile);
        p.sendMessage(prefix() + color("&aKit &f") + kit + " &arecebido!");
    }

    private void giveStaffKitLoadout(Player p, String kit, int level) {
        giveStaffKitLoadout(p, kit, level, 1);
    }

    private void giveStaffKitLoadout(Player p, String kit, int level, int amount) {
        String ench = Integer.toString(level);
        // Ferramentas primeiro, na ordem dos slots, seguidas pela armadura com Silence + ametista.
        giveKitEnchanted(p, kit, Material.NETHERITE_SWORD, amount, "sharpness:"+ench, "unbreaking:"+ench, "fire_aspect:"+ench, "looting:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.NETHERITE_PICKAXE, amount, "efficiency:"+ench, "unbreaking:"+ench, "fortune:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.NETHERITE_AXE, amount, "efficiency:"+ench, "unbreaking:"+ench, "sharpness:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.NETHERITE_SHOVEL, amount, "efficiency:"+ench, "unbreaking:"+ench, "silk_touch:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.NETHERITE_HOE, amount, "efficiency:"+ench, "unbreaking:"+ench, "fortune:"+ench, "mending:"+ench);
        giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_HELMET, amount, "SILENCE", "AMETHYST", "protection:"+ench, "unbreaking:"+ench, "mending:"+ench, "respiration:"+ench, "aqua_affinity:"+ench);
        giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_CHESTPLATE, amount, "SILENCE", "AMETHYST", "protection:"+ench, "unbreaking:"+ench, "mending:"+ench, "thorns:"+ench);
        giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_LEGGINGS, amount, "SILENCE", "AMETHYST", "protection:"+ench, "unbreaking:"+ench, "mending:"+ench, "swift_sneak:"+ench);
        giveTrimmedKitEnchanted(p, kit, Material.NETHERITE_BOOTS, amount, "SILENCE", "AMETHYST", "protection:"+ench, "unbreaking:"+ench, "mending:"+ench, "feather_falling:"+ench, "depth_strider:"+ench, "soul_speed:"+ench);
        giveKitEnchanted(p, kit, Material.MACE, amount, "density:"+ench, "wind_burst:4", "breach:"+ench, "unbreaking:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.TRIDENT, amount, "impaling:"+ench, "loyalty:"+ench, "channeling:"+ench, "unbreaking:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.BOW, amount, "power:"+ench, "punch:"+ench, "flame:"+ench, "infinity:"+ench, "unbreaking:"+ench);
        giveKitEnchanted(p, kit, Material.CROSSBOW, amount, "quick_charge:"+ench, "multishot:"+ench, "piercing:"+ench, "unbreaking:"+ench, "mending:"+ench);
        giveKitEnchanted(p, kit, Material.ELYTRA, amount, "unbreaking:"+ench, "mending:"+ench);
        giveKitItem(p, Material.SHULKER_BOX, amount, kit);
        giveKitItem(p, Material.TOTEM_OF_UNDYING, amount, kit);
        giveKitItem(p, Material.ENCHANTED_GOLDEN_APPLE, amount, kit);
        giveKitItem(p, Material.GOLDEN_APPLE, amount, kit);
        giveKitItem(p, Material.ENDER_PEARL, amount, kit);
        giveKitItem(p, Material.NETHERITE_BLOCK, amount, kit);
        giveKitItem(p, Material.BEACON, amount, kit);
        giveKitByMaterialName(p, kit, "NETHERITE_SPEAR", amount, "sharpness:"+ench, "unbreaking:"+ench, "mending:"+ench, "fire_aspect:"+ench, "lunge:3");
        giveKitItem(p, Material.FIREWORK_ROCKET, amount, kit);
        giveKitItem(p, Material.WIND_CHARGE, amount, kit);
    }

    private boolean hasStoredRank(Player player, String requested) {
        String rank = storedRank(player);
        return requested.equals(rank) || (requested.equals("vip") && rank.equals("supervip"));
    }

    public String storedRank(Player player) {
        String id = player.getUniqueId().toString();
        long expires = economy.getLong("player-rank-expiry." + id, 0L);
        if (expires > 0L && System.currentTimeMillis() >= expires) {
            economy.set("player-ranks." + id, null);
            economy.set("player-rank-expiry." + id, null);
            saveChecked(economy, economyFile);
            player.sendMessage(prefix() + color("&cSeu cargo VIP expirou."));
            return "";
        }
        return economy.getString("player-ranks." + id, "").toLowerCase(java.util.Locale.ROOT);
    }

    private void giveRank(CommandSender sender, String[] args) {
        boolean staffDonor = sender instanceof Player staffPlayer
            && plugin.getProgressionManager() != null
            && !plugin.getProgressionManager().staffRole(staffPlayer).isEmpty();
        boolean authorized = staffDonor || (sender instanceof Player player
            ? (player.getName().equalsIgnoreCase("Cirilo01") || player.getName().equalsIgnoreCase("Maedocirilo01")
                || player.getName().equalsIgnoreCase("DreamPvP3617")) || player.hasPermission("ciriland.admin") || player.isOp()
            : sender.hasPermission("ciriland.admin"));
        if (!authorized) {
            sender.sendMessage(prefix() + color("&cSomente o dono ou um administrador pode doar ranks."));
            return;
        }
        if (staffDonor && !(args.length == 4 && args[0].equalsIgnoreCase("cargo")
            || args.length == 3 && args[0].equalsIgnoreCase("cargo")
            || args.length == 2 && (args[0].equalsIgnoreCase("vip") || args[0].equalsIgnoreCase("supervip")))) {
            sender.sendMessage(prefix() + color("&cA equipe só pode doar VIP e SuperVIP. TAGs e kits de equipe são exclusivos do dono."));
            return;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("TAG")) {
            boolean ownerOnly = sender instanceof Player owner
                && plugin.getProgressionManager() != null
                && plugin.getProgressionManager().isServerOwner(owner);
            if (!ownerOnly) {
                sender.sendMessage(prefix() + color("&cSomente o dono pode conceder TAGs."));
                return;
            }
            if (plugin.getProgressionManager() == null) {
                sender.sendMessage(prefix() + color("&cO sistema de tags não está disponível."));
                return;
            }
            String requestedTag;
            String targetName;
            if (args.length == 2) {
                requestedTag = "CONTENT_CREATOR";
                targetName = args[1];
            } else if (args.length == 3) {
                requestedTag = args[1].equalsIgnoreCase("CONTENTCREATOR") ? "CONTENT_CREATOR"
                    : args[1].toUpperCase(java.util.Locale.ROOT);
                targetName = args[2];
            } else {
                sender.sendMessage(prefix() + color("&eUse: /give TAG <TAG_ID> <jogador>. Para Content Creator: /give TAG <jogador>."));
                return;
            }
            Player target = Bukkit.getPlayerExact(targetName);
            if (target == null) {
                sender.sendMessage(prefix() + color("&cO jogador precisa estar online para receber a tag."));
                return;
            }
            boolean granted = requestedTag.equals("AJUDANTE") || requestedTag.equals("MOD") || requestedTag.equals("PROMOTOR")
                ? plugin.getProgressionManager().grantStaffTag(target, requestedTag)
                : plugin.getProgressionManager().grantTag(target, requestedTag);
            if (!granted) {
                sender.sendMessage(prefix() + color("&cTAG inválida ou não foi possível salvar: &f" + requestedTag));
                return;
            }
            sender.sendMessage(prefix() + color("&aTAG &f[" + requestedTag + "] &aconcedida para &f" + target.getName() + "&a."));
            return;
        }
        boolean cargoSyntax = args.length == 4 && args[0].equalsIgnoreCase("cargo");
        boolean legacyCargoSyntax = args.length == 3 && args[0].equalsIgnoreCase("cargo");
        if (!cargoSyntax && !legacyCargoSyntax && args.length != 2) {
            sender.sendMessage(prefix() + color("&eUse: /give cargo <vip|supervip> <tempo> <jogador> (&f0 = permanente&e)"));
            return;
        }
        String rank = (cargoSyntax || legacyCargoSyntax ? args[1] : args[0]).toLowerCase(java.util.Locale.ROOT);
        long durationMillis = 0L;
        if (cargoSyntax) {
            durationMillis = parseRankDuration(args[2]);
            if (durationMillis < 0L) {
                sender.sendMessage(prefix() + color("&cTempo inválido. Use 0 para infinito, ou exemplos: 7d, 12h, 30m."));
                return;
            }
        }
        if (!rank.equals("vip") && !rank.equals("supervip")) {
            sender.sendMessage(prefix() + color("&cCargo inválido. Use vip ou supervip."));
            return;
        }
        String donationPath = null;
        String donorRole = "";
        if (staffDonor && sender instanceof Player staffPlayer) {
            donorRole = plugin.getProgressionManager().staffRole(staffPlayer);
            String day = java.time.LocalDate.now(java.time.ZoneId.systemDefault()).toString();
            donationPath = "staff-donations." + staffPlayer.getUniqueId() + "." + day;
            int donatedToday = economy.getInt(donationPath, 0);
            if (donatedToday >= 10) {
                plugin.getProgressionManager().revokeStaffTag(staffPlayer, donorRole,
                    "ultrapassou o limite diário de 10 doações de VIP/SuperVIP");
                String remainingRole = plugin.getProgressionManager().staffRole(staffPlayer);
                if (!remainingRole.isEmpty()) {
                    plugin.getProgressionManager().revokeStaffTag(staffPlayer, remainingRole,
                        "abuso do limite diário de doações");
                }
                sender.sendMessage(prefix() + color("&cLimite excedido: você já doou 10 kits hoje. Suas TAGs de equipe foram removidas."));
                return;
            }
        }
        Player target = Bukkit.getPlayerExact(cargoSyntax ? args[3] : legacyCargoSyntax ? args[2] : args[1]);
        if (target == null) {
            sender.sendMessage(prefix() + color("&cO jogador precisa estar online para receber o rank."));
            return;
        }
        String key = "player-ranks." + target.getUniqueId();
        String previous = economy.getString(key, "");
        economy.set(key, rank);
        String expiryKey = "player-rank-expiry." + target.getUniqueId();
        long previousExpiry = economy.getLong(expiryKey, 0L);
        long baseExpiry = Math.max(System.currentTimeMillis(), previousExpiry);
        economy.set(expiryKey, durationMillis == 0L ? null : baseExpiry + durationMillis);
        if (!saveChecked(economy, economyFile)) {
            economy.set(expiryKey, previousExpiry == 0L ? null : previousExpiry);
            economy.set(key, previous.isEmpty() ? null : previous);
            sender.sendMessage(prefix() + color("&cNão foi possível salvar o rank."));
            return;
        }
        if (donationPath != null) {
            economy.set(donationPath, economy.getInt(donationPath, 0) + 1);
            if (!saveChecked(economy, economyFile)) {
                sender.sendMessage(prefix() + color("&cRank entregue, mas não foi possível gravar o contador de doações. Avise o dono."));
            }
        }
        String label = rank.equals("supervip") ? "&6SuperVIP" : "&eVIP";
        String timeLabel = durationMillis == 0L ? "permanente" : "por " + args[2];
        sender.sendMessage(prefix() + color("&aVocê deu o rank " + label + " &apara &f" + target.getName() + " &apor " + timeLabel + "."));
        target.sendMessage(prefix() + color("&aVocê recebeu o rank " + label + "&a! Duração: &f" + timeLabel + "&a. Seus kits já estão liberados."));
    }

    private void showRankExpiry(Player player) {
        String id = player.getUniqueId().toString();
        String rank = storedRank(player);
        if (rank.isEmpty()) {
            player.sendMessage(prefix() + color("&cVocê não possui VIP ou SuperVIP ativo."));
            return;
        }
        long expiresAt = economy.getLong("player-rank-expiry." + id, 0L);
        String label = rank.equals("supervip") ? "&6SuperVIP" : "&eVIP";
        if (expiresAt <= 0L) {
            player.sendMessage(prefix() + color("&aSeu cargo " + label + " &aé permanente."));
            return;
        }
        long remaining = Math.max(0L, expiresAt - System.currentTimeMillis());
        if (remaining <= 0L) {
            storedRank(player);
            player.sendMessage(prefix() + color("&cSeu cargo expirou."));
            return;
        }
        player.sendMessage(prefix() + color("&d&lPRAZO DO SEU CARGO"));
        player.sendMessage(prefix() + color("&fCargo: " + label));
        player.sendMessage(prefix() + color("&fTempo restante: &e" + formatRankRemaining(remaining)));
        player.sendMessage(prefix() + color("&7Expira em: &f" + java.time.format.DateTimeFormatter
            .ofPattern("dd/MM/yyyy HH:mm").withZone(java.time.ZoneId.systemDefault())
            .format(java.time.Instant.ofEpochMilli(expiresAt))));
    }

    private String formatRankRemaining(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long days = seconds / 86400L;
        long hours = (seconds % 86400L) / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;
        if (days > 0) return days + "d " + hours + "h " + minutes + "min";
        if (hours > 0) return hours + "h " + minutes + "min " + secs + "s";
        if (minutes > 0) return minutes + "min " + secs + "s";
        return secs + "s";
    }

    private long parseRankDuration(String input) {
        if (input == null || input.isBlank()) return -1L;
        if (input.equals("0")) return 0L;
        try {
            String value = input.toLowerCase(java.util.Locale.ROOT);
            long amount;
            if (value.endsWith("d")) amount = Math.multiplyExact(Long.parseLong(value.substring(0, value.length()-1)), 86400000L);
            else if (value.endsWith("h")) amount = Math.multiplyExact(Long.parseLong(value.substring(0, value.length()-1)), 3600000L);
            else if (value.endsWith("m")) amount = Math.multiplyExact(Long.parseLong(value.substring(0, value.length()-1)), 60000L);
            else amount = Math.multiplyExact(Long.parseLong(value), 86400000L);
            return amount > 0L && amount <= 315360000000L ? amount : -1L;
        } catch (Exception ex) { return -1L; }
    }

    private void giveArmor(Player p, String kit, Material helmet, Material chestplate, Material leggings, Material boots,
                           int protection, int durability) {
        String pattern = switch (kit) {
            case "dono", "ajudante", "mod" -> "SILENCE";
            case "vip" -> "DUNE";
            case "supervip" -> "WARD";
            default -> null;
        };
        String trim = switch (kit) {
            case "dono", "ajudante", "mod" -> "AMETHYST";
            case "vip" -> "QUARTZ";
            case "supervip" -> "DIAMOND";
            default -> null;
        };
        giveArmorPiece(p, kit, helmet, pattern, trim, "protection:" + protection, "unbreaking:" + durability, "mending:1", "respiration:3", "aqua_affinity:1");
        giveArmorPiece(p, kit, chestplate, pattern, trim, "protection:" + protection, "unbreaking:" + durability, "mending:1", "thorns:2");
        giveArmorPiece(p, kit, leggings, pattern, trim, "protection:" + protection, "unbreaking:" + durability, "mending:1", "swift_sneak:3");
        giveArmorPiece(p, kit, boots, pattern, trim, "protection:" + protection, "unbreaking:" + durability, "mending:1", "feather_falling:4", "depth_strider:3", "soul_speed:3");
    }

    private void giveArmorPiece(Player p, String kit, Material material, String pattern, String trim, String... enchantments) {
        if (pattern == null || trim == null) {
            giveKitEnchanted(p, kit, material, 1, enchantments);
        } else {
            giveTrimmedKitEnchanted(p, kit, material, 1, pattern, trim, enchantments);
        }
    }

    private void giveTrimmedKitEnchanted(Player p, String kit, Material material, int amount,
                                         String pattern, String trim, String... enchantments) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(kitPrefix(kit) + "&f" + prettyMaterial(material)));
            for (String entry : enchantments) {
                String[] pair = entry.split(":", 2);
                org.bukkit.enchantments.Enchantment enchantment = org.bukkit.Registry.ENCHANTMENT.get(
                    NamespacedKey.minecraft(pair[0]));
                if (enchantment != null) {
                    try { meta.addEnchant(enchantment, Integer.parseInt(pair[1]), true); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Encantamento ignorado: " + entry); }
                }
            }
            if (meta instanceof ArmorMeta armorMeta) {
                try {
                    TrimMaterial trimMaterial = switch (trim) {
                        case "AMETHYST" -> TrimMaterial.AMETHYST;
                        case "DIAMOND" -> TrimMaterial.DIAMOND;
                        case "QUARTZ" -> TrimMaterial.QUARTZ;
                        default -> null;
                    };
                    TrimPattern trimPattern = switch (pattern) {
                        case "SILENCE" -> TrimPattern.SILENCE;
                        case "DUNE" -> TrimPattern.DUNE;
                        case "WARD" -> TrimPattern.WARD;
                        default -> null;
                    };
                    if (trimMaterial != null && trimPattern != null) {
                        armorMeta.setTrim(new ArmorTrim(trimMaterial, trimPattern));
                    }
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Molde de armadura indisponível: " + pattern + "/" + trim);
                }
            }
            item.setItemMeta(meta);
        }
        give(p, item);
    }

    private String kitPrefix(String kit) {
        return switch (kit) {
            case "inicial" -> "&8[&aINICIANTE&8] ";
            case "vip" -> "&8[&eVIP&8] ";
            case "supervip" -> "&8[&6SUPERVIP&8] ";
            case "comida" -> "&8[&6COMIDA&8] ";
            case "protecao" -> "&8[&bPROTEÇÃO&8] ";
            case "pro" -> "&8[&bPRO&8] ";
            case "ajudante" -> "&8[&aAJUDANTE&8] ";
            case "mod" -> "&8[&cMOD&8] ";
            case "promotor" -> "&8[&6PROMOTOR&8] ";
            default -> "&8[&dDONO&8] ";
        };
    }

    private void giveKitItem(Player p, Material material, int amount, String kit) {
        if (amount <= 0) return;
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(kitPrefix(kit) + "&f" + prettyMaterial(material)));
            item.setItemMeta(meta);
        }
        give(p, item);
    }

    private void giveKitByMaterialName(Player p, String kit, String materialName, int amount, String... enchantments) {
        try {
            giveKitEnchanted(p, kit, Material.valueOf(materialName), amount, enchantments);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Material de lança não disponível nesta versão: " + materialName);
        }
    }

    private void giveKitEnchanted(Player p, String kit, Material material, int amount, String... enchantments) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(kitPrefix(kit) + "&f" + prettyMaterial(material)));
            for (String entry : enchantments) {
                String[] pair = entry.split(":", 2);
                org.bukkit.enchantments.Enchantment enchantment = org.bukkit.Registry.ENCHANTMENT.get(
                    NamespacedKey.minecraft(pair[0]));
                if (enchantment != null) {
                    try { meta.addEnchant(enchantment, Integer.parseInt(pair[1]), true); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Encantamento ignorado: " + entry); }
                }
            }
            item.setItemMeta(meta);
        }
        give(p, item);
    }

    private void openKitMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, KIT_TITLE);
        inv.setItem(10, kitIcon(Material.IRON_CHESTPLATE, "inicial", "&a&lKIT INICIANTE", "&7Armadura de ferro e ferramentas encantadas"));
        inv.setItem(12, kitIcon(Material.DIAMOND_CHESTPLATE, "vip", "&e&lKIT VIP", "&7Armadura e ferramentas de diamante"));
        inv.setItem(14, kitIcon(Material.NETHERITE_CHESTPLATE, "supervip", "&6&lKIT SUPERVIP", "&7Netherita, maça, tridente e totem"));
        inv.setItem(4, kitIcon(Material.NETHERITE_SWORD, "pro", "&b&lKIT PRO",
            "&7Desbloqueio: 1000 mobs derrotados + 50 jogadores diferentes no PvP"));
        String role = plugin.getProgressionManager() == null ? "" : plugin.getProgressionManager().staffRole(p);
        boolean owner = plugin.getProgressionManager() != null && plugin.getProgressionManager().isServerOwner(p)
            || p.hasPermission("ciriland.admin") || p.isOp();
        boolean promotor = plugin.getProgressionManager() != null
            && plugin.getProgressionManager().hasStaffTag(p, "PROMOTOR");
        if (!role.isEmpty() || owner) inv.setItem(16, kitIcon(Material.DIAMOND_CHESTPLATE, "ajudante", "&a&lKIT AJUDANTE", "&7Equipamento de equipe • encantamentos nível 6"));
        if (promotor || owner) inv.setItem(19, kitIcon(Material.FIREWORK_ROCKET, "promotor", "&6&lKIT PROMOTOR", "&7Equipamento nível Dono • 5 de cada item • cooldown 24h"));
        if (role.equals("MOD") || owner) inv.setItem(25, kitIcon(Material.NETHERITE_CHESTPLATE, "mod", "&c&lKIT MOD", "&7Equipamento superior • encantamentos nível 8"));
        if (owner || p.hasPermission("ciriland.kit.dono") || p.hasPermission("ciriland.admin") || p.isOp()) {
            inv.setItem(18, kitIcon(Material.BEACON, "dono", "&d&lKIT DO DONO", "&7Equipamento exclusivo do proprietário"));
        }
        inv.setItem(21, kitIcon(Material.COOKED_BEEF, "comida", "&6Kit Comida", "&7Alimentos para sua jornada"));
        inv.setItem(23, kitIcon(Material.GOLDEN_SHOVEL, "protecao", "&bKit Proteção", "&7Pá especial para selecionar terrenos"));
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
        meta.setDisplayName(color("&8[&bPROTEÇÃO&8] &b&lPÁ DE PROTEÇÃO"));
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
        if (amount <= 0) return;
        give(p, new ItemStack(m, amount));
    }
    private void give(Player p, ItemStack item) {
        java.util.Map<Integer, ItemStack> leftovers = p.getInventory().addItem(item);
        for (ItemStack leftover : leftovers.values()) p.getWorld().dropItemNaturally(p.getLocation(), leftover);
    }
    private ItemStack named(Material m, String name, List<String> lore) { ItemStack i=new ItemStack(m); ItemMeta meta=i.getItemMeta(); meta.setDisplayName(color(name)); meta.setLore(lore.stream().map(EconomyMarketKits::color).toList()); i.setItemMeta(meta); return i; }
    public synchronized double balance(UUID id) {
        return economy.getDouble("balances." + id, 0);
    }

    public synchronized boolean withdrawBalance(UUID id, double amount) {
        if (id == null || !Double.isFinite(amount) || amount <= 0 || balance(id) < amount) return false;
        double oldBalance = balance(id);
        setBalance(id, oldBalance - amount);
        if (!saveChecked(economy, economyFile)) {
            setBalance(id, oldBalance);
            return false;
        }
        return true;
    }

    public synchronized boolean depositBalance(UUID id, double amount) {
        if (id == null || !Double.isFinite(amount) || amount <= 0) return false;
        double oldBalance = balance(id);
        setBalance(id, oldBalance + amount);
        if (!saveChecked(economy, economyFile)) {
            setBalance(id, oldBalance);
            return false;
        }
        return true;
    }

    public synchronized boolean transferBalance(UUID from, UUID to, double amount) {
        if (from == null || to == null || from.equals(to)
            || !Double.isFinite(amount) || amount <= 0 || balance(from) < amount) return false;
        double oldFrom = balance(from);
        double oldTo = balance(to);
        setBalance(from, oldFrom - amount);
        setBalance(to, oldTo + amount);
        if (!saveChecked(economy, economyFile)) {
            setBalance(from, oldFrom);
            setBalance(to, oldTo);
            return false;
        }
        return true;
    }
    private void addBalance(UUID id, double amount) { economy.set("balances." + id, Math.max(0, balance(id) + amount)); save(economy, economyFile); }
    private void setBalance(UUID id, double amount) { economy.set("balances." + id, Math.max(0, amount)); }
    private boolean saveChecked(YamlConfiguration y, File f) {
        try { y.save(f); return true; }
        catch (Exception ex) { plugin.getLogger().severe("Falha ao salvar " + f.getName() + ": " + ex.getMessage()); return false; }
    }
    private void save(YamlConfiguration y, File f) { saveChecked(y, f); }
    private String prefix() { return color(plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r")); }
    private static String color(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }
}