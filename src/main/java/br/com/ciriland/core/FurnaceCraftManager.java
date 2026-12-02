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
    private static final int FUEL=49;
    private static final int[] INPUT_SLOTS={10,11,12,19,20,21,28,29,30,37,38,39,46,47,48};
    private static final int[] OUTPUT_SLOTS={14,15,16,23,24,25,32,33,34,41,42,43,50,51,52};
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
        Tier t=tier(id);
        Inventory inv=Bukkit.createInventory(null,54,FURNACE_PREFIX+id);
        inv.setItem(4,item(t.icon(),"&6"+t.name(),List.of(
            "&7Entrada: 15 espaços para itens crus",
            "&7Saída: 15 espaços para resultados",
            "&7Use Shift+clique para mover rapidamente",
            "&7Shulkers e itens não fundíveis são recusados"
        ),"INFO"));
        for(int slot:INPUT_SLOTS) inv.setItem(slot,null);
        for(int slot:OUTPUT_SLOTS) inv.setItem(slot,null);
        inv.setItem(FUEL,item(t.fuel()?Material.COAL:Material.BLAZE_POWDER,
            t.fuel()?"&6COMBUSTÍVEL":"&bSEM COMBUSTÍVEL",
            List.of(t.fuel()?"&7Coloque combustível aqui":"&7Esta fornalha não precisa de combustível"),"FUEL_INFO"));
        inv.setItem(8,item(Material.GOLD_INGOT,"&a&lVENDER TUDO",List.of(
            "&7Vende todos os itens prontos na saída",
            "&7Entrada e combustível não são vendidos",
            "&eClique para receber as moedas"
        ),"SELL_ALL"));
        loadSlots(p,id,inv);
        // Registra após abrir para o evento de fechar o menu anterior não apagar a nova sessão.
        p.openInventory(inv);
        openFurnaces.put(p.getUniqueId(),inv);
        openTypes.put(p.getUniqueId(),id);
    }
    private void loadSlots(Player p,String id,Inventory inv){
        String base=ownedPath(p,id)+".inventory.";
        for(int slot:INPUT_SLOTS){
            ItemStack stack=data.getItemStack(base+"input."+slot);
            if(stack!=null) inv.setItem(slot,stack);
        }
        for(int slot:OUTPUT_SLOTS){
            ItemStack stack=data.getItemStack(base+"output."+slot);
            if(stack!=null) inv.setItem(slot,stack);
        }
        ItemStack fuel=data.getItemStack(base+"fuel");
        if(fuel==null) fuel=data.getItemStack(base+"13"); // migra o combustível do menu antigo
        if(fuel!=null) inv.setItem(FUEL,fuel);
        // Migra a entrada e a saída do formato antigo, sem descartar nenhum item.
        ItemStack legacyInput=data.getItemStack(base+"11");
        if(legacyInput!=null && inv.getItem(11)==null) inv.setItem(11,legacyInput);
        ItemStack legacyOutput=data.getItemStack(base+"15");
        if(legacyOutput!=null && inv.getItem(14)==null) inv.setItem(14,legacyOutput);
    }
    private boolean saveSlots(UUID uuid,String id,Inventory inv){
        String base="players."+uuid+".owned."+id+".inventory.";
        for(int slot:INPUT_SLOTS){
            ItemStack stack=inv.getItem(slot);
            data.set(base+"input."+slot,stack==null||stack.getType().isAir()?null:stack.clone());
        }
        for(int slot:OUTPUT_SLOTS){
            ItemStack stack=inv.getItem(slot);
            data.set(base+"output."+slot,stack==null||stack.getType().isAir()?null:stack.clone());
        }
        ItemStack fuel=inv.getItem(FUEL);
        data.set(base+"fuel",fuel==null||fuel.getType().isAir()?null:fuel.clone());
        // Remove as chaves do formato antigo somente depois de migrar os itens para os novos espaços.
        data.set(base+"11",null);
        data.set(base+"13",null);
        data.set(base+"15",null);
        return save();
    }
    private boolean save(){
        try{data.save(file);return true;}
        catch(Exception ex){plugin.getLogger().severe("Falha ao salvar fornalhas.yml: "+ex.getMessage());return false;}
    }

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
            if(p.getInventory().firstEmpty()==-1){
                p.sendMessage(PREFIX+ChatColor.RED+"Seu inventário está cheio. Libere um espaço antes de comprar.");return;
            }
            if(t.price()>0&&!economy.withdrawBalance(p.getUniqueId(),t.price())){
                p.sendMessage(PREFIX+ChatColor.RED+"Saldo insuficiente para comprar esta fornalha.");return;
            }
            p.getInventory().addItem(createFurnaceItem(t));
            p.sendMessage(PREFIX+ChatColor.GREEN+"Você recebeu "+t.name()+"! Segure o item e clique com o botão direito para abrir.");
            p.closeInventory();return;
        }
        String id=openTypes.get(p.getUniqueId());
        if(id==null||!title.equals(FURNACE_PREFIX+id))return;
        Inventory inv=e.getView().getTopInventory();
        int raw=e.getRawSlot();
        if(raw<0)return;
        if(raw==8){
            e.setCancelled(true);
            sellAllOutputs(p,inv,id);
            return;
        }
        if(raw>=inv.getSize()){
            e.setCancelled(true);
            if(!e.isShiftClick())return;
            ItemStack moving=e.getCurrentItem();
            if(moving==null||moving.getType().isAir())return;
            if(tier(id).fuel()&&fuelValue(moving.getType())>0){
                ItemStack remainder=addToSlot(inv,FUEL,moving);
                e.getClickedInventory().setItem(e.getSlot(),remainder);
            }else if(smelt(moving)!=null&&!isContainerItem(moving)){
                ItemStack remainder=addToSlots(inv,INPUT_SLOTS,moving);
                e.getClickedInventory().setItem(e.getSlot(),remainder);
            }else{
                p.sendMessage(PREFIX+ChatColor.RED+"Esse item não pode ser colocado para fundir nesta fornalha.");
            }
            saveSlots(p.getUniqueId(),id,inv);return;
        }
        if(raw==FUEL || contains(INPUT_SLOTS,raw)){
            e.setCancelled(true);
            if(e.isShiftClick()){
                ItemStack stored=inv.getItem(raw);
                if(stored!=null&&!stored.getType().isAir()){
                    Map<Integer,ItemStack> leftovers=p.getInventory().addItem(stored.clone());
                    if(leftovers.isEmpty())inv.setItem(raw,null);
                    else inv.setItem(raw,leftovers.values().iterator().next());
                    saveSlots(p.getUniqueId(),id,inv);
                }
                return;
            }
            if(raw==FUEL){
                if(!tier(id).fuel()){
                    p.sendMessage(PREFIX+ChatColor.RED+"Esta fornalha não usa combustível.");
                    return;
                }
                handleStorageClick(p,inv,raw,true,e.getClick());
            }else{
                handleInputClick(p,inv,raw,e.getClick());
            }
            saveSlots(p.getUniqueId(),id,inv);
            return;
        }
        if(contains(OUTPUT_SLOTS,raw)){
            if(e.isShiftClick()){
                ItemStack output=inv.getItem(raw);
                if(output!=null&&!output.getType().isAir()){
                    Map<Integer,ItemStack> leftovers=p.getInventory().addItem(output.clone());
                    if(leftovers.isEmpty())inv.setItem(raw,null);
                    else inv.setItem(raw,leftovers.values().iterator().next());
                }
            }else handleOutputClick(p,inv,raw);
            saveSlots(p.getUniqueId(),id,inv);
        }
    }
    private void sellAllOutputs(Player p,Inventory inv,String id){
        for(int slot:OUTPUT_SLOTS){
            ItemStack stack=inv.getItem(slot);
            if(economy.requiresSaleConfirmation(stack)){
                economy.confirmKitSale(p,()->sellAllOutputsConfirmed(p,inv,id));
                return;
            }
        }
        sellAllOutputsConfirmed(p,inv,id);
    }

    private void sellAllOutputsConfirmed(Player p,Inventory inv,String id){
        Map<Integer,ItemStack> backup=new LinkedHashMap<>();
        double total=0.0;
        int units=0;
        for(int slot:OUTPUT_SLOTS){
            ItemStack stack=inv.getItem(slot);
            if(stack==null||stack.getType().isAir())continue;
            double value=economy.saleValue(stack);
            if(value<=0.0)continue;
            backup.put(slot,stack.clone());
            total+=value;
            units+=stack.getAmount();
        }
        if(backup.isEmpty()||!Double.isFinite(total)||total<=0.0){
            p.sendMessage(PREFIX+ChatColor.RED+"Não há itens prontos permitidos para vender.");
            return;
        }
        for(int slot:backup.keySet())inv.setItem(slot,null);
        if(!saveSlots(p.getUniqueId(),id,inv)){
            for(Map.Entry<Integer,ItemStack> entry:backup.entrySet())inv.setItem(entry.getKey(),entry.getValue());
            p.sendMessage(PREFIX+ChatColor.RED+"Não foi possível salvar a fornalha. Venda cancelada.");
            return;
        }
        if(!economy.depositBalance(p.getUniqueId(),total)){
            for(Map.Entry<Integer,ItemStack> entry:backup.entrySet())inv.setItem(entry.getKey(),entry.getValue());
            saveSlots(p.getUniqueId(),id,inv);
            p.sendMessage(PREFIX+ChatColor.RED+"A venda falhou. Os itens foram devolvidos à saída.");
            return;
        }
        p.sendMessage(PREFIX+ChatColor.GREEN+"Saída vendida por "+ChatColor.YELLOW+money(total)
            +" moedas "+ChatColor.GRAY+"("+units+" itens).");
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        String id=openTypes.get(p.getUniqueId());
        if(id==null||!e.getView().getTitle().equals(FURNACE_PREFIX+id))return;
        ItemStack moving=e.getOldCursor();
        if(moving==null||moving.getType().isAir()){e.setCancelled(true);return;}
        boolean touchesInput=false;
        for(int raw:e.getRawSlots()){
            if(raw>=e.getView().getTopInventory().getSize())continue;
            boolean input=contains(INPUT_SLOTS,raw), fuel=raw==FUEL&&tier(id).fuel();
            if(!input&&!fuel){e.setCancelled(true);return;}
            if(fuel&&fuelValue(moving.getType())<=0){e.setCancelled(true);return;}
            if(input&&(smelt(moving)==null||isContainerItem(moving))){e.setCancelled(true);return;}
            touchesInput|=input||fuel;
        }
        if(touchesInput){
            Bukkit.getScheduler().runTask(plugin,()->{
                if(p.isOnline()&&id.equals(openTypes.get(p.getUniqueId())))
                    saveSlots(p.getUniqueId(),id,e.getView().getTopInventory());
            });
        }
    }
    private boolean contains(int[] slots,int value){for(int slot:slots)if(slot==value)return true;return false;}
    private boolean isContainerItem(ItemStack stack){
        String n=stack.getType().name();
        return n.contains("SHULKER_BOX")||stack.getType()==Material.BUNDLE;
    }
    private void handleInputClick(Player p,Inventory inv,int slot,ClickType click){
        ItemStack cursor=p.getItemOnCursor(),current=inv.getItem(slot);
        boolean right=click.isRightClick();
        if(cursor==null||cursor.getType().isAir()){
            if(current==null||current.getType().isAir())return;
            if(right&&current.getAmount()>1){
                int take=(current.getAmount()+1)/2;
                ItemStack picked=current.clone();picked.setAmount(take);
                current.setAmount(current.getAmount()-take);
                p.setItemOnCursor(picked);
            }else{
                p.setItemOnCursor(current.clone());inv.setItem(slot,null);
            }
            return;
        }
        if(isContainerItem(cursor)||smelt(cursor)==null){
            p.sendMessage(PREFIX+ChatColor.RED+"Esse item não possui receita de fundição nesta fornalha.");return;
        }
        if(current==null||current.getType().isAir()){
            ItemStack placed=cursor.clone();
            if(right){placed.setAmount(1);cursor.setAmount(cursor.getAmount()-1);}
            else p.setItemOnCursor(null);
            inv.setItem(slot,placed);
            if(right&&cursor.getAmount()<=0)p.setItemOnCursor(null);
            return;
        }
        if(current.isSimilar(cursor)){
            int available=current.getMaxStackSize()-current.getAmount();
            int moved=Math.min(right?1:cursor.getAmount(),available);
            if(moved<=0)return;
            current.setAmount(current.getAmount()+moved);
            cursor.setAmount(cursor.getAmount()-moved);
            if(cursor.getAmount()<=0)p.setItemOnCursor(null);
            return;
        }
        if(right||smelt(current)==null||isContainerItem(current))return;
        inv.setItem(slot,cursor.clone());p.setItemOnCursor(current.clone());
    }
    private void handleStorageClick(Player p,Inventory inv,int slot,boolean fuel,ClickType click){
        ItemStack cursor=p.getItemOnCursor(),current=inv.getItem(slot);
        boolean right=click.isRightClick();
        if(cursor==null||cursor.getType().isAir()){
            if(current==null||current.getType().isAir())return;
            p.setItemOnCursor(current.clone());inv.setItem(slot,null);return;
        }
        if(fuel&&fuelValue(cursor.getType())<=0){
            p.sendMessage(PREFIX+ChatColor.RED+"Esse item não serve como combustível.");return;
        }
        if(current==null||current.getType().isAir()){
            ItemStack placed=cursor.clone();
            if(right){placed.setAmount(1);cursor.setAmount(cursor.getAmount()-1);}
            else p.setItemOnCursor(null);
            inv.setItem(slot,placed);
            if(right&&cursor.getAmount()<=0)p.setItemOnCursor(null);
        }else if(current.isSimilar(cursor)){
            int moved=Math.min(right?1:cursor.getAmount(),current.getMaxStackSize()-current.getAmount());
            if(moved<=0)return;
            current.setAmount(current.getAmount()+moved);
            cursor.setAmount(cursor.getAmount()-moved);
            if(cursor.getAmount()<=0)p.setItemOnCursor(null);
        }else{
            if(right||(fuel&&fuelValue(current.getType())<=0))return;
            inv.setItem(slot,cursor.clone());p.setItemOnCursor(current.clone());
        }
    }
    private void handleOutputClick(Player p,Inventory inv,int slot){
        ItemStack output=inv.getItem(slot);
        if(output==null||output.getType().isAir())return;
        ItemStack cursor=p.getItemOnCursor();
        if(cursor==null||cursor.getType().isAir()){
            p.setItemOnCursor(output.clone());inv.setItem(slot,null);
        }else if(cursor.isSimilar(output)){
            int moved=Math.min(output.getAmount(),cursor.getMaxStackSize()-cursor.getAmount());
            if(moved<=0)return;
            cursor.setAmount(cursor.getAmount()+moved);
            if(moved==output.getAmount())inv.setItem(slot,null);
            else output.setAmount(output.getAmount()-moved);
        }
    }
    private ItemStack addToSlot(Inventory inv,int slot,ItemStack moving){
        ItemStack remainder=moving.clone();
        ItemStack current=inv.getItem(slot);
        if(current==null||current.getType().isAir()){
            inv.setItem(slot,remainder);
            return null;
        }
        if(current.isSimilar(remainder)&&current.getAmount()<current.getMaxStackSize()){
            int moved=Math.min(remainder.getAmount(),current.getMaxStackSize()-current.getAmount());
            current.setAmount(current.getAmount()+moved);
            remainder.setAmount(remainder.getAmount()-moved);
        }
        return remainder.getAmount()<=0?null:remainder;
    }
    private ItemStack addToSlots(Inventory inv,int[] slots,ItemStack moving){
        ItemStack remainder=moving.clone();
        for(int slot:slots){
            ItemStack current=inv.getItem(slot);
            if(current!=null&&!current.getType().isAir()&&current.isSimilar(remainder)
                &&current.getAmount()<current.getMaxStackSize()){
                int moved=Math.min(remainder.getAmount(),current.getMaxStackSize()-current.getAmount());
                current.setAmount(current.getAmount()+moved);
                remainder.setAmount(remainder.getAmount()-moved);
                if(remainder.getAmount()<=0)return null;
            }
        }
        for(int slot:slots){
            if(remainder.getAmount()<=0)return null;
            ItemStack current=inv.getItem(slot);
            if(current!=null&&!current.getType().isAir())continue;
            int moved=Math.min(remainder.getAmount(),remainder.getMaxStackSize());
            ItemStack part=remainder.clone();part.setAmount(moved);inv.setItem(slot,part);
            remainder.setAmount(remainder.getAmount()-moved);
        }
        return remainder.getAmount()<=0?null:remainder;
    }
    private void tick(){
        for(Player p:new ArrayList<>(Bukkit.getOnlinePlayers())){
            UUID uuid=p.getUniqueId();String id=openTypes.get(uuid);if(id==null)continue;
            Inventory inv=openFurnaces.get(uuid);
            if(inv==null||!p.getOpenInventory().getTitle().equals(FURNACE_PREFIX+id))continue;
            Tier t=tier(id);
            double budget=progress.getOrDefault(uuid,0.0)+(id.equals("OWNER")?64.0:t.rate()/20.0);
            int requested=(int)Math.floor(budget);
            if(requested<=0){progress.put(uuid,budget);continue;}
            int cooked=0;
            while(cooked<requested){
                int inputSlot=-1;
                ItemStack input=null,result=null;
                for(int slot:INPUT_SLOTS){
                    ItemStack candidate=inv.getItem(slot);
                    if(candidate==null||candidate.getType().isAir()||isContainerItem(candidate))continue;
                    ItemStack possible=smelt(candidate);
                    if(possible==null)continue;
                    if(findOutputSlot(inv,possible)<0)continue;
                    inputSlot=slot;input=candidate;result=possible;break;
                }
                if(inputSlot<0)break;
                if(t.fuel()){
                    int units=fuelUnits.getOrDefault(uuid,0);
                    if(units<=0){
                        ItemStack fuel=inv.getItem(FUEL);
                        if(fuel==null||fuelValue(fuel.getType())<=0)break;
                        units=fuelValue(fuel.getType());
                        fuelUnits.put(uuid,units);
                        if(fuel.getType()==Material.LAVA_BUCKET){
                            fuel.setType(Material.BUCKET);fuel.setAmount(1);
                        }else if(fuel.getAmount()<=1)inv.setItem(FUEL,null);
                        else fuel.setAmount(fuel.getAmount()-1);
                    }
                    fuelUnits.put(uuid,fuelUnits.getOrDefault(uuid,0)-1);
                }
                input.setAmount(input.getAmount()-1);
                if(input.getAmount()<=0)inv.setItem(inputSlot,null);
                int outputSlot=findOutputSlot(inv,result);
                if(outputSlot<0)break;
                ItemStack output=inv.getItem(outputSlot);
                if(output==null||output.getType().isAir())inv.setItem(outputSlot,result.clone());
                else output.setAmount(output.getAmount()+result.getAmount());
                cooked++;
            }
            progress.put(uuid,Math.max(0.0,budget-cooked));
            if(cooked>0)saveSlots(uuid,id,inv);
        }
    }
    private int findOutputSlot(Inventory inv,ItemStack result){
        int empty=-1;
        for(int slot:OUTPUT_SLOTS){
            ItemStack current=inv.getItem(slot);
            if(current==null||current.getType().isAir()){if(empty<0)empty=slot;continue;}
            if(current.isSimilar(result)&&current.getAmount()+result.getAmount()<=current.getMaxStackSize())return slot;
        }
        return empty;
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
        if(input==null||input.getType().isAir())return null;
        ItemStack result=smeltResults.get(input.getType());
        if(result!=null)return result.clone();
        // Procura pela entrada da receita (e não pelo resultado), inclusive receitas
        // registradas depois da inicialização desta fornalha.
        Iterator<Recipe> recipes=Bukkit.recipeIterator();
        while(recipes.hasNext()){
            Recipe recipe=recipes.next();
            if(recipe instanceof FurnaceRecipe furnace
                &&furnace.getInput().getType()==input.getType())return furnace.getResult().clone();
            if(recipe instanceof BlastingRecipe blasting
                &&blasting.getInput().getType()==input.getType())return blasting.getResult().clone();
            if(recipe instanceof SmokingRecipe smoking
                &&smoking.getInput().getType()==input.getType())return smoking.getResult().clone();
        }
        return null;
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
