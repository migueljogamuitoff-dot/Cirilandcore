package br.com.ciriland.core;

import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.scheduler.BukkitTask;

public final class FurnaceCraftManager implements Listener {
    private static final String PREFIX=ChatColor.translateAlternateColorCodes('&',"&8[&5The World SMP&8] &r");
    private static final String SHOP_TITLE=ChatColor.translateAlternateColorCodes('&',"&8✦ &5Fornalhas do servidor");
    private static final String FURNACE_PREFIX=ChatColor.translateAlternateColorCodes('&',"&0TWS_FURNACE:");
    private final NamespacedKey furnaceItemKey;
    private static final int INPUT=11,FUEL=13,OUTPUT=15;
    private record Tier(String id,String name,Material icon,double price,double rate,boolean fuel,boolean vip){}
    private static final List<Tier> TIERS=List.of(
        new Tier("NORMAL","Fornalha Normal",Material.FURNACE,0,1.0,true,false),
        new Tier("COAL","Fornalha de Carvão",Material.COAL_BLOCK,12000,2.0,true,false),
        new Tier("COPPER","Fornalha de Cobre",Material.COPPER_INGOT,45000,3.0,true,false),
        new Tier("IRON","Fornalha de Ferro",Material.IRON_INGOT,125000,4.0,true,false),
        new Tier("GOLD","Fornalha de Ouro",Material.GOLD_INGOT,300000,5.0,true,false),
        new Tier("DIAMOND","Fornalha de Diamante",Material.DIAMOND,1250000,5.0,true,false),
        new Tier("NETHERITE","Fornalha de Netherite",Material.NETHERITE_INGOT,4500000,16.0,true,false),
        new Tier("BEDROCK","Fornalha de Bedrock",Material.BEDROCK,0,32.0,true,true),
        new Tier("OWNER","Fornalha Dono/Admin",Material.BEACON,0,64.0,false,false)
    );
    private final CirilandCore plugin;
    private final EconomyMarketKits economy;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID,Inventory> openFurnaces=new HashMap<>();
    private final Map<UUID,String> openTypes=new HashMap<>();
    private final Map<UUID,Double> progress=new HashMap<>();
    private final Map<UUID,Integer> fuelUnits=new HashMap<>();
    private final Map<Material,ItemStack> smeltResults=new EnumMap<>(Material.class);
    private final BukkitTask ticker;

