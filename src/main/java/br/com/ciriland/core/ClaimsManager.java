package br.com.ciriland.core;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ClaimsManager implements Listener {
    private final CirilandCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Location> pos1 = new HashMap<>(), pos2 = new HashMap<>();
    private static final String SHOVEL = color("&6Pá de Proteção");
    private static final String MENU = color("&8✦ &5Ciriland &8- &dTerrenos");
    private static final String MENU_TAG = color("&0CIRILAND_CLAIM:");

    public ClaimsManager(CirilandCore plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "claims.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    public boolean command(Player p, String[] args) {
        if (args.length == 0) {
            p.sendMessage(prefix() + "&e/terreno criar &7- cria sua proteção");
            p.sendMessage(prefix() + "&e/terreno deletar &7- remove sua proteção atual");
            p.sendMessage(prefix() + "&e/terreno info &7- mostra o dono da área");
            p.sendMessage(prefix() + "&e/terreno menu &7- abre o menu de proteção");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "menu" -> openMenu(p);
            case "criar" -> create(p);
            case "deletar", "apagar" -> delete(p);
            case "info" -> info(p);
            case "convidar" -> invite(p, args);
            case "aceitar" -> accept(p);
            case "sair" -> leave(p);
            default -> p.sendMessage(prefix() + "&cUse /terreno [menu|criar|deletar|info|convidar|aceitar|sair].");
        }
        return true;
    }

    private boolean isSurvival(World world) {
        return world.getName().equalsIgnoreCase(plugin.getConfig().getString("worlds.survival", "world"));
    }

    private boolean holdingShovel(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (item.getType() != org.bukkit.Material.GOLDEN_SHOVEL || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.hasDisplayName() && SHOVEL.equals(meta.getDisplayName());
    }

    @EventHandler(ignoreCancelled = true)
    public void select(PlayerInteractEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || e.getClickedBlock() == null || !holdingShovel(e.getPlayer())) return;
        Player p = e.getPlayer();
        if (!isSurvival(p.getWorld())) { p.sendMessage(prefix() + "&cA pá só funciona no Survival principal."); e.setCancelled(true); return; }
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1.put(p.getUniqueId(), e.getClickedBlock().getLocation());
            p.sendMessage(prefix() + "&aPrimeiro ponto selecionado: &f" + coords(e.getClickedBlock()));
            e.setCancelled(true);
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            pos2.put(p.getUniqueId(), e.getClickedBlock().getLocation());
            p.sendMessage(prefix() + "&aSegundo ponto selecionado: &f" + coords(e.getClickedBlock()));
            e.setCancelled(true);
        }
    }

    private void openMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, MENU);
        inv.setItem(10, menuItem(org.bukkit.Material.GOLDEN_SHOVEL, "&6Selecionar terreno", "&7Esquerdo: ponto 1 | Direito: ponto 2"));
        inv.setItem(12, menuItem(org.bukkit.Material.EMERALD_BLOCK, "&aCriar proteção", "&7Cria usando os dois pontos selecionados."));
        inv.setItem(14, menuItem(org.bukkit.Material.MAP, "&eInformações", "&7Mostra o dono da área atual."));
        inv.setItem(16, menuItem(org.bukkit.Material.BARRIER, "&cRemover proteção", "&7Remove seu terreno atual."));
        p.openInventory(inv);
    }

    private ItemStack menuItem(org.bukkit.Material material, String title, String lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(title));
        meta.setLore(java.util.List.of(color(lore), MENU_TAG + material.name()));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void menuClick(InventoryClickEvent e) {
        if (!MENU.equals(e.getView().getTitle())) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getRawSlot() < 0 || e.getRawSlot() >= e.getView().getTopInventory().getSize()) return;
        ItemStack item = e.getCurrentItem();
        if (item == null || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return;
        String tag = item.getItemMeta().getLore().stream().filter(line -> line.startsWith(MENU_TAG)).findFirst().orElse("");
        if (!tag.startsWith(MENU_TAG)) return;
        switch (tag.substring(MENU_TAG.length())) {
            case "GOLDEN_SHOVEL" -> p.sendMessage(prefix() + "&eUse a pá dourada: clique esquerdo para o ponto 1 e direito para o ponto 2.");
            case "EMERALD_BLOCK" -> { p.closeInventory(); create(p); }
            case "MAP" -> { p.closeInventory(); info(p); }
            case "BARRIER" -> { p.closeInventory(); delete(p); }
        }
    }

    private void create(Player p) {
        if (!isSurvival(p.getWorld())) { p.sendMessage(prefix() + "&cTerrenos só podem ser criados no Survival."); return; }
        Location a=pos1.get(p.getUniqueId()), b=pos2.get(p.getUniqueId());
        if (a==null || b==null || !a.getWorld().equals(b.getWorld())) { p.sendMessage(prefix() + "&cSelecione os dois pontos com a pá dourada."); return; }
        int minX=Math.min(a.getBlockX(),b.getBlockX()), maxX=Math.max(a.getBlockX(),b.getBlockX());
        int minZ=Math.min(a.getBlockZ(),b.getBlockZ()), maxZ=Math.max(a.getBlockZ(),b.getBlockZ());
        long area=(long)(maxX-minX+1)*(maxZ-minZ+1);
        int minArea=plugin.getConfig().getInt("claims.min-area", 25), maxArea=plugin.getConfig().getInt("claims.max-area", 10000);
        if(area<minArea || area>maxArea) { p.sendMessage(prefix() + "&cÁrea inválida. Limite: " + minArea + " até " + maxArea + " blocos."); return; }
        for(String id:data.getConfigurationSection("claims")==null?java.util.Set.<String>of():data.getConfigurationSection("claims").getKeys(false)) {
            String path="claims."+id;
            if(!data.getString(path+".world","").equals(a.getWorld().getName())) continue;
            if(overlap(minX,maxX,minZ,maxZ,data.getInt(path+".minX"),data.getInt(path+".maxX"),data.getInt(path+".minZ"),data.getInt(path+".maxZ"))) {
                p.sendMessage(prefix()+"&cEssa área já está protegida por outro jogador."); return;
            }
        }
        String id=UUID.randomUUID().toString(), path="claims."+id;
        data.set(path+".owner",p.getUniqueId().toString()); data.set(path+".world",a.getWorld().getName());
        data.set(path+".minX",minX); data.set(path+".maxX",maxX); data.set(path+".minZ",minZ); data.set(path+".maxZ",maxZ);
        data.set(path+".members", java.util.List.of());
        save(); p.sendMessage(prefix()+"&aTerreno criado e protegido com sucesso!");
    }

    private void delete(Player p) {
        String id=findClaim(p.getLocation());
        if(id==null || !p.getUniqueId().toString().equals(data.getString("claims."+id+".owner"))) { p.sendMessage(prefix()+"&cVocê precisa estar no seu próprio terreno."); return; }
        data.set("claims."+id,null); save(); p.sendMessage(prefix()+"&aTerreno removido.");
    }

    private void info(Player p) {
        String id=findClaim(p.getLocation());
        if(id==null) { p.sendMessage(prefix()+"&eEsta área não possui proteção."); return; }
        String owner=data.getString("claims."+id+".owner","");
        String nick=Bukkit.getOfflinePlayer(UUID.fromString(owner)).getName();
        p.sendMessage(prefix()+"&eTerreno protegido por: &f"+(nick==null?"Jogador":nick));
    }

    private String findClaim(Location l) {
        if(l.getWorld()==null) return null;
        if(data.getConfigurationSection("claims")==null) return null;
        for(String id:data.getConfigurationSection("claims").getKeys(false)) {
            String path="claims."+id;
            if(!l.getWorld().getName().equals(data.getString(path+".world"))) continue;
            if(l.getBlockX()>=data.getInt(path+".minX") && l.getBlockX()<=data.getInt(path+".maxX")
              && l.getBlockZ()>=data.getInt(path+".minZ") && l.getBlockZ()<=data.getInt(path+".maxZ")) return id;
        }
        return null;
    }

    private void invite(Player p, String[] args) {
        if (args.length < 2) { p.sendMessage(prefix()+"&cUse /terreno convidar <jogador>."); return; }
        String id=findClaim(p.getLocation());
        if (id==null || !p.getUniqueId().toString().equals(data.getString("claims."+id+".owner"))) {
            p.sendMessage(prefix()+"&cVocê precisa estar no seu terreno para convidar."); return;
        }
        Player target=Bukkit.getPlayerExact(args[1]);
        if (target==null || target.equals(p)) { p.sendMessage(prefix()+"&cJogador não encontrado ou inválido."); return; }
        data.set("invites."+target.getUniqueId()+"."+id, true);
        save();
        target.sendMessage(prefix()+"&aVocê recebeu convite para entrar no terreno de &f"+p.getName()+"&a. Use /terreno aceitar.");
        p.sendMessage(prefix()+"&aConvite enviado para &f"+target.getName()+".");
    }

    private void accept(Player p) {
        if (data.getConfigurationSection("invites."+p.getUniqueId())==null) {
            p.sendMessage(prefix()+"&cVocê não tem convites pendentes."); return;
        }
        String id=data.getConfigurationSection("invites."+p.getUniqueId()).getKeys(false).stream().findFirst().orElse(null);
        if (id==null || !data.contains("claims."+id)) {
            p.sendMessage(prefix()+"&cEste convite não é mais válido."); return;
        }
        java.util.List<String> members=data.getStringList("claims."+id+".members");
        String uuid=p.getUniqueId().toString();
        if (!members.contains(uuid)) members.add(uuid);
        data.set("claims."+id+".members",members);
        data.set("invites."+p.getUniqueId(),null);
        save();
        p.sendMessage(prefix()+"&aVocê agora é membro deste terreno.");
    }

    private void leave(Player p) {
        String id=findClaim(p.getLocation());
        if (id==null) { p.sendMessage(prefix()+"&cVocê não está em um terreno."); return; }
        java.util.List<String> members=data.getStringList("claims."+id+".members");
        if (!members.remove(p.getUniqueId().toString())) {
            p.sendMessage(prefix()+"&cVocê não é membro deste terreno."); return;
        }
        data.set("claims."+id+".members",members);
        save();
        p.sendMessage(prefix()+"&aVocê saiu do terreno.");
    }

    private boolean canBuild(Player p, Location l) {
        String id=findClaim(l);
        if (id==null) return true;
        String uuid=p.getUniqueId().toString();
        return uuid.equals(data.getString("claims."+id+".owner"))
            || data.getStringList("claims."+id+".members").contains(uuid);
    }
    @EventHandler(ignoreCancelled=true) public void breakBlock(BlockBreakEvent e) { if(isSurvival(e.getBlock().getWorld())&&!canBuild(e.getPlayer(),e.getBlock().getLocation())) { e.setCancelled(true); deny(e.getPlayer(),e.getBlock()); } }
    @EventHandler(ignoreCancelled=true) public void placeBlock(BlockPlaceEvent e) { if(isSurvival(e.getBlock().getWorld())&&!canBuild(e.getPlayer(),e.getBlock().getLocation())) { e.setCancelled(true); deny(e.getPlayer(),e.getBlock()); } }
    @EventHandler(ignoreCancelled=true) public void bucketEmpty(PlayerBucketEmptyEvent e) { if(isSurvival(e.getBlock().getWorld())&&!canBuild(e.getPlayer(),e.getBlock().getLocation())) {e.setCancelled(true); e.getPlayer().sendMessage(prefix()+"&cVocê não pode fazer isso neste terreno.");} }
    @EventHandler(ignoreCancelled=true) public void bucketFill(PlayerBucketFillEvent e) { if(isSurvival(e.getBlock().getWorld())&&!canBuild(e.getPlayer(),e.getBlock().getLocation())) {e.setCancelled(true); e.getPlayer().sendMessage(prefix()+"&cVocê não pode fazer isso neste terreno.");} }
    @EventHandler(ignoreCancelled=true) public void interact(PlayerInteractEvent e) {
        if(e.getClickedBlock()==null || !isSurvival(e.getPlayer().getWorld()) || canBuild(e.getPlayer(),e.getClickedBlock().getLocation())) return;
        if(e.getClickedBlock().getState() instanceof org.bukkit.block.Container || e.getClickedBlock().getType().name().contains("DOOR") || e.getClickedBlock().getType().name().contains("BUTTON") || e.getClickedBlock().getType().name().contains("LEVER") || e.getClickedBlock().getType().name().contains("GATE")) {
            e.setCancelled(true); e.getPlayer().sendMessage(prefix()+"&cEste terreno pertence a outro jogador.");
        }
    }
    @EventHandler(ignoreCancelled=true) public void explosion(EntityExplodeEvent e) {
        if(!isSurvival(e.getLocation().getWorld())) return;
        e.blockList().removeIf(b -> findClaim(b.getLocation())!=null);
    }
    private void deny(Player p, Block b) { p.sendMessage(prefix()+"&cEste terreno pertence a outro jogador."); }
    private boolean overlap(int ax1,int ax2,int az1,int az2,int bx1,int bx2,int bz1,int bz2) { return ax1<=bx2&&ax2>=bx1&&az1<=bz2&&az2>=bz1; }
    private String coords(Block b) { return b.getX()+", "+b.getY()+", "+b.getZ(); }
    private void save() { try { data.save(file); } catch(Exception ex) { plugin.getLogger().severe("Falha ao salvar claims.yml: "+ex.getMessage()); } }
    private String prefix() { return color(plugin.getConfig().getString("messages.prefix","&8[&5Ciriland&8] &r")); }
    private static String color(String s) { return ChatColor.translateAlternateColorCodes('&',s==null?"":s); }
}
