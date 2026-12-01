package br.com.ciriland.core;

import java.util.*;
import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class EnchantManager {
    private final CirilandCore plugin;
    public EnchantManager(CirilandCore plugin){this.plugin=plugin;}
    public boolean command(Player p){
        boolean allowed=p.getName().equalsIgnoreCase("Cirilo01")||p.isOp()
            ||p.hasPermission("ciriland.admin")||p.hasPermission("ciriland.rank.dono")
            ||p.hasPermission("ciriland.rank.vip")||p.hasPermission("ciriland.rank.supervip")\n            ||(plugin.getEconomyMarketKits()!=null&&List.of("vip","supervip").contains(plugin.getEconomyMarketKits().storedRank(p)));
        if(!allowed){p.sendMessage(msg("&cO comando /encantar é exclusivo de VIP, SuperVIP e Dono."));return true;}
        ItemStack item=p.getInventory().getItemInMainHand();
        if(item==null||item.getType().isAir()||item.getType()==Material.ENCHANTED_BOOK){p.sendMessage(msg("&cSegure o item que deseja encantar na mão principal."));return true;}
        Map<String,Integer> enchants=forItem(item.getType());
        int applied=0;
        for(var entry:enchants.entrySet()){
            Enchantment enchant=Registry.ENCHANTMENT.get(NamespacedKey.minecraft(entry.getKey()));
            if(enchant==null||!enchant.canEnchantItem(item))continue;
            item.addUnsafeEnchantment(enchant,entry.getValue());applied++;
        }
        if(applied==0){p.sendMessage(msg("&cNão encontrei encantamentos compatíveis com esse item."));return true;}
        p.getInventory().setItemInMainHand(item);
        p.sendMessage(msg("&aItem encantado! &7Encantamentos aplicados: &f"+applied));
        return true;
    }
    private Map<String,Integer> forItem(Material m){
        String n=m.name();Map<String,Integer> out=new LinkedHashMap<>();
        if(n.endsWith("_SWORD")){put(out,"sharpness",5,"unbreaking",3,"mending",1,"fire_aspect",2,"looting",3,"sweeping_edge",3);}
        else if(n.endsWith("_PICKAXE")||n.endsWith("_AXE")||n.endsWith("_SHOVEL")||n.endsWith("_HOE")){
            put(out,"efficiency",5,"unbreaking",3,"mending",1,"fortune",3);
            if(!n.endsWith("_HOE"))out.put("silk_touch",1);
        } else if(n.endsWith("_HELMET")){put(out,"protection",4,"unbreaking",3,"mending",1,"respiration",3,"aqua_affinity",1);}
        else if(n.endsWith("_CHESTPLATE")){put(out,"protection",4,"unbreaking",3,"mending",1,"thorns",3);}
        else if(n.endsWith("_LEGGINGS")){put(out,"protection",4,"unbreaking",3,"mending",1,"swift_sneak",3);}
        else if(n.endsWith("_BOOTS")){put(out,"protection",4,"unbreaking",3,"mending",1,"feather_falling",4,"depth_strider",3,"soul_speed",3);}
        else if(n.equals("BOW")){put(out,"power",5,"punch",2,"flame",1,"infinity",1,"unbreaking",3);}
        else if(n.equals("CROSSBOW")){put(out,"quick_charge",3,"multishot",1,"piercing",4,"unbreaking",3);}
        else if(n.equals("TRIDENT")){put(out,"impaling",5,"loyalty",3,"channeling",1,"unbreaking",3,"mending",1);}
        else if(n.equals("MACE")){put(out,"density",5,"wind_burst",3,"breach",4,"unbreaking",3,"mending",1);}
        else if(n.equals("ELYTRA")){put(out,"unbreaking",3,"mending",1);}
        else if(n.equals("SHIELD")){put(out,"unbreaking",3,"mending",1);}
        return out;
    }
    private void put(Map<String,Integer> map,Object... values){for(int i=0;i+1<values.length;i+=2)map.put((String)values[i],(Integer)values[i+1]);}
    private String msg(String s){return ChatColor.translateAlternateColorCodes('&',plugin.getConfig().getString("messages.prefix","&8[&5The World SMP&8] &r")+s);}
}