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

public final class SpawnerManager implements Listener {
    private final CirilandCore plugin;
    private final EconomyMarketKits economy;
    private final File file;
    private final YamlConfiguration data;
    private final NamespacedKey itemKey, blockKey, mobKey, stackKey, dropKey, holoKey;
    private final Map<UUID,String> opened = new HashMap<>();
    private final Map<UUID,List<ItemStack>> overflow = new HashMap<>();
    private final Map<UUID,String> pendingClose = new HashMap<>();
    private static final String SHOP = color("&8Loja de Spawners");
    private static final String CATEGORY_MENU = color("&8Categorias de Spawners");
    private static final String PRODUCTS_MENU = color("&8Spawners disponíveis");
    private final NamespacedKey profileKey, itemCountKey;
    private static final String MENU = color("&8Gerenciar Spawner");
    private static final String STORAGE = color("&8Armazenamento do Spawner");
    private static final EntityType[] TYPES = {
        EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CAVE_SPIDER,
        EntityType.SILVERFISH, EntityType.ENDERMITE, EntityType.HUSK, EntityType.STRAY,
        EntityType.DROWNED, EntityType.PHANTOM, EntityType.WITCH, EntityType.SLIME,
        EntityType.MAGMA_CUBE, EntityType.BLAZE, EntityType.GHAST, EntityType.PIGLIN,
        EntityType.HOGLIN, EntityType.ZOGLIN, EntityType.PIGLIN_BRUTE, EntityType.VINDICATOR,
        EntityType.PILLAGER, EntityType.EVOKER, EntityType.RAVAGER, EntityType.VEX,
        EntityType.CREEPER, EntityType.ENDERMAN, EntityType.GUARDIAN, /* boss-like Elder Guardian excluded */
        EntityType.SHULKER, EntityType.BOGGED, EntityType.BREEZE,
        EntityType.COW, EntityType.PIG, EntityType.SHEEP, EntityType.CHICKEN,
        EntityType.RABBIT, EntityType.WOLF, EntityType.FOX, EntityType.BEE,
        EntityType.CAT, EntityType.MOOSHROOM, EntityType.GOAT, EntityType.TURTLE,
        EntityType.IRON_GOLEM
    };
    private static final EntityType[] BOSSES = {EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.WARDEN};
    private record Profile(String id,String category,String label,EntityType entity,Material drop,int min,int max,double price) { }
    private static final List<Profile> PROFILES=List.of(
        new Profile("WOOD_GOLEM","RESOURCES","Golem de Madeira",EntityType.IRON_GOLEM,Material.OAK_LOG,2,4,12000),
        new Profile("COAL_GOLEM","RESOURCES","Golem de Carvão",EntityType.IRON_GOLEM,Material.COAL,3,6,22000),
        new Profile("COPPER_GOLEM","RESOURCES","Golem de Cobre",EntityType.IRON_GOLEM,Material.COPPER_INGOT,2,4,38000),
        new Profile("IRON_GOLEM","RESOURCES","Golem de Ferro",EntityType.IRON_GOLEM,Material.IRON_INGOT,2,4,65000),
        new Profile("REDSTONE_GOLEM","RESOURCES","Golem de Redstone",EntityType.IRON_GOLEM,Material.REDSTONE,4,8,82000),
        new Profile("LAPIS_GOLEM","RESOURCES","Golem de Lápis-Lazúli",EntityType.IRON_GOLEM,Material.LAPIS_LAZULI,3,6,110000),
        new Profile("GOLD_GOLEM","RESOURCES","Golem de Ouro",EntityType.IRON_GOLEM,Material.GOLD_INGOT,1,3,180000),
        new Profile("EMERALD_GOLEM","RESOURCES","Golem de Esmeralda",EntityType.IRON_GOLEM,Material.EMERALD,1,2,420000),
        new Profile("DIAMOND_GOLEM","RESOURCES","Golem de Diamante",EntityType.IRON_GOLEM,Material.DIAMOND,1,2,850000),
        new Profile("NETHERITE_GOLEM","RESOURCES","Golem de Netherita",EntityType.IRON_GOLEM,Material.NETHERITE_INGOT,1,1,5000000),
        new Profile("CHICKEN","FOOD","Galinha",EntityType.CHICKEN,Material.COOKED_CHICKEN,1,3,7000),
        new Profile("COW","FOOD","Vaca",EntityType.COW,Material.COOKED_BEEF,2,4,11000),
        new Profile("PIG","FOOD","Porco",EntityType.PIG,Material.COOKED_PORKCHOP,2,4,11000),
        new Profile("SHEEP","FOOD","Ovelha",EntityType.SHEEP,Material.COOKED_MUTTON,2,4,12500),
        new Profile("BREAD","FOOD","Produtor de Pão",EntityType.COW,Material.BREAD,1,3,85000),
        new Profile("APPLE","FOOD","Produtor de Maçãs",EntityType.COW,Material.APPLE,1,3,140000),
        new Profile("GOLDEN_APPLE","FOOD","Produtor de Maçã Dourada",EntityType.COW,Material.GOLDEN_APPLE,1,1,850000),
        new Profile("ENCHANTED_GOLDEN_APPLE","FOOD","Produtor de Maçã Dourada Encantada",EntityType.COW,Material.ENCHANTED_GOLDEN_APPLE,1,1,6500000)
    );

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
        Bukkit.getScheduler().runTaskTimer(plugin,this::spawnTick,100L,200L);
    }
    private static String color(String s){return ChatColor.translateAlternateColorCodes('&',s);}
    private String key(Location l){return l.getWorld().getName()+":"+l.getBlockX()+":"+l.getBlockY()+":"+l.getBlockZ();}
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
    private Profile profile(String id){for(Profile p:PROFILES)if(p.id().equalsIgnoreCase(id))return p;return null;}
    private EntityType entityType(String id){Profile p=profile(id);if(p!=null)return p.entity();try{return EntityType.valueOf(id);}catch(Exception ignored){return EntityType.ZOMBIE;}}
    private double price(String id){Profile p=profile(id);if(p!=null)return p.price();try{int i=Arrays.asList(TYPES).indexOf(EntityType.valueOf(id));return Math.max(1800,Math.round(1800.0*Math.pow(1.12,Math.max(0,i))));}catch(Exception ignored){return 25000.0;}}
    public void openShop(Player p){
        Inventory inv=Bukkit.createInventory(null,27,CATEGORY_MENU);
        inv.setItem(11,icon(Material.IRON_BLOCK,"&b&lRECURSOS",List.of("&7Golems de madeira, carvão e minérios","&7Golem de netherita é o mais caro","&eClique para abrir"),"CAT:RESOURCES"));
        inv.setItem(15,icon(Material.COOKED_BEEF,"&6&lCOMIDA",List.of("&7Galinha, vaca, porco e ovelha","&7Pão, maçãs e maçãs douradas","&eClique para abrir"),"CAT:FOOD"));
        inv.setItem(22,icon(Material.GOLD_INGOT,"&6Seu saldo",List.of("&7"+String.format(Locale.US,"%,.0f",economy.balance(p.getUniqueId()))+" moedas"),"NONE"));
        inv.setItem(26,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));p.openInventory(inv);
    }
    private void openCategory(Player p,String category){
        Inventory inv=Bukkit.createInventory(null,54,PRODUCTS_MENU);int slot=0;
        for(Profile profile:PROFILES)if(profile.category().equals(category))
            inv.setItem(slot++,icon(Material.SPAWNER,"&eSpawner: "+profile.label(),
                List.of("&7Preço: &6"+String.format(Locale.US,"%,.0f",profile.price())+" moedas",
                    "&7Drops por unidade: &f"+profile.min()+"-"+profile.max()+"x "+label(profile.drop().name()),
                    "&7Uma entidade representa toda a pilha","&aClique para comprar"),"BUY:"+profile.id()));
        inv.setItem(49,icon(Material.ARROW,"&eVoltar",List.of(),"BACK"));
        inv.setItem(53,icon(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));p.openInventory(inv);
    }
    private ItemStack spawnerItem(String type,int count){
        ItemStack item=new ItemStack(Material.SPAWNER);ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(color("&eSpawner de "+(profile(type)==null?label(entityType(type)):profile(type).label())+" &7X"+count));
        meta.setLore(List.of(color("&7Quantidade empilhada: &f"+count),color("&0TWSMP_SPAWNER_ITEM:"+type)));
        meta.getPersistentDataContainer().set(itemKey,PersistentDataType.STRING,type);
        meta.getPersistentDataContainer().set(profileKey,PersistentDataType.STRING,type);
        meta.getPersistentDataContainer().set(itemCountKey,PersistentDataType.INTEGER,Math.max(1,count));
        item.setItemMeta(meta);return item;
    }
    private void buy(Player p,String type){
        EntityType mob=entityType(type);if(profile(type)==null&&!valid(mob))return;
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
        EntityType entity;try{entity=EntityType.valueOf(type);}catch(Exception ex){e.setCancelled(true);return;}
        if(!valid(entity)){e.setCancelled(true);return;}
        Block b=e.getBlockPlaced();if(!(b.getState() instanceof CreatureSpawner sp)){e.setCancelled(true);return;}
        String id=key(b.getLocation());sp.setSpawnedType(entity);sp.getPersistentDataContainer().set(blockKey,PersistentDataType.STRING,id);sp.update(true,false);
        String mergeId=null;
        for(Block relative:List.of(b.getRelative(1,0,0),b.getRelative(-1,0,0),b.getRelative(0,1,0),b.getRelative(0,-1,0),b.getRelative(0,0,1),b.getRelative(0,0,-1))){
            if(!(relative.getState() instanceof CreatureSpawner other))continue;
            String candidate=other.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
            if(candidate!=null&&data.contains("spawners."+candidate)&&type.equals(data.getString("spawners."+candidate+".type",""))){mergeId=candidate;break;}
        }
        if(mergeId!=null){
            int amount=Math.max(1,data.getInt("spawners."+mergeId+".spawner-count",1));
            data.set("spawners."+mergeId+".spawner-count",Math.min(64,amount+1));
            b.setType(Material.AIR,false);save();
            e.getPlayer().sendMessage(color("&aSpawner combinado! Agora há &fX"+Math.min(64,amount+1)+" &ano bloco existente."));
            return;
        }
        data.set("spawners."+id+".type",type);data.set("spawners."+id+".owner",e.getPlayer().getUniqueId().toString());data.set("spawners."+id+".spawner-count",1);data.set("spawners."+id+".drop-ground",false);data.set("spawners."+id+".public-drops",false);data.set("spawners."+id+".items",new ArrayList<ItemStack>());save();updateHologram(id);
        e.getPlayer().sendMessage(color("&aSpawner de "+label(entity)+" colocado! Clique com o direito para configurar."));
    }
    @EventHandler(ignoreCancelled=true)
    public void breakSpawner(BlockBreakEvent e){
        Block b=e.getBlock();if(!(b.getState() instanceof CreatureSpawner sp))return;
        String id=sp.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
        if(id==null||!data.contains("spawners."+id))return;
        e.setDropItems(false);ItemStack returned=spawnerItem(EntityType.valueOf(data.getString("spawners."+id+".type","ZOMBIE")));returned.setAmount(Math.max(1,Math.min(64,data.getInt("spawners."+id+".spawner-count",1))));b.getWorld().dropItemNaturally(b.getLocation(),returned);
        removeHologram(id);data.set("spawners."+id,null);save();
    }
    @EventHandler(ignoreCancelled=true)
    public void interact(PlayerInteractEvent e){
        if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getClickedBlock()==null)return;
        if(!(e.getClickedBlock().getState() instanceof CreatureSpawner sp))return;
        String id=sp.getPersistentDataContainer().get(blockKey,PersistentDataType.STRING);
        if(id==null||!data.contains("spawners."+id))return;
        e.setCancelled(true);openMenu(e.getPlayer(),id);
    }
    private void openMenu(Player p,String id){
        String type=data.getString("spawners."+id+".type","ZOMBIE");
        Inventory inv=Bukkit.createInventory(null,27,MENU);
        inv.setItem(11,icon(Material.COMPARATOR,"&eConfigurações",List.of("&7Drops no chão: "+(data.getBoolean("spawners."+id+".drop-ground")?"&aSIM":"&cNÃO"),"&7Drops públicos: "+(data.getBoolean("spawners."+id+".public-drops")?"&aSIM":"&cNÃO"),"&eClique para configurar"),"SETTINGS:"+id));
        inv.setItem(15,icon(Material.CHEST,"&6Itens armazenados",List.of("&7Ver e retirar os drops guardados","&7Clique para abrir o baú"),"STORAGE:"+id));
        inv.setItem(4,icon(Material.SPAWNER,"&fSpawner de "+label(EntityType.valueOf(type)),List.of("&7Mobs empilhados automaticamente"),"NONE"));
        p.openInventory(inv);
    }
    private void openSettings(Player p,String id){
        Inventory inv=Bukkit.createInventory(null,27,MENU);
        inv.setItem(10,icon(Material.HOPPER,"&eDrops no chão: "+(data.getBoolean("spawners."+id+".drop-ground")?"&aSIM":"&cNÃO"),List.of("&7Ative para soltar itens ao matar mobs","&eClique para alternar"),"TOGGLE:drop-ground:"+id));
        inv.setItem(16,icon(Material.GOLD_INGOT,"&6Drops públicos: "+(data.getBoolean("spawners."+id+".public-drops")?"&aSIM":"&cNÃO"),List.of("&7Quando ativo, qualquer jogador pode pegar os drops","&eClique para alternar"),"TOGGLE:public-drops:"+id));
        inv.setItem(22,icon(Material.ARROW,"&fVoltar",List.of(),"BACK:"+id));p.openInventory(inv);
    }
    private void openStorage(Player p,String id){
        Inventory inv=Bukkit.createInventory(null,54,STORAGE);
        List<?> items=data.getList("spawners."+id+".items",List.of());
        int slot=0;List<ItemStack> extra=new ArrayList<>();
        for(Object obj:items) if(obj instanceof ItemStack item){if(slot<54)inv.setItem(slot++,item.clone());else extra.add(item.clone());}
        overflow.put(p.getUniqueId(),extra);
        opened.put(p.getUniqueId(),id);p.openInventory(inv);
    }
    @EventHandler
    public void clicks(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;String title=e.getView().getTitle();
        if(title.equals(SHOP)){
            e.setCancelled(true);String t=tag(e.getCurrentItem());if(t==null)return;
            if(t.startsWith("BUY:")){try{buy(p,EntityType.valueOf(t.substring(4)));}catch(Exception ignored){}}
            else if(t.equals("CLOSE"))p.closeInventory();return;
        }
        if(title.equals(MENU)){
            e.setCancelled(true);String t=tag(e.getCurrentItem());if(t==null)return;
            if(t.startsWith("SETTINGS:"))openSettings(p,t.substring(9));
            else if(t.startsWith("STORAGE:"))openStorage(p,t.substring(8));
            else if(t.startsWith("TOGGLE:")){
                String[] a=t.split(":",3);if(a.length==3){String path="spawners."+a[2]+"."+a[1];data.set(path,!data.getBoolean(path));save();openSettings(p,a[2]);}
            }else if(t.startsWith("BACK:"))openMenu(p,t.substring(5));
        }
        if(title.equals(STORAGE)){
            if(e.getRawSlot()>=54 || (e.getRawSlot()<54 && e.getCursor()!=null && !e.getCursor().getType().isAir())) e.setCancelled(true);
        }
    }
    @EventHandler
    public void close(InventoryCloseEvent e){
        if(!e.getView().getTitle().equals(STORAGE)||!(e.getPlayer() instanceof Player p))return;
        String id=opened.remove(p.getUniqueId());if(id==null)return;
        List<ItemStack> items=new ArrayList<>();for(ItemStack item:e.getInventory().getContents())if(item!=null)items.add(item.clone());
        items.addAll(overflow.getOrDefault(p.getUniqueId(),List.of()));
        overflow.remove(p.getUniqueId());
        data.set("spawners."+id+".items",items);save();
    }
    @EventHandler(ignoreCancelled=true)
    public void death(EntityDeathEvent e){
        String id=e.getEntity().getPersistentDataContainer().get(mobKey,PersistentDataType.STRING);
        if(id==null||!data.contains("spawners."+id))return;
        int count=Math.max(1,e.getEntity().getPersistentDataContainer().getOrDefault(stackKey,PersistentDataType.INTEGER,1));
        if(count>1){
            e.setDroppedExp(0);
            Bukkit.getScheduler().runTask(plugin,()->{
                Location at=e.getEntity().getLocation();Location sp=location(id);
                if(sp==null||sp.getBlock().getType()!=Material.SPAWNER)return;
                EntityType type=EntityType.valueOf(data.getString("spawners."+id+".type","ZOMBIE"));
                Entity next=at.getWorld().spawnEntity(at,type);if(next instanceof LivingEntity mob)tagMob(mob,id,count-1);
            });
        }
        if(!data.getBoolean("spawners."+id+".drop-ground",false)){
            List<ItemStack> stored=new ArrayList<>();
            for(Object value:data.getList("spawners."+id+".items",List.of())) if(value instanceof ItemStack item) stored.add(item.clone());
            for(ItemStack drop:e.getDrops())stored.add(drop.clone());
            data.set("spawners."+id+".items",stored);e.getDrops().clear();
        } else {
            Location deathAt=e.getEntity().getLocation().clone();
            Bukkit.getScheduler().runTask(plugin,()->{
                String owner=data.getString("spawners."+id+".owner","");
                boolean isPublic=data.getBoolean("spawners."+id+".public-drops",false);
                for(Entity entity:deathAt.getWorld().getNearbyEntities(deathAt,2,2,2)){
                    if(entity instanceof Item item && item.getPickupDelay()<=10){
                        item.getPersistentDataContainer().set(dropKey,PersistentDataType.STRING,id);
                        if(!isPublic&&!owner.isBlank()){
                            try{item.setOwner(UUID.fromString(owner));}catch(Exception ignored){}
                        }
                    }
                }
            });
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
    private void tagMob(LivingEntity mob,String id,int count){
        mob.getPersistentDataContainer().set(mobKey,PersistentDataType.STRING,id);
        mob.getPersistentDataContainer().set(stackKey,PersistentDataType.INTEGER,count);
        mob.setCustomNameVisible(true);mob.setCustomName(color("&e"+label(mob.getType())+" &fX"+count));
    }

    private void updateHologram(String id){
        Location block=location(id);if(block==null)return;
        String typeName=data.getString("spawners."+id+".type","ZOMBIE");
        int count=Math.max(1,data.getInt("spawners."+id+".spawner-count",1));
        ArmorStand stand=null;
        for(Entity entity:block.getWorld().getNearbyEntities(block.clone().add(.5,1.4,.5),1.2,1.5,1.2)){
            if(entity instanceof ArmorStand a&&id.equals(a.getPersistentDataContainer().get(holoKey,PersistentDataType.STRING))){stand=a;break;}
        }
        if(stand==null){
            stand=block.getWorld().spawn(block.clone().add(.5,1.35,.5),ArmorStand.class);
            stand.setInvisible(true);stand.setMarker(true);stand.setGravity(false);stand.setPersistent(true);
            stand.getPersistentDataContainer().set(holoKey,PersistentDataType.STRING,id);
        }
        stand.setCustomNameVisible(true);
        EntityType type;try{type=EntityType.valueOf(typeName);}catch(Exception ex){type=EntityType.ZOMBIE;}
        stand.setCustomName(color("&e"+label(type)+" &fX"+count));
    }
    private void removeHologram(String id){
        Location block=location(id);if(block==null)return;
        for(Entity entity:block.getWorld().getNearbyEntities(block.clone().add(.5,1.4,.5),1.5,2,1.5))
            if(entity instanceof ArmorStand a&&id.equals(a.getPersistentDataContainer().get(holoKey,PersistentDataType.STRING)))a.remove();
    }

    private void spawnTick(){
        var section=data.getConfigurationSection("spawners");if(section==null)return;
        for(String id:section.getKeys(false)){
            Location at=location(id);if(at==null||at.getBlock().getType()!=Material.SPAWNER)continue;
            updateHologram(id);
            String typeName=data.getString("spawners."+id+".type","ZOMBIE");EntityType type;
            try{type=EntityType.valueOf(typeName);}catch(Exception ex){continue;}
            if(!valid(type))continue;
            Entity nearby=null;for(Entity entity:at.getWorld().getNearbyEntities(at.clone().add(.5,.5,.5),8,4,8))
                if(entity instanceof LivingEntity living&&id.equals(living.getPersistentDataContainer().get(mobKey,PersistentDataType.STRING))){nearby=entity;break;}
            if(nearby instanceof LivingEntity living){
                int count=living.getPersistentDataContainer().getOrDefault(stackKey,PersistentDataType.INTEGER,1);
                if(count<64)tagMob(living,id,count+1);
            }else{
                Location spawn=at.clone().add(.5,1,.5);Entity entity=at.getWorld().spawnEntity(spawn,type,CreatureSpawnEvent.SpawnReason.SPAWNER);
                if(entity instanceof LivingEntity living)tagMob(living,id,Math.max(1,data.getInt("spawners."+id+".spawner-count",1)));else entity.remove();
            }
        }
    }
}