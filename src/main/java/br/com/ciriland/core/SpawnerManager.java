package br.com.ciriland.core;

import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class SpawnerManager implements Listener {
    private final CirilandCore plugin;
    private final EconomyMarketKits economy;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey itemKey, blockKey, mobKey, stackKey, dropKey, holoKey;
    private final Map<UUID,String> opened = new HashMap<>();
    private final Map<UUID,List<ItemStack>> overflow = new HashMap<>();
    private final Map<UUID,String> pendingClose = new HashMap<>();
    private final Map<UUID,Boolean> lastSpawnerHitSneaking = new HashMap<>();
    private final Set<String> blockedSpawnWarnings = new HashSet<>();
    // Só libera o evento de spawn na posição exata solicitada por um spawner do plugin.
    private final Set<String> pendingSpawnerSpawns = new HashSet<>();
    private static final String SHOP = color("&8Loja de Spawners");
    private static final String CATEGORY_MENU = color("&8Categorias de Spawners");
    private static final String PRODUCTS_MENU = color("&8Spawners disponíveis");
    private final NamespacedKey profileKey, itemCountKey;
    private static final String MENU = color("&8Gerenciar Spawner");
    private static final String STORAGE = color("&8Armazenamento do Spawner");
    private static final EntityType[] TYPES = {EntityType.IRON_GOLEM,EntityType.COW};
    private static final EntityType[] BOSSES = {EntityType.ENDER_DRAGON,EntityType.WITHER,EntityType.WARDEN};
    private record Profile(String id,String category,String label,EntityType entity,Material drop,int min,int max,double price) { }
    private static final List<Profile> PROFILES=createProfiles();
    private static List<Profile> createProfiles(){
        List<Profile> list=new ArrayList<>();
        addProfile(list,"IRON_GOLEM","MOBS","Iron Golem",EntityType.IRON_GOLEM,"IRON_INGOT",1,4,65000);
        String[][] mobs={
            {"ZOMBIE","Zombie","ZOMBIE","ROTTEN_FLESH","25000"},
            {"SKELETON","Esqueleto","SKELETON","BONE","28000"},
            {"CREEPER","Creeper","CREEPER","GUNPOWDER","35000"},
            {"SPIDER","Aranha","SPIDER","STRING","22000"},
            {"CAVE_SPIDER","Aranha das Cavernas","CAVE_SPIDER","STRING","30000"},
            {"ENDERMAN","Enderman","ENDERMAN","ENDER_PEARL","95000"},
            {"BLAZE","Blaze","BLAZE","BLAZE_ROD","110000"},
            {"WITCH","Bruxa","WITCH","REDSTONE","80000"},
            {"SLIME","Slime","SLIME","SLIME_BALL","65000"},
            {"MAGMA_CUBE","Cubo de Magma","MAGMA_CUBE","MAGMA_CREAM","90000"},
            {"DROWNED","Afogado","DROWNED","ROTTEN_FLESH","42000"},
            {"HUSK","Zumbi do Deserto","HUSK","ROTTEN_FLESH","32000"},
            {"STRAY","Esqueleto Glacial","STRAY","BONE","38000"},
            {"PHANTOM","Phantom","PHANTOM","PHANTOM_MEMBRANE","125000"},
            {"PILLAGER","Saqueador","PILLAGER","CROSSBOW","105000"},
            {"VINDICATOR","Vindicador","VINDICATOR","EMERALD","145000"},
            {"GUARDIAN","Guardião","GUARDIAN","PRISMARINE_SHARD","135000"},
            {"SILVERFISH","Traça","SILVERFISH","STONE","18000"},
            {"ENDERMITE","Endermite","ENDERMITE","ENDER_PEARL","75000"},
            {"ZOMBIFIED_PIGLIN","Piglin Zumbificado","ZOMBIFIED_PIGLIN","GOLD_NUGGET","55000"},
            {"GHAST","Ghast","GHAST","GHAST_TEAR","190000"}
        };
        for(String[] m:mobs)addProfile(list,m[0],"MOBS",m[1],EntityType.valueOf(m[2]),m[3],1,3,Double.parseDouble(m[4]));
        String[][] woods={
            {"OAK","Carvalho","OAK_LOG"},{"SPRUCE","Pinheiro","SPRUCE_LOG"},{"BIRCH","Bétula","BIRCH_LOG"},
            {"JUNGLE","Selva","JUNGLE_LOG"},{"ACACIA","Acácia","ACACIA_LOG"},{"DARK_OAK","Carvalho escuro","DARK_OAK_LOG"},
            {"MANGROVE","Mangue","MANGROVE_LOG"},{"CHERRY","Cerejeira","CHERRY_LOG"},{"PALE_OAK","Carvalho pálido","PALE_OAK_LOG"},
            {"CRIMSON","Carmesim","CRIMSON_STEM"},{"WARPED","Distorcido","WARPED_STEM"}
        };
        for(String[] w:woods)addProfile(list,"WOOD_"+w[0],"WOOD",w[1],EntityType.IRON_GOLEM,w[2],1,4,18000);
        String[][] stones={
            {"COBBLESTONE","Pedregulho","COBBLESTONE"},{"STONE","Pedra","STONE"},{"DEEPSLATE","Ardósia","COBBLED_DEEPSLATE"},
            {"ANDESITE","Andesito","ANDESITE"},{"DIORITE","Diorito","DIORITE"},{"GRANITE","Granito","GRANITE"},
            {"TUFF","Tufo","TUFF"},{"CALCITE","Calcita","CALCITE"},{"BLACKSTONE","Pedra-negra","BLACKSTONE"},
            {"BASALT","Basalto","BASALT"},{"NETHERRACK","Netherrack","NETHERRACK"},{"END_STONE","Pedra do End","END_STONE"}
        };
        for(String[] v:stones)addProfile(list,"STONE_"+v[0],"STONE",v[1],EntityType.IRON_GOLEM,v[2],1,4,22000);
        String[][] ores={
            {"COAL","Carvão","COAL","25000"},{"COPPER","Cobre","COPPER_INGOT","30000"},{"IRON","Ferro","IRON_INGOT","45000"},
            {"LAPIS","Lápis-lazúli","LAPIS_LAZULI","55000"},{"REDSTONE","Redstone","REDSTONE","60000"},
            {"GOLD","Ouro","GOLD_INGOT","85000"},{"QUARTZ","Quartzo","QUARTZ","95000"},
            {"AMETHYST","Ametista","AMETHYST_SHARD","120000"},{"EMERALD","Esmeralda","EMERALD","220000"},
            {"DIAMOND","Diamante","DIAMOND","450000"},{"ANCIENT_DEBRIS","Detritos ancestrais","ANCIENT_DEBRIS","1200000"},
            {"NETHERITE","Netherita","NETHERITE_INGOT","3000000"}
        };
        for(String[] o:ores)addProfile(list,"ORE_"+o[0],"MINERALS",o[1],EntityType.IRON_GOLEM,o[2],1,4,Double.parseDouble(o[3]));
        String[][] foods={
            {"COW","Vaca / Carne bovina","COOKED_BEEF","11000"},{"CHICKEN","Frango","COOKED_CHICKEN","13000"},
            {"PIG","Carne suína","COOKED_PORKCHOP","14000"},{"SHEEP","Carneiro","COOKED_MUTTON","15000"},
            {"BREAD","Pão","BREAD","18000"},{"APPLE","Maçã","APPLE","20000"},
            {"GOLDEN_APPLE","Maçã dourada","GOLDEN_APPLE","180000"},
            {"ENCHANTED_GOLDEN_APPLE","Maçã dourada encantada","ENCHANTED_GOLDEN_APPLE","2500000"}
        };
        for(String[] f:foods)addProfile(list,"FOOD_"+f[0],"FOOD",f[1],EntityType.COW,f[2],1,4,Double.parseDouble(f[3]));
        return Collections.unmodifiableList(list);
    }
    private static void addProfile(List<Profile> list,String id,String category,String label,EntityType entity,String material,int min,int max,double price){
        Material drop=Material.matchMaterial(material);if(drop!=null)list.add(new Profile(id,category,label,entity,drop,min,max,price));
    }

    public SpawnerManager(CirilandCore plugin, EconomyMarketKits economy) {
        this.plugin=plugin; this.economy=economy;
        file=new File(plugin.getDataFolder(),"spawners.yml");
        data=YamlConfiguration.loadConfiguration(file);
        itemKey=new NamespacedKey(plugin,"twsmp_spawner_type");
        blockKey=new NamespacedKey(plugin,"twsmp_spawner_id");
        mobKey=new NamespacedKey(plugin,"twsmp_spawner_mob");
        stackKey=new NamespacedKey(plugin,"twsmp_mob_stack");
        dropKey=new NamespacedKey(plugin,"twsmp_spawner_drop");
        holoKey=new NamespacedKey(plugin,"twsmp_spawner_hologram");
        profileKey=new NamespacedKey(plugin,"twsmp_spawner_profile");
        itemCountKey=new NamespacedKey(plugin,"twsmp_spawner_item_count");
        Bukkit.getScheduler().runTaskTimer(plugin,this::spawnTick,40L,20L);
    }
    private static String color(String s){return ChatColor.translateAlternateColorCodes('&',s);}
    private String key(Location l){return l.getWorld().getName()+":"+l.getBlockX()+":"+l.getBlockY()+":"+l.getBlockZ();}
    public boolean isPendingSpawnerSpawn(Location location){
        return location!=null && pendingSpawnerSpawns.contains(key(location));
    }
    private Location location(String id){
        String[] p=id.split(":"); if(p.length!=4)return null;
        World w=Bukkit.getWorld(p[0]); if(w==null)return null;
        try{return new Location(w,Integer.parseInt(p[1]),Integer.parseInt(p[2]),Integer.parseInt(p[3]));}
        catch(Exception ex){return null;}
    }
    private boolean save(){try{data.save(file);return true;}catch(Exception ex){plugin.getLogger().severe("Falha ao salvar spawners.yml: "+ex.getMessage());return false;}}
    private ItemStack icon(Material m,String name,List<String> lore,String tag){
        ItemStack item=new ItemStack(m);ItemMeta meta=item.getItemMeta();meta.setDisplayName(color(name));
        List<String> lines=new ArrayList<>();for(String line:lore)lines.add(color(line));lines.add(color("&0TWSMP_SPAWNER:"+tag));
        meta.setLore(lines);item.setItemMeta(meta);return item;
    }
    private String tag(ItemStack item){
        if(item==null||!item.hasItemMeta()||item.getItemMeta().getLore()==null)return null;
        for(String line:item.getItemMeta().getLore())if(line.startsWith(color("&0TWSMP_SPAWNER:")))return line.substring(color("&0TWSMP_SPAWNER:").length());
        return null;
    }
    private boolean isBoss(EntityType t){for(EntityType b:BOSSES)if(t==b)return true;return false;}
    private boolean valid(EntityType t){return t!=null&&!isBoss(t)&&t.isAlive()&&t.isSpawnable()&&t.getEntityClass()!=null&&LivingEntity.class.isAssignableFrom(t.getEntityClass());}
    private String label(EntityType t){String[] words=t.name().toLowerCase(Locale.ROOT).split("_");StringBuilder b=new StringBuilder();for(String w:words){if(b.length()>0)b.append(' ');b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));}return b.toString();}
    private String label(String raw){
        Profile p=profile(raw);if(p!=null)return p.label();
        String[] words=raw.toLowerCase(Locale.ROOT).split("_");StringBuilder b=new StringBuilder();
        for(String w:words){if(b.length()>0)b.append(' ');if(!w.isEmpty())b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));}
        return b.toString();
    }
    private String profileName(Profile profile) {
        if (profile == null) return "Criatura";
        if(profile.category().equals("MOBS"))return profile.label();
        String mob = profile.entity() == EntityType.IRON_GOLEM ? "Iron Golem" : "Vaca";
        return mob + " de " + profile.label();
    }
    private String canonicalProfile(String id){
        if(id==null||id.isBlank())return "IRON_GOLEM";
        String raw=id.toUpperCase(Locale.ROOT);
        for(Profile p:PROFILES)if(p.id().equalsIgnoreCase(raw))return p.id();
        if(raw.equals("COW"))return "FOOD_COW";
        if(raw.equals("CHICKEN"))return "FOOD_CHICKEN";
        if(raw.equals("PIG"))return "FOOD_PIG";
        if(raw.equals("SHEEP"))return "FOOD_SHEEP";
        if(raw.equals("BREAD"))return "FOOD_BREAD";
        if(raw.equals("APPLE"))return "FOOD_APPLE";
        if(raw.equals("GOLDEN_APPLE"))return "FOOD_GOLDEN_APPLE";
        if(raw.equals("ENCHANTED_GOLDEN_APPLE"))return "FOOD_ENCHANTED_GOLDEN_APPLE";
        if(raw.startsWith("WOOD_")||raw.startsWith("STONE_")||raw.startsWith("ORE_")||raw.startsWith("FOOD_"))return raw;
        if(raw.endsWith("_GOLEM"))return "IRON_GOLEM";
        return "IRON_GOLEM";
    }
    private Profile profile(String id){String canonical=canonicalProfile(id);for(Profile p:PROFILES)if(p.id().equalsIgnoreCase(canonical))return p;return null;}
    private EntityType entityType(String id){Profile p=profile(id);if(p!=null)return p.entity();try{return EntityType.valueOf(id);}catch(Exception ignored){return EntityType.IRON_GOLEM;}}
    private double price(String id){Profile p=profile(id);return p==null?65000.0:p.price();}
    public void openShop(Player p){
        Inventory inv=Bukkit.createInventory(null,27,CATEGORY_MENU);
        inv.setItem(10,icon(Material.IRON_BLOCK,"&b&lRECURSOS",List.of("&7Madeira, pedra e minerais","&7Produz o material escolhido","&eClique para abrir"),"CAT:RESOURCES"));
        inv.setItem(13,icon(Material.ZOMBIE_HEAD,"&2&lMOBS",List.of("&7Um spawner para cada criatura","&7Zombie, Creeper, Esqueleto, Golem...","&eClique para abrir"),"CAT:MOBS"));
        inv.setItem(16,icon(Material.COOKED_BEEF,"&6&lCOMIDA",List.of("&7Vaca, frango, porco e alimentos","&7Carnes e comidas variadas","&eClique para abrir"),"CAT:FOOD"));
        inv.setItem(22,icon(Material.GOLD_INGOT,"&6Seu saldo",List.of("&7"+String.format(Locale.US,"%,.0f",economy.balance(p.getUniqueId()))+" moedas"),"NONE"));
        inv.setItem(26,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));p.openInventory(inv);
    }
    private void openCategory(Player p,String category){
        Inventory inv=Bukkit.createInventory(null,54,PRODUCTS_MENU);int slot=0;
        if(category.equals("RESOURCES")){
            inv.setItem(10,icon(Material.OAK_LOG,"&6Madeira",List.of("&7Spawners de troncos brutos","&eClique para abrir"),"SUB:WOOD"));
            inv.setItem(13,icon(Material.COBBLESTONE,"&7Pedra",List.of("&7Spawners de pedras e rochas","&eClique para abrir"),"SUB:STONE"));
            inv.setItem(16,icon(Material.DIAMOND,"&bMinerais",List.of("&7Spawners de minérios e materiais","&eClique para abrir"),"SUB:MINERALS"));
        }else{
            for(Profile profile:PROFILES)if(profile.category().equals(category) && slot<45)
                inv.setItem(slot++,icon(Material.SPAWNER,"&eSpawner: "+profileName(profile),
                    List.of("&7Preço: &6"+String.format(Locale.US,"%,.0f",profile.price())+" moedas",
                        "&7Produção: &f"+profile.drop().name(),
                        category.equals("MOBS") ? "&7Criatura gerada: &f"+profile.entity().name() : "&7Produção automática em pilha",
                        "&aClique para comprar"),"BUY:"+profile.id()));
        }
        inv.setItem(49,icon(Material.ARROW,"&eVoltar",List.of(),"BACK"));
        inv.setItem(53,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));p.openInventory(inv);
    }
    private ItemStack spawnerItem(String type,int count){
        type=canonicalProfile(type);
        ItemStack item=new ItemStack(Material.SPAWNER);ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(color("&eSpawner de "+profileName(profile(type))+" &7X"+count));
        meta.setLore(List.of(color("&7Quantidade empilhada: &f"+count),color("&0TWSMP_SPAWNER_ITEM:"+type)));
        meta.getPersistentDataContainer().set(itemKey,PersistentDataType.STRING,type);
        meta.getPersistentDataContainer().set(profileKey,PersistentDataType.STRING,type);
        meta.getPersistentDataContainer().set(itemCountKey,PersistentDataType.INTEGER,Math.max(1,count));
        item.setItemMeta(meta);return item;
    }
    private void buy(Player p,String type){
        EntityType mob=entityType(type);if(profile(type)==null)return;
        double cost=price(type);
        if(!economy.withdrawBalance(p.getUniqueId(),cost)){p.sendMessage(color("&cSaldo insuficiente. Custa "+String.format(Locale.US,"%,.0f",cost)+" moedas."));return;}
        Map<Integer,ItemStack> left=p.getInventory().addItem(spawnerItem(type,1));
        for(ItemStack item:left.values())p.getWorld().dropItemNaturally(p.getLocation(),item);
        p.sendMessage(color("&aVocê comprou um Spawner de "+(profile(type)==null?label(mob):profile(type).label())+"!"));
    }
    @EventHandler(ignoreCancelled=true)
    public void place(BlockPlaceEvent e){
        ItemStack hand=e.getItemInHand();if(hand==null||!hand.hasItemMeta())return;
        String type=hand.getItemMeta().getPersistentDataContainer().get(itemKey,PersistentDataType.STRING);
        if(type==null)return;
        EntityType entity=entityType(type);
        if(profile(type)==null){e.setCancelled(true);return;}
        Block b=e.getBlockPlaced();if(!(b.getState() instanceof CreatureSpawner sp)){e.setCancelled(true);return;}
        String id=key(b.getLocation());
        type=canonicalProfile(type);entity=entityType(type);sp.setSpawnedType(entity);disableVanillaSpawner(sp);sp.getPersistentDataContainer().set(blockKey,PersistentDataType.STRING,id);sp.update(true,false);
        int incoming=Math.max(1,hand.getItemMeta().getPersistentDataContainer().getOrDefault(itemCountKey,PersistentDataType.INTEGER,1));
        String mergeId=null;
        for(Block relative:List.of(b.getRelative(1,0,0),b.getRelative(-1,0,0),b.getRelative(0,1,0),b.getRelative(0,-1,0),b.getRelative(0,0,1),b.getRelative(0,0,-1))){
            if(!(relative.getState() instanceof CreatureSpawner other))continue;
            String candidate=other.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
            if(candidate==null||!data.contains("spawners."+candidate)){
                String locationKey=key(relative.getLocation());
                if(!data.contains("spawners."+locationKey))continue;
                candidate=locationKey;
                other.getPersistentDataContainer().set(blockKey,PersistentDataType.STRING,candidate);
                other.update(true,false);
            }
            String existing=data.getString("spawners."+candidate+".profile",data.getString("spawners."+candidate+".type",""));
            if(type.equalsIgnoreCase(canonicalProfile(existing))){mergeId=candidate;break;}
        }
        if(mergeId!=null){
            int amount=Math.max(1,data.getInt("spawners."+mergeId+".spawner-count",1));
            int accepted=Math.min(incoming,Math.max(0,64-amount));
            int merged=amount+accepted;
            int excess=incoming-accepted;
            data.set("spawners."+mergeId+".spawner-count",merged);
            String finalId=mergeId;
            Bukkit.getScheduler().runTask(plugin,()->{
                if(b.getType()==Material.SPAWNER)b.setType(Material.AIR,false);
                updateHologram(finalId);
            });
            if(excess>0){
                Map<Integer,ItemStack> leftovers=e.getPlayer().getInventory().addItem(spawnerItem(type,excess));
                for(ItemStack item:leftovers.values())e.getPlayer().getWorld().dropItemNaturally(e.getPlayer().getLocation(),item);
            }
            save();
            e.getPlayer().sendMessage(color("&aSpawner combinado! Agora há &fX"+merged+"&a no bloco existente."
                +(excess>0?" &eO excedente X"+excess+" foi devolvido.":"")));
            return;
        }
        data.set("spawners."+id+".type",type);data.set("spawners."+id+".profile",type);
        data.set("spawners."+id+".owner",e.getPlayer().getUniqueId().toString());
        data.set("spawners."+id+".spawner-count",incoming);
        data.set("spawners."+id+".pending-mob-count",0);
        data.set("spawners."+id+".next-spawn-at",System.currentTimeMillis()+3000L);
        data.set("spawners."+id+".stack-next-increase-at",0L);
        data.set("spawners."+id+".drop-ground",false);data.set("spawners."+id+".public-drops",false);
        data.set("spawners."+id+".items",new ArrayList<ItemStack>());
        save();Bukkit.getScheduler().runTask(plugin,()->updateHologram(id));
        e.getPlayer().sendMessage(color("&aSpawner de "+(profile(type)==null?label(entity):profile(type).label())+" colocado!"));
    }
    @EventHandler(ignoreCancelled=true)
    public void breakSpawner(BlockBreakEvent e){
        Block b=e.getBlock();if(!(b.getState() instanceof CreatureSpawner sp))return;
        String id=sp.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
        if(id==null||!data.contains("spawners."+id))return;
        e.setDropItems(false);
        String type=data.getString("spawners."+id+".profile",data.getString("spawners."+id+".type","ZOMBIE"));
        int count=Math.max(1,data.getInt("spawners."+id+".spawner-count",1));
        b.getWorld().dropItemNaturally(b.getLocation(),spawnerItem(type,count));
        removeHologram(id);data.set("spawners."+id,null);save();
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=false)
    public void interact(PlayerInteractEvent e){
        if(e.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND)return;
        if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getClickedBlock()==null)return;
        if(!(e.getClickedBlock().getState() instanceof CreatureSpawner sp))return;
        String id=sp.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
        if(id==null || !data.contains("spawners."+id)) {
            // Recupera spawners antigos/sem metadados: o primeiro clique os registra
            // como Iron Golem para que o menu e o gerador nunca fiquem órfãos.
            id=key(e.getClickedBlock().getLocation());
            if(!data.contains("spawners."+id)){
                data.set("spawners."+id+".type","IRON_GOLEM");
                data.set("spawners."+id+".profile","IRON_GOLEM");
                data.set("spawners."+id+".owner",e.getPlayer().getUniqueId().toString());
                data.set("spawners."+id+".spawner-count",1);
                data.set("spawners."+id+".pending-mob-count",0);
                data.set("spawners."+id+".next-spawn-at",System.currentTimeMillis()+3000L);
                data.set("spawners."+id+".stack-next-increase-at",0L);
                data.set("spawners."+id+".drop-ground",false);
                data.set("spawners."+id+".public-drops",false);
                data.set("spawners."+id+".items",new ArrayList<ItemStack>());
            }
            String savedType=data.getString("spawners."+id+".profile",data.getString("spawners."+id+".type","IRON_GOLEM"));
            sp.setSpawnedType(entityType(savedType));
            disableVanillaSpawner(sp);
            sp.getPersistentDataContainer().set(blockKey,PersistentDataType.STRING,id);
            sp.update(true,false);
            save();
            updateHologram(id);
        }
        e.setCancelled(true);
        openMenu(e.getPlayer(),id);
    }
    private void openMenu(Player p,String id){
        String type=data.getString("spawners."+id+".profile",data.getString("spawners."+id+".type","ZOMBIE"));
        Inventory inv=Bukkit.createInventory(null,27,MENU);
        inv.setItem(11,icon(Material.COMPARATOR,"&eConfigurações",List.of(
            "&7Drops no chão: "+(data.getBoolean("spawners."+id+".drop-ground")?"&aSIM":"&cNÃO"),
            "&7Drops públicos: "+(data.getBoolean("spawners."+id+".public-drops")?"&aSIM":"&cNÃO"),
            "&eClique para configurar"),"SETTINGS:"+id));
        inv.setItem(15,icon(Material.CHEST,"&6Itens armazenados",List.of("&7Ver e retirar os drops guardados","&7Clique para abrir o baú"),"STORAGE:"+id));
        inv.setItem(26,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));
        inv.setItem(4,icon(Material.SPAWNER,"&fSpawner de "+profileName(profile(type)),
            List.of("&7Spawners no bloco: &eX"+data.getInt("spawners."+id+".spawner-count",1),
                "&7Criaturas na pilha: &eX"+countMobStack(id)),"NONE"));
        p.openInventory(inv);
    }
    private void openSettings(Player p,String id){
        Inventory inv=Bukkit.createInventory(null,27,MENU);
        inv.setItem(10,icon(Material.HOPPER,"&eDrops no chão: "+(data.getBoolean("spawners."+id+".drop-ground")?"&aSIM":"&cNÃO"),List.of("&7Ative para soltar itens ao matar mobs","&eClique para alternar"),"TOGGLE:drop-ground:"+id));
        inv.setItem(16,icon(Material.GOLD_INGOT,"&6Drops públicos: "+(data.getBoolean("spawners."+id+".public-drops")?"&aSIM":"&cNÃO"),List.of("&7Quando ativo, qualquer jogador pode pegar os drops","&eClique para alternar"),"TOGGLE:public-drops:"+id));
        inv.setItem(22,icon(Material.ARROW,"&fVoltar",List.of(),"BACK:"+id));
        inv.setItem(26,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));p.openInventory(inv);
    }

    private void openStorage(Player p,String id){
        Inventory inv=Bukkit.createInventory(null,54,STORAGE);
        List<ItemStack> compact=compactItems(data.getList("spawners."+id+".items",List.of()));
        int slot=0;List<ItemStack> extra=new ArrayList<>();
        for(ItemStack item:compact)if(slot<45)inv.setItem(slot++,item.clone());else extra.add(item.clone());
        inv.setItem(45,icon(Material.ARROW,"&eVoltar",List.of(),"BACK_STORAGE:"+id));
        inv.setItem(53,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));
        overflow.put(p.getUniqueId(),extra);opened.put(p.getUniqueId(),id);p.openInventory(inv);
    }

    @EventHandler
    public void clicks(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        String title=e.getView().getTitle();
        if(title.equals(SHOP)||title.equals(CATEGORY_MENU)){
            e.setCancelled(true);String t=tag(e.getCurrentItem());if(t==null)return;
            if(t.startsWith("CAT:"))openCategory(p,t.substring(4));
            else if(t.startsWith("SUB:"))openCategory(p,t.substring(4));
            else if(t.equals("CLOSE"))p.closeInventory();
            return;
        }
        if(title.equals(PRODUCTS_MENU)){
            e.setCancelled(true);String t=tag(e.getCurrentItem());if(t==null)return;
            if(t.startsWith("BUY:"))buy(p,t.substring(4));
            else if(t.equals("BACK"))openShop(p);
            else if(t.startsWith("SUB:"))openCategory(p,t.substring(4));
            else if(t.equals("CLOSE"))p.closeInventory();
            return;
        }
        if(title.equals(MENU)){
            e.setCancelled(true);String t=tag(e.getCurrentItem());if(t==null)return;
            if(t.startsWith("SETTINGS:"))openSettings(p,t.substring(9));
            else if(t.startsWith("STORAGE:"))openStorage(p,t.substring(8));
            else if(t.startsWith("TOGGLE:")){
                String[] a=t.split(":",3);
                if(a.length==3){String setting="spawners."+a[2]+"."+a[1];data.set(setting,!data.getBoolean(setting));save();openSettings(p,a[2]);}
            }else if(t.startsWith("BACK:"))openMenu(p,t.substring(5));
            else if(t.equals("CLOSE"))p.closeInventory();
        }
        if(title.equals(STORAGE)){
            e.setCancelled(true);
            String t=tag(e.getCurrentItem());
            if(t!=null&&t.equals("CLOSE")){p.closeInventory();return;}
            if(t!=null&&t.startsWith("BACK_STORAGE:")){openMenu(p,t.substring(13));return;}
            int raw=e.getRawSlot();if(raw<0||raw>=45)return;
            ItemStack stored=e.getView().getTopInventory().getItem(raw);
            if(stored==null||stored.getType().isAir())return;
            Map<Integer,ItemStack> left=p.getInventory().addItem(stored.clone());
            if(left.isEmpty())e.getView().getTopInventory().setItem(raw,null);
            else e.getView().getTopInventory().setItem(raw,left.values().iterator().next());
        }
    }
    @EventHandler
    public void storageDrag(InventoryDragEvent e){if(e.getView().getTitle().equals(STORAGE))e.setCancelled(true);}
    @EventHandler
    public void close(InventoryCloseEvent e){
        if(!e.getView().getTitle().equals(STORAGE)||!(e.getPlayer() instanceof Player p))return;
        String id=opened.remove(p.getUniqueId());if(id==null)return;
        List<ItemStack> items=new ArrayList<>();for(int slot=0;slot<45;slot++){ItemStack item=e.getInventory().getItem(slot);if(item!=null&&!item.getType().isAir())items.add(item.clone());}
        items.addAll(overflow.getOrDefault(p.getUniqueId(),List.of()));
        items=compactItems(items);
        overflow.remove(p.getUniqueId());
        data.set("spawners."+id+".items",items);save();
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void protectSpawnerFromEntityExplosion(EntityExplodeEvent e){
        e.blockList().removeIf(block->block.getType()==Material.SPAWNER
            && block.getState() instanceof CreatureSpawner sp
            && sp.getPersistentDataContainer().has(blockKey,PersistentDataType.STRING));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void protectSpawnerFromBlockExplosion(BlockExplodeEvent e){
        e.blockList().removeIf(block->block.getType()==Material.SPAWNER
            && block.getState() instanceof CreatureSpawner sp
            && sp.getPersistentDataContainer().has(blockKey,PersistentDataType.STRING));
    }

    @EventHandler(ignoreCancelled=true)
    public void preventNativeSpawnerSpawn(SpawnerSpawnEvent e){
        CreatureSpawner sp=e.getSpawner();
        String id=sp.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
        if(id!=null&&data.contains("spawners."+id))e.setCancelled(true);
    }
    private Player playerAttacker(Entity damager){
        if(damager instanceof Player player)return player;
        if(damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player)return player;
        return null;
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void rememberSpawnerHit(EntityDamageByEntityEvent e){
        if(!e.getEntity().getPersistentDataContainer().has(mobKey,PersistentDataType.STRING))return;
        UUID entityId=e.getEntity().getUniqueId();
        Player attacker=playerAttacker(e.getDamager());
        if(attacker==null)lastSpawnerHitSneaking.remove(entityId);
        else lastSpawnerHitSneaking.put(entityId,attacker.isSneaking());
    }

    @EventHandler(ignoreCancelled=true)
    public void death(EntityDeathEvent e){
        String id=e.getEntity().getPersistentDataContainer().get(mobKey,PersistentDataType.STRING);
        if(id==null||!data.contains("spawners."+id))return;
        int stacked=Math.max(1,e.getEntity().getPersistentDataContainer().getOrDefault(stackKey,PersistentDataType.INTEGER,1));
        Player killer=e.getEntity().getKiller();
        Boolean lastHitSneaking=lastSpawnerHitSneaking.remove(e.getEntity().getUniqueId());
        boolean fullStackKill=lastHitSneaking!=null?lastHitSneaking:(killer!=null&&killer.isSneaking());
        int killed=fullStackKill?stacked:1;
        String type=canonicalProfile(data.getString("spawners."+id+".profile",data.getString("spawners."+id+".type","IRON_GOLEM")));
        data.set("spawners."+id+".profile",type);data.set("spawners."+id+".type",type);
        Profile profile=profile(type);Location at=e.getEntity().getLocation().clone();
        List<ItemStack> drops=new ArrayList<>();
        if(profile!=null){
            for(int i=0;i<killed;i++){
                Material chosen=randomDrop(profile.id());
                int amount=java.util.concurrent.ThreadLocalRandom.current().nextInt(profile.min(),profile.max()+1);
                addStackedDrop(drops,chosen,amount);
            }
        }else{
            for(ItemStack original:e.getDrops()){
                int amount=original.getAmount()*killed,max=original.getMaxStackSize();
                while(amount>0){int n=Math.min(max,amount);ItemStack copy=original.clone();copy.setAmount(n);drops.add(copy);amount-=n;}
            }
        }
        e.getDrops().clear();e.setDroppedExp(Math.max(0,e.getDroppedExp())*killed);
        int remaining=fullStackKill?0:Math.max(0,stacked-1);
        data.set("spawners."+id+".mob-uuid",null);
        data.set("spawners."+id+".pending-mob-count",remaining);
        // O próximo golem reaparece exatamente onde o anterior foi derrotado.
        if(remaining>0){
            data.set("spawners."+id+".respawn-world",at.getWorld().getName());
            data.set("spawners."+id+".respawn-x",at.getX());
            data.set("spawners."+id+".respawn-y",at.getY());
            data.set("spawners."+id+".respawn-z",at.getZ());
        }else{
            data.set("spawners."+id+".respawn-world",null);
            data.set("spawners."+id+".respawn-x",null);
            data.set("spawners."+id+".respawn-y",null);
            data.set("spawners."+id+".respawn-z",null);
        }
        data.set("spawners."+id+".next-spawn-at",System.currentTimeMillis()+3000L);
        data.set("spawners."+id+".stack-next-increase-at",0L);
        if(!data.getBoolean("spawners."+id+".drop-ground",false)){
            List<ItemStack> stored=new ArrayList<>();
            for(Object value:data.getList("spawners."+id+".items",List.of()))if(value instanceof ItemStack item)stored.add(item.clone());
            stored.addAll(drops);data.set("spawners."+id+".items",compactItems(stored));
        }else{
            String owner=data.getString("spawners."+id+".owner","");
            boolean isPublic=data.getBoolean("spawners."+id+".public-drops",false);
            for(ItemStack drop:drops){
                Item item=at.getWorld().dropItemNaturally(at,drop);
                item.getPersistentDataContainer().set(dropKey,PersistentDataType.STRING,id);
                if(!isPublic&&!owner.isBlank())try{item.setOwner(UUID.fromString(owner));}catch(Exception ignored){}
            }
        }
        save();
    }
    @EventHandler(ignoreCancelled=true)
    public void protectSpawnerDrops(EntityPickupItemEvent e){
        String id=e.getItem().getPersistentDataContainer().get(dropKey,PersistentDataType.STRING);
        if(id==null||!data.contains("spawners."+id)||data.getBoolean("spawners."+id+".public-drops",false))return;
        String owner=data.getString("spawners."+id+".owner","");
        if(!owner.equals(e.getEntity().getUniqueId().toString()))e.setCancelled(true);
    }
    private Material randomDrop(String profileId){
        Profile selected=profile(profileId);
        return selected==null?Material.IRON_INGOT:selected.drop();
    }
    private void addStackedDrop(List<ItemStack> drops,Material material,int amount){
        int max=material.getMaxStackSize();
        for(ItemStack existing:drops)if(existing.getType()==material&&existing.getAmount()<max){
            int moved=Math.min(amount,max-existing.getAmount());existing.setAmount(existing.getAmount()+moved);amount-=moved;if(amount<=0)return;
        }
        while(amount>0){int moved=Math.min(max,amount);drops.add(new ItemStack(material,moved));amount-=moved;}
    }
    private List<ItemStack> compactItems(List<?> raw){
        List<ItemStack> result=new ArrayList<>();
        for(Object obj:raw){
            if(!(obj instanceof ItemStack item)||item.getType().isAir())continue;
            int amount=item.getAmount(),max=item.getMaxStackSize();
            for(ItemStack existing:result)if(existing.isSimilar(item)&&existing.getAmount()<max){
                int moved=Math.min(amount,max-existing.getAmount());existing.setAmount(existing.getAmount()+moved);amount-=moved;if(amount<=0)break;
            }
            while(amount>0){int moved=Math.min(max,amount);ItemStack copy=item.clone();copy.setAmount(moved);result.add(copy);amount-=moved;}
        }
        return result;
    }
    private void tagMob(LivingEntity mob,String id,int count){
        mob.getPersistentDataContainer().set(mobKey,PersistentDataType.STRING,id);
        mob.getPersistentDataContainer().set(new NamespacedKey(plugin,"ciriland_spawner_mob"),PersistentDataType.BYTE,(byte)1);
        mob.getPersistentDataContainer().set(stackKey,PersistentDataType.INTEGER,count);
        String type=data.getString("spawners."+id+".profile",data.getString("spawners."+id+".type",mob.getType().name()));
        mob.setCustomNameVisible(true);
        mob.setCustomName(color("&e"+profileName(profile(type))+" &fX"+count));
        data.set("spawners."+id+".mob-uuid",mob.getUniqueId().toString());
        data.set("spawners."+id+".pending-mob-count",0);
    }
    private int countMobStack(String id){
        String raw=data.getString("spawners."+id+".mob-uuid","");
        try{Entity entity=Bukkit.getEntity(UUID.fromString(raw));if(entity instanceof LivingEntity living&&living.isValid()&&!living.isDead())
            return living.getPersistentDataContainer().getOrDefault(stackKey,PersistentDataType.INTEGER,1);}
        catch(Exception ignored){}
        return Math.max(0,data.getInt("spawners."+id+".pending-mob-count",0));
    }
    private void updateHologram(String id){
        Location block=location(id);if(block==null)return;
        String typeName=data.getString("spawners."+id+".profile",data.getString("spawners."+id+".type","IRON_GOLEM"));
        int count=Math.max(1,data.getInt("spawners."+id+".spawner-count",1));
        Location at=block.clone().add(.5,1.55,.5);
        TextDisplay display=null;

        for(Entity entity:block.getWorld().getNearbyEntities(at,1.6,2.0,1.6)){
            if(entity instanceof ArmorStand legacy
                &&id.equals(legacy.getPersistentDataContainer().get(holoKey,PersistentDataType.STRING))){
                // Remove hologram antigo baseado em ArmorStand invisível.
                legacy.remove();
            }else if(entity instanceof TextDisplay text
                &&id.equals(text.getPersistentDataContainer().get(holoKey,PersistentDataType.STRING))){
                display=text;
            }
        }

        if(display==null){
            display=block.getWorld().spawn(at,TextDisplay.class);
            display.getPersistentDataContainer().set(holoKey,PersistentDataType.STRING,id);
        }

        String line=color("&6&lSPAWNER\n&e"+profileName(profile(typeName))+" &fX"+count);
        Component component=LegacyComponentSerializer.legacySection().deserialize(line);
        display.teleport(at);
        display.text(component);
        display.setBillboard(Display.Billboard.CENTER);
        display.setAlignment(TextDisplay.TextAlignment.CENTER);
        display.setDefaultBackground(false);
        display.setShadowed(true);
        display.setSeeThrough(false);
        display.setLineWidth(240);
        display.setPersistent(true);
        display.setInvulnerable(true);
        display.setSilent(true);
    }
    private void removeHologram(String id){
        Location block=location(id);if(block==null)return;
        for(Entity entity:block.getWorld().getNearbyEntities(block.clone().add(.5,1.5,.5),1.8,2.2,1.8)){
            if((entity instanceof TextDisplay||entity instanceof ArmorStand)
                &&id.equals(entity.getPersistentDataContainer().get(holoKey,PersistentDataType.STRING))){
                entity.remove();
            }
        }
    }

    private void disableVanillaSpawner(CreatureSpawner sp){
        // Mantém o spawner ativo e com uma criatura válida para a miniatura dentro da gaiola,
        // inclusive no cliente Bedrock via Geyser. O evento SpawnerSpawnEvent é cancelado
        // pelo listener abaixo; quem realmente gera as criaturas é o spawnTick do plugin.
        sp.setRequiredPlayerRange(16);
        sp.setSpawnCount(1);
        sp.setMaxNearbyEntities(1);
        sp.setMinSpawnDelay(200);
        sp.setMaxSpawnDelay(800);
        if(sp.getDelay()<=0 || sp.getDelay()==Short.MAX_VALUE) sp.setDelay(200);
    }

    private Location findSpawnLocation(Location spawner,EntityType type){
        World world=spawner.getWorld();
        boolean golem=type==EntityType.IRON_GOLEM;
        int height=golem?3:2;
        int footprint=golem?2:1;
        int baseX=spawner.getBlockX(),baseY=spawner.getBlockY(),baseZ=spawner.getBlockZ();

        // Procura uma plataforma firme e espaço livre para a hitbox completa da criatura.
        // Iron Golem precisa de uma área livre de 2x2 e 3 blocos de altura.
        for(int radius=0;radius<=6;radius++){
            for(int dx=-radius;dx<=radius;dx++){
                for(int dz=-radius;dz<=radius;dz++){
                    if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                    int x=baseX+dx,z=baseZ+dz;
                    for(int dy=-1;dy<=4;dy++){
                        int y=baseY+dy;
                        if(y<=world.getMinHeight()||y+height>=world.getMaxHeight())continue;
                        boolean clear=true;

                        for(int bx=x;bx<x+footprint&&clear;bx++){
                            for(int bz=z;bz<z+footprint&&clear;bz++){
                                if(!world.isChunkLoaded(bx>>4,bz>>4)){clear=false;break;}
                                Block floor=world.getBlockAt(bx,y-1,bz);
                                if(!floor.getType().isSolid()||floor.isLiquid()){clear=false;break;}
                                for(int h=0;h<height;h++){
                                    Block space=world.getBlockAt(bx,y+h,bz);
                                    if(!space.isPassable()||space.isLiquid()){clear=false;break;}
                                }
                            }
                        }
                        if(!clear)continue;
                        return golem
                            ? new Location(world,x+1.0,y,z+1.0)
                            : new Location(world,x+0.5,y,z+0.5);
                    }
                }
            }
        }
        return null;
    }

    private void cleanupOrphanHolograms(){
        for(World world:Bukkit.getWorlds()){
            for(Entity entity:world.getEntities()){
                if(!(entity instanceof TextDisplay||entity instanceof ArmorStand))continue;
                String id=entity.getPersistentDataContainer().get(holoKey,PersistentDataType.STRING);
                if(id==null)continue;
                Location block=location(id);
                if(!data.contains("spawners."+id)||block==null||block.getBlock().getType()!=Material.SPAWNER)
                    entity.remove();
            }
        }
    }

    private void spawnTick(){
        cleanupOrphanHolograms();
        var section=data.getConfigurationSection("spawners");
        if(section==null)return;
        for(String id:new ArrayList<>(section.getKeys(false))){
            Location at=location(id);
            if(at==null)continue;
            if(!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))continue;
            if(at.getBlock().getType()!=Material.SPAWNER)continue;
            if(!(at.getBlock().getState() instanceof CreatureSpawner vanilla))continue;

            String storedId=vanilla.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
            boolean needsSync=!id.equals(storedId);
            if(needsSync) vanilla.getPersistentDataContainer().set(blockKey,PersistentDataType.STRING,id);

            String typeName=canonicalProfile(data.getString("spawners."+id+".profile",
                data.getString("spawners."+id+".type","IRON_GOLEM")));
            data.set("spawners."+id+".profile",typeName);
            data.set("spawners."+id+".type",typeName);
            Profile selected=profile(typeName);
            if(selected==null)continue;

            // Reconstrói a miniatura correta se os dados do bloco forem perdidos após reinício,
            // alteração por outro plugin ou interação pelo cliente Bedrock.
            if(needsSync || vanilla.getSpawnedType()!=selected.entity()
                || vanilla.getRequiredPlayerRange()!=16 || vanilla.getMinSpawnDelay()!=200
                || vanilla.getMaxSpawnDelay()!=800 || vanilla.getDelay()==Short.MAX_VALUE){
                vanilla.setSpawnedType(selected.entity());
                disableVanillaSpawner(vanilla);
                vanilla.update(true,false);
            }
            updateHologram(id);

            EntityType entityType=selected.entity();
            int desired=Math.min(64,Math.max(1,data.getInt("spawners."+id+".spawner-count",1)));
            int pending=Math.max(0,data.getInt("spawners."+id+".pending-mob-count",0));
            int stackAmount=pending>0?pending:desired;
            long now=System.currentTimeMillis();
            long nextSpawnAt=data.getLong("spawners."+id+".next-spawn-at",0L);

            LivingEntity representative=null;
            String trackedUuid=data.getString("spawners."+id+".mob-uuid","");
            try{
                Entity tracked=trackedUuid.isBlank()?null:Bukkit.getEntity(UUID.fromString(trackedUuid));
                if(tracked instanceof LivingEntity living&&living.isValid()&&!living.isDead()
                    &&id.equals(living.getPersistentDataContainer().get(mobKey,PersistentDataType.STRING))){
                    representative=living;
                }
            }catch(IllegalArgumentException ignored){}
            List<Entity> duplicates=new ArrayList<>();
            for(Entity candidate:at.getWorld().getNearbyEntities(at.clone().add(.5,.5,.5),32,16,32)){
                if(!(candidate instanceof LivingEntity living)||!living.isValid()||living.isDead())continue;
                if(!id.equals(living.getPersistentDataContainer().get(mobKey,PersistentDataType.STRING)))continue;
                if(representative==null)representative=living;
                else if(!representative.getUniqueId().equals(living.getUniqueId()))duplicates.add(living);
            }
            for(Entity duplicate:duplicates)duplicate.remove();

            if(representative!=null){
                int actualStack=Math.max(1,representative.getPersistentDataContainer().getOrDefault(stackKey,PersistentDataType.INTEGER,desired));
                long nextIncrease=data.getLong("spawners."+id+".stack-next-increase-at",0L);
                if(nextIncrease<=0L){
                    data.set("spawners."+id+".stack-next-increase-at",now+3000L);
                }else if(now>=nextIncrease){
                    actualStack=(int)Math.min(Integer.MAX_VALUE,(long)actualStack+(long)desired);
                    data.set("spawners."+id+".stack-next-increase-at",now+3000L);
                }
                tagMob(representative,id,actualStack);
                if(representative instanceof IronGolem golem){
                    golem.setAI(true);
                    golem.setRemoveWhenFarAway(false);
                }
                continue;
            }

            if(now<nextSpawnAt)continue;
            Location spawn=null;
            if(pending>0){
                String respawnWorld=data.getString("spawners."+id+".respawn-world","");
                World savedWorld=Bukkit.getWorld(respawnWorld);
                if(savedWorld!=null){
                    Location saved=new Location(savedWorld,
                        data.getDouble("spawners."+id+".respawn-x"),
                        data.getDouble("spawners."+id+".respawn-y"),
                        data.getDouble("spawners."+id+".respawn-z"));
                    if(savedWorld.isChunkLoaded(saved.getBlockX()>>4,saved.getBlockZ()>>4))
                        spawn=saved;
                }
            }
            if(spawn==null)spawn=findSpawnLocation(at,entityType);
            if(spawn==null){
                if(blockedSpawnWarnings.add(id))
                    plugin.getLogger().warning("Spawner "+id+" sem espaço válido para "+entityType+". Abra uma plataforma sólida de 2x2 com 3 blocos livres acima para o Iron Golem.");
                continue;
            }
            Entity entity;
            String pendingKey=key(spawn);
            pendingSpawnerSpawns.add(pendingKey);
            try{
                entity=at.getWorld().spawnEntity(spawn,entityType,CreatureSpawnEvent.SpawnReason.CUSTOM);
            }catch(RuntimeException ex){
                plugin.getLogger().warning("Falha ao gerar criatura do spawner "+id+" em "+spawn+": "+ex.getClass().getSimpleName()+": "+ex.getMessage());
                continue;
            }finally{
                pendingSpawnerSpawns.remove(pendingKey);
            }
            if(entity instanceof LivingEntity living && entity.isValid() && !entity.isDead()){
                blockedSpawnWarnings.remove(id);
                tagMob(living,id,stackAmount);
                data.set("spawners."+id+".respawn-world",null);
                data.set("spawners."+id+".respawn-x",null);
                data.set("spawners."+id+".respawn-y",null);
                data.set("spawners."+id+".respawn-z",null);
                data.set("spawners."+id+".next-spawn-at",now+3000L);
                data.set("spawners."+id+".stack-next-increase-at",now+3000L);
                if(living instanceof IronGolem golem){
                    golem.setAI(true);
                    golem.setAware(true);
                    golem.setRemoveWhenFarAway(false);
                }
                plugin.getLogger().info("Spawner "+id+" gerou "+entityType+" em "+spawn);
            }else{
                if(entity!=null)entity.remove();
                data.set("spawners."+id+".next-spawn-at",now+1000L);
                plugin.getLogger().warning("Spawner "+id+" tentou gerar "+entityType+", mas a entidade foi cancelada/removida por outro listener.");
            }
        }
        save();
    }
}