    public FurnaceCraftManager(CirilandCore plugin,EconomyMarketKits economy){
        this.plugin=plugin;this.economy=economy;
        furnaceItemKey=new NamespacedKey(plugin,"furnace_item_type");
        file=new File(plugin.getDataFolder(),"fornalhas.yml");
        data=YamlConfiguration.loadConfiguration(file);
        loadRecipes();
        ticker=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1L,1L);
    }
    public boolean command(Player p,String command){
        if(command.equalsIgnoreCase("craft")){p.openWorkbench(null,true);return true;}
        if(command.equalsIgnoreCase("fornalha")){openShop(p);return true;}
        return false;
    }
    private boolean owner(Player p){
        return p.getName().equalsIgnoreCase("Cirilo01")||p.getName().equalsIgnoreCase("Maedocirilo01")||p.isOp()
            ||p.hasPermission("ciriland.admin")||p.hasPermission("ciriland.rank.dono")
            ||p.hasPermission("ciriland.furnace.owner");
    }
    private boolean vip(Player p){
        return owner(p)||p.hasPermission("ciriland.rank.vip")||p.hasPermission("ciriland.rank.supervip")
            ||p.hasPermission("ciriland.kit.vip")||p.hasPermission("ciriland.kit.supervip")
            ||p.hasPermission("ciriland.vip")||p.hasPermission("ciriland.supervip");
    }
    private String ownedPath(Player p,String id){return "players."+p.getUniqueId()+".owned."+id;}
    private boolean has(Player p,String id){return !id.equals("OWNER")||owner(p);}
    private Tier tier(String id){return TIERS.stream().filter(t->t.id().equals(id)).findFirst().orElse(TIERS.get(0));}
    private void openShop(Player p){
        Inventory inv=Bukkit.createInventory(null,27,SHOP_TITLE);
        int[] slots={10,11,12,13,14,15,16,22,4};
        for(int i=0;i<TIERS.size();i++){
            Tier t=TIERS.get(i);
            boolean locked=t.vip()&&!vip(p);
            if(t.id().equals("OWNER"))locked=!owner(p);
            List<String> lore=new ArrayList<>();
            lore.add("&7Velocidade: &f"+(t.id().equals("OWNER")?"64 itens por tick, instantaneamente":t.rate()+" itens/s"));
            lore.add(t.fuel()?"&7Usa combustível":"&bNão precisa de combustível");
            if(t.vip())lore.add("&6Exclusiva para VIP e SuperVIP");
            if(t.id().equals("OWNER"))lore.add("&dExclusiva para dono/admin e pessoa autorizada");
            lore.add(locked?"&cAcesso restrito":"&eClique para receber a fornalha");
            inv.setItem(slots[i],item(t.icon(),"&6"+t.name(),lore,"TIER:"+t.id()));
        }
        inv.setItem(26,item(Material.BARRIER,"&cFechar",List.of(),"CLOSE"));
        p.openInventory(inv);
    }
        private void openFurnace(Player p,String id){
        Tier t=tier(id);Inventory inv=Bukkit.createInventory(null,27,FURNACE_PREFIX+id);
        inv.setItem(4,item(t.icon(),"&6"+t.name(),List.of("&7Coloque os itens para cozinhar"),"INFO"));
        inv.setItem(10,item(Material.CHEST,"&eENTRADA",List.of("&7Coloque o item cru no espaço ao lado"),"DECOR"));
        inv.setItem(12,item(Material.COAL,"&6COMBUSTÍVEL",List.of(t.fuel()?"&7Carvão, carvão vegetal, bloco de carvão, blaze rod ou lava":"&bSem combustível"),"DECOR"));
        inv.setItem(14,item(Material.COOKED_BEEF,"&aRESULTADO",List.of("&7Retire os itens prontos no espaço ao lado"),"DECOR"));
        loadSlots(p,id,inv);
        // Registra depois de abrir: o evento de fechar o menu anterior não pode limpar esta sessão.
        p.openInventory(inv);
        openFurnaces.put(p.getUniqueId(),inv);openTypes.put(p.getUniqueId(),id);
    }
    private void loadSlots(Player p,String id,Inventory inv){
        String base=ownedPath(p,id)+".inventory.";
        for(int slot:new int[]{INPUT,FUEL,OUTPUT}){ItemStack stack=data.getItemStack(base+slot);if(stack!=null)inv.setItem(slot,stack);}
    }
    private void saveSlots(UUID uuid,String id,Inventory inv){
        String base="players."+uuid+".owned."+id+".inventory.";
        for(int slot:new int[]{INPUT,FUEL,OUTPUT}){ItemStack stack=inv.getItem(slot);data.set(base+slot,stack==null||stack.getType().isAir()?null:stack.clone());}
        save();
    }
    private void save(){try{data.save(file);}catch(Exception ex){plugin.getLogger().severe("Falha ao salvar fornalhas.yml: "+ex.getMessage());}}

    private ItemStack createFurnaceItem(Tier t){
        ItemStack stack=new ItemStack(t.icon());
        ItemMeta meta=stack.getItemMeta();
        meta.setDisplayName(ChatColor.GOLD+t.name());
        meta.setLore(List.of(ChatColor.GRAY+"Clique com o botão direito para abrir",ChatColor.DARK_GRAY+"The World SMP"));
        meta.getPersistentDataContainer().set(furnaceItemKey,org.bukkit.persistence.PersistentDataType.STRING,t.id());
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void useFurnaceItem(PlayerInteractEvent e){
        if(e.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND)return;
        if(e.getAction()!=Action.RIGHT_CLICK_AIR&&e.getAction()!=Action.RIGHT_CLICK_BLOCK)return;
        ItemStack held=e.getItem();
        if(held==null||!held.hasItemMeta())return;
        String id=held.getItemMeta().getPersistentDataContainer().get(furnaceItemKey,org.bukkit.persistence.PersistentDataType.STRING);
        if(id==null)return;
        e.setCancelled(true);
        if(id.equals("OWNER")&&!owner(e.getPlayer())){
            e.getPlayer().sendMessage(PREFIX+ChatColor.RED+"Essa fornalha é exclusiva do dono/admin autorizado.");return;
        }
        if(id.equals("BEDROCK")&&!vip(e.getPlayer())){
            e.getPlayer().sendMessage(PREFIX+ChatColor.RED+"A Fornalha Bedrock exige VIP ou SuperVIP.");return;
        }
        openFurnace(e.getPlayer(),id);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        String title=e.getView().getTitle();
        if(title.equals(SHOP_TITLE)){
            e.setCancelled(true);
            if(e.getRawSlot()<0||e.getRawSlot()>=e.getView().getTopInventory().getSize())return;
            String action=tag(e.getCurrentItem());if(action==null)return;
            if(action.equals("CLOSE")){p.closeInventory();return;}
            if(!action.startsWith("TIER:"))return;
            String id=action.substring(5);Tier t=tier(id);
            if(id.equals("OWNER")&&!owner(p)){p.sendMessage(PREFIX+ChatColor.RED+"Essa fornalha é exclusiva dos donos.");return;}
            if(t.vip()&&!vip(p)){p.sendMessage(PREFIX+ChatColor.RED+"A Fornalha Bedrock exige VIP ou SuperVIP.");return;}
            if(id.equals("OWNER")&&!owner(p)){
                p.sendMessage(PREFIX+ChatColor.RED+"Essa fornalha é exclusiva do dono/admin autorizado.");return;
            }
            if(p.getInventory().firstEmpty()==-1){
                p.sendMessage(PREFIX+ChatColor.RED+"Seu inventário está cheio. Libere um espaço antes de comprar.");return;
            }
            if(t.price()>0&&!economy.withdrawBalance(p.getUniqueId(),t.price())){
                p.sendMessage(PREFIX+ChatColor.RED+"Saldo insuficiente para comprar esta fornalha.");return;
            }
            ItemStack furnace=createFurnaceItem(t);
            p.getInventory().addItem(furnace);
            p.sendMessage(PREFIX+ChatColor.GREEN+"Você recebeu "+t.name()+"! Segure o item e clique com o botão direito para abrir.");
            p.closeInventory();return;
        }
        String id=openTypes.get(p.getUniqueId());
        if(id==null||!title.equals(FURNACE_PREFIX+id))return;
        Inventory inv=e.getView().getTopInventory();int raw=e.getRawSlot();
        if(raw>=inv.getSize()){
            if(e.isShiftClick()){
                e.setCancelled(true);
                ItemStack moving=e.getCurrentItem();
                int target=inv.getItem(INPUT)==null?INPUT:(tier(id).fuel()&&inv.getItem(FUEL)==null?FUEL:-1);
                if(target!=-1&&moving!=null&&!moving.getType().isAir()){
                    inv.setItem(target,moving.clone());e.getClickedInventory().setItem(e.getSlot(),null);
                    saveSlots(p.getUniqueId(),id,inv);
                }
            }
            return;
        }
        e.setCancelled(true);
        if(raw==INPUT||raw==FUEL){
            if(raw==FUEL&&!tier(id).fuel())return;
            ItemStack cursor=e.getCursor(),current=inv.getItem(raw);
            if(cursor==null||cursor.getType().isAir())return;
            if(current==null||current.getType().isAir()){
                inv.setItem(raw,cursor.clone());p.setItemOnCursor(null);
            }else if(current.isSimilar(cursor)&&current.getAmount()<current.getMaxStackSize()){
                int moved=Math.min(cursor.getAmount(),current.getMaxStackSize()-current.getAmount());
                current.setAmount(current.getAmount()+moved);
                if(moved==cursor.getAmount())p.setItemOnCursor(null);
                else{ItemStack left=cursor.clone();left.setAmount(cursor.getAmount()-moved);p.setItemOnCursor(left);}
            }
            saveSlots(p.getUniqueId(),id,inv);return;
        }
        if(raw==OUTPUT){
            ItemStack out=inv.getItem(OUTPUT);if(out==null||out.getType().isAir())return;
            ItemStack cursor=e.getCursor();
            if(cursor==null||cursor.getType().isAir()){p.setItemOnCursor(out.clone());inv.setItem(OUTPUT,null);}
            else if(cursor.isSimilar(out)&&cursor.getAmount()+out.getAmount()<=cursor.getMaxStackSize()){
                cursor.setAmount(cursor.getAmount()+out.getAmount());inv.setItem(OUTPUT,null);
            }
            saveSlots(p.getUniqueId(),id,inv);
        }
    }
    @EventHandler
    public void close(InventoryCloseEvent e){
        if(!(e.getPlayer() instanceof Player p))return;
        String id=openTypes.remove(p.getUniqueId());Inventory inv=openFurnaces.remove(p.getUniqueId());
        progress.remove(p.getUniqueId());fuelUnits.remove(p.getUniqueId());
        if(id!=null&&inv!=null)saveSlots(p.getUniqueId(),id,inv);
    }
    private void tick(){
        for(Player p:new ArrayList<>(Bukkit.getOnlinePlayers())){
            UUID uuid=p.getUniqueId();String id=openTypes.get(uuid);if(id==null)continue;
            Inventory inv=openFurnaces.get(uuid);
            if(inv==null||!p.getOpenInventory().getTitle().equals(FURNACE_PREFIX+id))continue;
            Tier t=tier(id);ItemStack input=inv.getItem(INPUT);
            if(input==null||input.getType().isAir())continue;
            ItemStack result=smelt(input);if(result==null)continue;
            ItemStack output=inv.getItem(OUTPUT);
            if(output!=null&&!output.getType().isAir()&&(!output.isSimilar(result)||output.getAmount()+result.getAmount()>output.getMaxStackSize()))continue;
            double accumulated=progress.getOrDefault(uuid,0.0)+(t.rate()/20.0);
            int amount;
            if(id.equals("OWNER"))amount=64;
            else{amount=(int)Math.floor(accumulated);accumulated-=amount;}
            if(amount<=0){progress.put(uuid,accumulated);continue;}
            int available=output==null||output.getType().isAir()?64:Math.max(0,output.getMaxStackSize()-output.getAmount());
            amount=Math.min(amount,available);
            int cooked=0;
            while(cooked<amount&&input!=null&&!input.getType().isAir()){
                if(t.fuel()){
                    int units=fuelUnits.getOrDefault(uuid,0);
                    if(units<=0){
                        ItemStack fuel=inv.getItem(FUEL);int burn=fuel==null?0:fuelValue(fuel.getType());
                        if(burn<=0)break;
                        units=Math.max(1,burn);fuelUnits.put(uuid,units);
                        if(fuel.getType()==Material.LAVA_BUCKET){fuel.setType(Material.BUCKET);fuel.setAmount(1);}
                        else if(fuel.getAmount()<=1)inv.setItem(FUEL,null);else fuel.setAmount(fuel.getAmount()-1);
                    }
                    fuelUnits.put(uuid,fuelUnits.getOrDefault(uuid,0)-1);
                }
                input.setAmount(input.getAmount()-1);if(input.getAmount()<=0)inv.setItem(INPUT,null);
                if(output==null||output.getType().isAir()){output=result.clone();inv.setItem(OUTPUT,output);}
                else output.setAmount(output.getAmount()+result.getAmount());
                cooked++;input=inv.getItem(INPUT);
                if(input==null||input.getType().isAir())break;
                result=smelt(input);if(result==null)break;
            }
            progress.put(uuid,id.equals("OWNER")?0.0:accumulated+(amount-cooked));
            if(cooked>0)saveSlots(uuid,id,inv);
        }
    }
    private void loadRecipes(){
        Iterator<Recipe> it=Bukkit.recipeIterator();
        while(it.hasNext()){
            Recipe recipe=it.next();
            if(recipe instanceof FurnaceRecipe r)smeltResults.put(r.getInput().getType(),r.getResult().clone());
            else if(recipe instanceof BlastingRecipe r)smeltResults.put(r.getInput().getType(),r.getResult().clone());
            else if(recipe instanceof SmokingRecipe r)smeltResults.put(r.getInput().getType(),r.getResult().clone());
        }
    }
    private ItemStack smelt(ItemStack input){
        ItemStack result=smeltResults.get(input.getType());
        return result==null?null:result.clone();
    }
    private int fuelValue(Material m){
        if(m==Material.LAVA_BUCKET||m==Material.COAL_BLOCK)return 80;
        if(m==Material.COAL||m==Material.CHARCOAL)return 8;
        if(m==Material.BLAZE_ROD)return 12;
        if(m.name().endsWith("_LOG")||m.name().endsWith("_WOOD")||m.name().endsWith("_PLANKS"))return 15;
        if(m==Material.STICK)return 5;return 0;
    }
    private ItemStack item(Material m,String name,List<String> lore,String action){
        ItemStack stack=new ItemStack(m);ItemMeta meta=stack.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&',name));
        meta.setLore(lore.stream().map(x->ChatColor.translateAlternateColorCodes('&',x)).toList());
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin,"furnace_action"),org.bukkit.persistence.PersistentDataType.STRING,action);
        stack.setItemMeta(meta);return stack;
    }
    private String tag(ItemStack stack){
        if(stack==null||!stack.hasItemMeta())return null;
        return stack.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin,"furnace_action"),org.bukkit.persistence.PersistentDataType.STRING);
    }
    private String money(double amount){return String.format(java.util.Locale.US,"%,.0f",amount).replace(',','.');}
    public void shutdown(){
        for(Map.Entry<UUID,Inventory> e:new HashMap<>(openFurnaces).entrySet()){
            String id=openTypes.get(e.getKey());if(id!=null)saveSlots(e.getKey(),id,e.getValue());
        }
        ticker.cancel();save();
    }
}
