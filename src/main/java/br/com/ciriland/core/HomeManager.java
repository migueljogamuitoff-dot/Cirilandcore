package br.com.ciriland.core;

import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

public final class HomeManager implements Listener {
    private final CirilandCore plugin; private final File file; private final YamlConfiguration data;
    private final Map<UUID,Integer> pages=new HashMap<>();
    private static final String TITLE=color("&8✦ &5The World SMP &8- &dSuas Homes");
    private static String color(String s){return ChatColor.translateAlternateColorCodes('&',s);}
    public HomeManager(CirilandCore plugin){this.plugin=plugin;file=new File(plugin.getDataFolder(),"homes.yml");data=YamlConfiguration.loadConfiguration(file);}
    private boolean owner(Player p){return p.getName().equalsIgnoreCase("Cirilo01")||p.isOp()||p.hasPermission("ciriland.kit.dono")||p.hasPermission("ciriland.rank.dono")||p.hasPermission("ciriland.admin");}
    private int limit(Player p){if(owner(p))return Integer.MAX_VALUE;String rank=plugin.getEconomyMarketKits()==null?"":plugin.getEconomyMarketKits().storedRank(p);if(p.hasPermission("ciriland.rank.supervip")||rank.equals("supervip"))return 20;if(p.hasPermission("ciriland.rank.vip")||rank.equals("vip"))return 10;return 4;}
    public boolean command(Player p,String label,String[] args){
        if(label.equalsIgnoreCase("sethome")){if(args.length!=1){p.sendMessage(color("&cUse: /sethome <nome>"));return true;}set(p,args[0]);return true;}
        if(args.length==0){open(p,0);return true;}if(args.length==1){teleport(p,args[0]);return true;}
        p.sendMessage(color("&cUse: /home [nome] ou /sethome <nome>"));return true;
    }
    private String base(Player p){return "players."+p.getUniqueId();}
    private void set(Player p,String name){
        if(!name.matches("[A-Za-z0-9_-]{1,16}")){p.sendMessage(color("&cNome inválido. Use até 16 letras, números, _ ou -."));return;}
        String path=base(p)+"."+name.toLowerCase(Locale.ROOT);
        var section=data.getConfigurationSection(base(p));
        if(!data.contains(path)&&section!=null&&section.getKeys(false).size()>=limit(p)){p.sendMessage(color("&cVocê atingiu seu limite de homes: "+limit(p)+"."));return;}
        Location l=p.getLocation();data.set(path+".world",l.getWorld().getName());data.set(path+".x",l.getX());data.set(path+".y",l.getY());data.set(path+".z",l.getZ());data.set(path+".yaw",l.getYaw());data.set(path+".pitch",l.getPitch());
        if(save())p.sendMessage(color("&aHome &f"+name+"&a salva neste local."));else p.sendMessage(color("&cNão consegui salvar sua home."));
    }
    private void teleport(Player p,String name){
        if(plugin.getCombatManager()!=null&&plugin.getCombatManager().isInCombat(p)){p.sendMessage(color("&cVocê não pode usar home durante o combate."));return;}
        String path=base(p)+"."+name.toLowerCase(Locale.ROOT);if(!data.contains(path)){p.sendMessage(color("&cEssa home não existe. Use /home para ver suas casas."));return;}
        World w=Bukkit.getWorld(data.getString(path+".world",""));if(w==null){p.sendMessage(color("&cO mundo dessa home não está carregado."));return;}
        Location l=new Location(w,data.getDouble(path+".x"),data.getDouble(path+".y"),data.getDouble(path+".z"),(float)data.getDouble(path+".yaw"),(float)data.getDouble(path+".pitch"));
        p.closeInventory();p.teleportAsync(l);p.sendMessage(color("&aTeleportando para &f"+name+"&a..."));
    }
    private void open(Player p,int page){
        List<String> names=new ArrayList<>();var section=data.getConfigurationSection(base(p));if(section!=null)names.addAll(section.getKeys(false));Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        Inventory inv=Bukkit.createInventory(null,54,TITLE);int from=Math.max(0,page*45),to=Math.min(names.size(),from+45);
        for(int i=from;i<to;i++){String n=names.get(i),path=base(p)+"."+n;ItemStack bed=new ItemStack(Material.RED_BED);ItemMeta m=bed.getItemMeta();m.setDisplayName(color("&d&l"+n));m.setLore(List.of(color("&7Mundo: &f"+data.getString(path+".world","?")),color("&7X: &f"+data.getInt(path+".x")+"  &7Y: &f"+data.getInt(path+".y")+"  &7Z: &f"+data.getInt(path+".z")),color("&aClique para teleportar"),color("&0TWSMP_HOME:"+n)));bed.setItemMeta(m);inv.setItem(i-from,bed);}
        if(page>0)inv.setItem(45,button(Material.ARROW,"&ePágina anterior","PREV"));inv.setItem(49,button(Material.BOOK,"&bHomes: "+names.size()+" / "+(owner(p)?"∞":limit(p)),"INFO"));if(to<names.size())inv.setItem(53,button(Material.ARROW,"&ePróxima página","NEXT"));if(names.isEmpty())inv.setItem(22,button(Material.BARRIER,"&cVocê ainda não tem homes","INFO"));pages.put(p.getUniqueId(),page);p.openInventory(inv);
    }
    private ItemStack button(Material mat,String title,String tag){ItemStack i=new ItemStack(mat);ItemMeta m=i.getItemMeta();m.setDisplayName(color(title));m.setLore(List.of(color("&0TWSMP_HOME:"+tag)));i.setItemMeta(m);return i;}
    @EventHandler public void click(InventoryClickEvent e){
        if(!TITLE.equals(e.getView().getTitle())||!(e.getWhoClicked() instanceof Player p))return;e.setCancelled(true);if(e.getRawSlot()<0||e.getRawSlot()>=54)return;
        ItemStack item=e.getCurrentItem();if(item==null||!item.hasItemMeta()||item.getItemMeta().getLore()==null)return;
        String tag=item.getItemMeta().getLore().stream().filter(s->s.startsWith(color("&0TWSMP_HOME:"))).map(s->s.substring(color("&0TWSMP_HOME:").length())).findFirst().orElse("");
        if(tag.equals("PREV"))open(p,Math.max(0,pages.getOrDefault(p.getUniqueId(),0)-1));else if(tag.equals("NEXT"))open(p,pages.getOrDefault(p.getUniqueId(),0)+1);else if(!tag.isBlank()&&!tag.equals("INFO"))teleport(p,tag);
    }
    private boolean save(){try{data.save(file);return true;}catch(Exception ex){plugin.getLogger().severe("Falha ao salvar homes.yml: "+ex.getMessage());return false;}}
}