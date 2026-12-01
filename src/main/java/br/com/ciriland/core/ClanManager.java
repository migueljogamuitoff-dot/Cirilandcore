package br.com.ciriland.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.EventPriority;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.file.YamlConfiguration;

/** Clãs persistentes do The World SMP. */
public final class ClanManager implements Listener {
    private static final String MENU_TITLE = ChatColor.DARK_PURPLE + "✦ The World SMP - Clãs";
    private static final String MENU_MARK = ChatColor.BLACK + "TWSMP_CLAN_MENU";
    private static final String SETTINGS_TITLE = ChatColor.DARK_PURPLE + "✦ Configurações do Clã";
    private static final String ROLE_TITLE = ChatColor.DARK_PURPLE + "✦ Permissões do Cargo";
    private record Invite(String clan, UUID inviter, long expires) { }
    private static final int MAX_MEMBERS = 20;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Invite> invites = new HashMap<>();

    public ClanManager(CirilandCore plugin) {
        file = new File(plugin.getDataFolder(), "clans.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    public boolean command(Player p, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("menu")) { openMenu(p); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "criar" -> create(p,args);
            case "convidar", "invite" -> invite(p,args);
            case "aceitar", "accept" -> accept(p);
            case "recusar", "deny" -> { invites.remove(p.getUniqueId()); msg(p,"&cConvite recusado."); }
            case "sair", "leave" -> leave(p);
            case "info", "ver" -> info(p,args.length>1?args[1]:null);
            case "lista", "membros" -> membersInfo(p);
            case "chat", "c" -> chat(p,args);
            case "expulsar", "kick" -> kick(p,args);
            case "promover" -> promote(p,args);
            case "lider" -> transfer(p,args);
            case "dissolver", "disband" -> disband(p);
            case "config", "configuracoes" -> openSettings(p);
            default -> help(p);
        }
        return true;
    }

    private void create(Player p,String[] a) {
        if (clan(p.getUniqueId())!=null) { msg(p,"&cVocê já pertence a um clã."); return; }
        if (a.length<2 || !a[1].matches("[A-Za-z0-9_]{3,16}")) { msg(p,"&eUse /clan criar <nome> (3–16 letras, números ou _)."); return; }
        String id=a[1].toLowerCase(Locale.ROOT);
        String abbreviation=makeAbbreviation(a[1]);
        if (data.contains("clans."+id)) { msg(p,"&cEsse nome já está em uso."); return; }
        if(data.getConfigurationSection("clans")!=null) {
            for(String existing:data.getConfigurationSection("clans").getKeys(false)) {
                if(abbreviation(existing).equalsIgnoreCase(abbreviation)) {
                    msg(p,"&cA sigla &e"+abbreviation+"&c já está sendo usada pelo clã &e"+name(existing)+"&c.");
                    return;
                }
            }
        }
        data.set("clans."+id+".name",a[1]);
        data.set("clans."+id+".abbreviation",abbreviation);
        data.set("clans."+id+".leader",p.getUniqueId().toString());
        data.set("clans."+id+".members",List.of(p.getUniqueId().toString()));
        data.set("clans."+id+".officers",new ArrayList<String>());
        data.set("players."+p.getUniqueId(),id); save();
        msg(p,"&aClã &e"+a[1]+" &acriado! Sua TAG será &d["+abbreviation+"]&a. Você é o líder.");
    }

    private void invite(Player p,String[] a) {
        String id=requireClan(p); if(id==null)return;
        if(!canUseClanRole(p,"invite")){msg(p,"&cSeu cargo não tem permissão para convidar jogadores.");return;}
        if(a.length<2){msg(p,"&eUse /clan convidar <jogador online>.");return;}
        Player target=Bukkit.getPlayerExact(a[1]);
        if(target==null){msg(p,"&cO jogador precisa estar online.");return;}
        if(clan(target.getUniqueId())!=null){msg(p,"&cEsse jogador já está em um clã.");return;}
        if(memberIds(id).size()>=MAX_MEMBERS){msg(p,"&cLimite de "+MAX_MEMBERS+" membros atingido.");return;}
        invites.put(target.getUniqueId(),new Invite(id,p.getUniqueId(),System.currentTimeMillis()+60000L));
        msg(p,"&aConvite enviado para &e"+target.getName()+".");
        msg(target,"&eVocê foi convidado para &d"+name(id)+" &epor &f"+p.getName()+". Use /clan aceitar em até 60 segundos.");
    }

    private void accept(Player p) {
        if(clan(p.getUniqueId())!=null){msg(p,"&cVocê já está em um clã.");return;}
        Invite in=invites.remove(p.getUniqueId());
        if(in==null||in.expires()<System.currentTimeMillis()||!data.contains("clans."+in.clan())){msg(p,"&cVocê não tem convite válido.");return;}
        List<String> ids=memberIds(in.clan());
        if(ids.size()>=MAX_MEMBERS){msg(p,"&cEsse clã está cheio.");return;}
        ids.add(p.getUniqueId().toString());data.set("clans."+in.clan()+".members",ids);
        data.set("players."+p.getUniqueId(),in.clan());save();
        broadcast(in.clan(),"&a"+p.getName()+" entrou no clã.");
    }

    private void leave(Player p) {
        String id=requireClan(p);if(id==null)return;
        if(isLeader(id,p.getUniqueId())){msg(p,"&cO líder deve transferir a liderança ou dissolver o clã.");return;}
        removeMember(id,p.getUniqueId());msg(p,"&eVocê saiu do clã.");
        broadcast(id,"&e"+p.getName()+" saiu do clã.");
    }

    private void kick(Player p,String[] a) {
        String id=requireClan(p);if(id==null)return;
        if(!isLeader(id,p.getUniqueId())){msg(p,"&cSomente o líder pode expulsar membros.");return;}
        if(a.length<2){msg(p,"&eUse /clan expulsar <jogador>.");return;}
        UUID target=findMember(id,a[1]);
        if(target==null||target.equals(p.getUniqueId())){msg(p,"&cMembro não encontrado.");return;}
        removeMember(id,target);msg(p,"&aMembro removido.");
        Player online=Bukkit.getPlayer(target);if(online!=null)msg(online,"&cVocê foi removido do clã "+name(id)+".");
        broadcast(id,"&eUm membro foi removido do clã.");
    }

    private void promote(Player p,String[] a) {
        String id=requireClan(p);if(id==null)return;
        if(!isLeader(id,p.getUniqueId())||a.length<2){msg(p,"&cUse /clan promover <jogador> (somente líder).");return;}
        UUID target=findMember(id,a[1]);if(target==null||target.equals(p.getUniqueId())){msg(p,"&cMembro não encontrado.");return;}
        List<String> officers=data.getStringList("clans."+id+".officers");
        if(!officers.contains(target.toString()))officers.add(target.toString());
        data.set("clans."+id+".officers",officers);save();msg(p,"&aOficial promovido.");
    }

    private void transfer(Player p,String[] a) {
        String id=requireClan(p);if(id==null)return;
        if(!isLeader(id,p.getUniqueId())||a.length<2){msg(p,"&cUse /clan lider <jogador> (somente líder).");return;}
        UUID target=findMember(id,a[1]);if(target==null||target.equals(p.getUniqueId())){msg(p,"&cMembro não encontrado.");return;}
        data.set("clans."+id+".leader",target.toString());
        List<String> officers=data.getStringList("clans."+id+".officers");officers.remove(target.toString());
        data.set("clans."+id+".officers",officers);save();msg(p,"&aLiderança transferida.");
    }

    private void disband(Player p) {
        String id=requireClan(p);if(id==null)return;
        if(!isLeader(id,p.getUniqueId())){msg(p,"&cSomente o líder pode dissolver o clã.");return;}
        for(String member:memberIds(id))data.set("players."+member,null);
        data.set("clans."+id,null);save();msg(p,"&cClã dissolvido.");
    }

    private void chat(Player p,String[] a) {
        String id=requireClan(p);if(id==null)return;
        if(a.length<2){msg(p,"&eUse /clan chat <mensagem>.");return;}
        String message=String.join(" ",java.util.Arrays.copyOfRange(a,1,a.length));
        broadcast(id,"&8[&dClã&8] &f"+p.getName()+": &7"+message);
    }

    private void info(Player p,String requested) {
        String id=requested==null?clan(p.getUniqueId()):requested.toLowerCase(Locale.ROOT);
        if(id==null||!data.contains("clans."+id)){msg(p,"&cClã não encontrado.");return;}
        OfflinePlayer leader=Bukkit.getOfflinePlayer(UUID.fromString(data.getString("clans."+id+".leader")));
        msg(p,"&d&l"+name(id)+" &8[&d"+abbreviation(id)+"&8] &7- &f"+memberIds(id).size()+"/"+MAX_MEMBERS+" membros");
        msg(p,"&7Líder: &e"+(leader.getName()==null?"desconhecido":leader.getName()));
        msg(p,"&7Membros: &f"+memberNames(id));
    }

    private void membersInfo(Player p){String id=requireClan(p);if(id!=null)info(p,id);}
    private String memberNames(String id) {
        List<String> names=new ArrayList<>();
        for(String raw:memberIds(id)){try{OfflinePlayer op=Bukkit.getOfflinePlayer(UUID.fromString(raw));names.add(op.getName()==null?"desconhecido":op.getName());}catch(IllegalArgumentException ignored){}}
        return String.join("&7, &f",names);
    }
    private UUID findMember(String id,String name) {
        for(String raw:memberIds(id))try{UUID uuid=UUID.fromString(raw);OfflinePlayer op=Bukkit.getOfflinePlayer(uuid);if(op.getName()!=null&&op.getName().equalsIgnoreCase(name))return uuid;}catch(IllegalArgumentException ignored){}
        return null;
    }
    private void removeMember(String id,UUID uuid) {
        List<String> ids=memberIds(id);ids.remove(uuid.toString());data.set("clans."+id+".members",ids);
        List<String> officers=data.getStringList("clans."+id+".officers");officers.remove(uuid.toString());data.set("clans."+id+".officers",officers);
        data.set("players."+uuid,null);save();
    }
    private boolean leaderOrOfficer(String id,UUID uuid){return isLeader(id,uuid)||data.getStringList("clans."+id+".officers").contains(uuid.toString());}
    private boolean isLeader(String id,UUID uuid){return uuid.toString().equals(data.getString("clans."+id+".leader",""));}
    private String clan(UUID uuid){return data.getString("players."+uuid);}
    private String requireClan(Player p){String id=clan(p.getUniqueId());if(id==null)msg(p,"&cVocê não pertence a um clã.");return id;}
    private String name(String id){return data.getString("clans."+id+".name",id);}
    private List<String> memberIds(String id){return new ArrayList<>(data.getStringList("clans."+id+".members"));}
    private void broadcast(String id,String message){for(String raw:memberIds(id))try{Player p=Bukkit.getPlayer(UUID.fromString(raw));if(p!=null)msg(p,message);}catch(IllegalArgumentException ignored){}}
    private void msg(Player p,String text){p.sendMessage(ChatColor.translateAlternateColorCodes('&',"&8[&5The World SMP&8] &r"+text));}
    private void help(Player p){msg(p,"&d/clan criar <nome> &7| &d/clan convidar <jogador> &7| &d/clan aceitar");msg(p,"&d/clan info [clã] &7| &d/clan lista &7| &d/clan chat <mensagem>");msg(p,"&d/clan promover <jogador> &7| &d/clan expulsar <jogador> &7| &d/clan sair &7| &d/clan lider <jogador> &7| &d/clan dissolver");}

    /** Abreviação fixa de três caracteres para a TAG do clã. */
    private String makeAbbreviation(String name) {
        String clean=name.replaceAll("[^A-Za-z0-9]","").toUpperCase(Locale.ROOT);
        return clean.length()>=3?clean.substring(0,3):String.format("%-3s",clean).replace(' ','X');
    }
    private String abbreviation(String id, boolean ignored) {
        return data.getString("clans."+id+".abbreviation",makeAbbreviation(name(id)));
    }
    private String abbreviation(String id) { return abbreviation(id,true); }

    /** Cargo individual exibido antes da TAG do clã no nomeplate. */
    public String getRoleSuffix(Player player) {
        String id=clan(player.getUniqueId());
        if(id==null) return "";
        String role=isLeader(id,player.getUniqueId())?"&6[LÍDER]"
            :isOfficer(id,player.getUniqueId())?"&b[OFICIAL]":"&7[Membro]";
        return color(" "+role);
    }

    /** Sufixo exibido depois do nome do jogador, conforme o formato pedido. */
    public String getTagSuffix(Player player) {
        String id=clan(player.getUniqueId());
        return id==null?"":ChatColor.DARK_PURPLE+" ["+ChatColor.LIGHT_PURPLE+abbreviation(id)+ChatColor.DARK_PURPLE+"]";
    }

    public void openMenu(Player p) {
        Inventory inv=Bukkit.createInventory(null,27,MENU_TITLE);
        String id=clan(p.getUniqueId());
        inv.setItem(10,menuItem(id==null?Material.NAME_TAG:Material.WRITABLE_BOOK,
            id==null?"&aCriar um clã":"&dInformações do clã",
            id==null?"&7Use /clan criar <nome>":"&7Nome: &f"+name(id)+"\n&7Sigla: &d"+abbreviation(id)+"\n&7Membros: &f"+memberIds(id).size()+"/"+MAX_MEMBERS,
            "info"));
        inv.setItem(12,menuItem(Material.PLAYER_HEAD,"&bMembros","&7Ver os integrantes do seu clã","members"));
        inv.setItem(14,menuItem(Material.WRITABLE_BOOK,"&eConvites","&7Aceitar ou recusar convite pendente","invites"));
        inv.setItem(16,menuItem(Material.FEATHER,"&aConvidar jogador","&7Use /clan convidar <jogador>","invite"));
        inv.setItem(22,menuItem(Material.BARRIER,"&cSair do clã","&7O líder precisa transferir a liderança antes","leave"));
        if(id!=null&&isLeader(id,p.getUniqueId())) inv.setItem(24,menuItem(Material.COMPARATOR,"&6Configurações","&7Regras e permissões do clã","config"));
        inv.setItem(26,menuItem(Material.BOOK,"&dAjuda","&7Ver comandos e administração","help"));
        p.openInventory(inv);
    }

    private ItemStack menuItem(Material type,String title,String lore,String action) {
        ItemStack item=new ItemStack(type);
        ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(color(title));
        List<String> lines=new ArrayList<>();
        for(String line:lore.split("\\n")) lines.add(color(line));
        lines.add(MENU_MARK); lines.add(ChatColor.BLACK+action);
        meta.setLore(lines); item.setItemMeta(meta); return item;
    }

    @EventHandler
    public void onClanMenuClick(InventoryClickEvent event) {
        String viewTitle=event.getView().getTitle();
        boolean mainMenu=MENU_TITLE.equals(viewTitle);
        boolean settingsMenu=SETTINGS_TITLE.equals(viewTitle);
        boolean roleMenu=viewTitle.startsWith(ROLE_TITLE+" - ");
        if(!mainMenu&&!settingsMenu&&!roleMenu) return;
        event.setCancelled(true);
        if(!(event.getWhoClicked() instanceof Player p)) return;
        ItemStack item=event.getCurrentItem();
        if(item==null||!item.hasItemMeta()||item.getItemMeta().getLore()==null) return;
        List<String> lore=item.getItemMeta().getLore();
        if(!lore.contains(MENU_MARK)) return;
        String action=ChatColor.stripColor(lore.get(lore.size()-1));
        if(settingsMenu) {
            String id=clan(p.getUniqueId());
            if(id==null||!isLeader(id,p.getUniqueId())) { p.closeInventory(); msg(p,"&cSomente o dono do clã pode acessar as configurações."); return; }
            if(action.equals("toggle_friendly")) {
                boolean next=!data.getBoolean("clans."+id+".settings.fire-friendly",false);
                data.set("clans."+id+".settings.fire-friendly",next); save(); openSettings(p);
            } else if(action.equals("member")||action.equals("officer")) openRoleSettings(p,action);
            else if(action.equals("back")) openMenu(p);
            return;
        }
        if(roleMenu) {
            String id=clan(p.getUniqueId());
            if(id==null||!isLeader(id,p.getUniqueId())) { p.closeInventory(); msg(p,"&cSomente o dono do clã pode alterar permissões."); return; }
            if(action.startsWith("perm:")) {
                String[] parts=action.split(":");
                if(parts.length==3) {
                    String path="clans."+id+".permissions."+parts[1]+"."+parts[2];
                    data.set(path,!data.getBoolean(path,!parts[2].equals("invite")));
                    save(); openRoleSettings(p,parts[1]);
                }
            } else if(action.equals("back_settings")) openSettings(p);
            return;
        }
        switch(action) {
            case "info" -> {
                String id=clan(p.getUniqueId());
                if(id==null) msg(p,"&ePara criar seu clã: &f/clan criar <nome>");
                else info(p,id);
            }
            case "members" -> membersInfo(p);
            case "invites" -> {
                Invite in=invites.get(p.getUniqueId());
                if(in==null||in.expires()<System.currentTimeMillis()) msg(p,"&cVocê não tem convite pendente.");
                else msg(p,"&eConvite de &d"+name(in.clan())+"&e. Use &f/clan aceitar &eou &f/clan recusar&e.");
            }
            case "invite" -> msg(p,"&eUse &f/clan convidar <jogador>&e para enviar um convite.");
            case "leave" -> leave(p);
            case "help" -> help(p);
            case "config" -> openSettings(p);
        }
        if(p.getOpenInventory().getTopInventory().getHolder()==null) {
            // Mantém o menu aberto para facilitar a navegação.
        }
    }


    public boolean isSameClan(UUID first, UUID second) {
        String a=clan(first), b=clan(second);
        return a!=null && a.equals(b);
    }
    public boolean canClanDamage(Player attacker, Player victim) {
        if(attacker==null||victim==null||!isSameClan(attacker.getUniqueId(),victim.getUniqueId())) return true;
        return data.getBoolean("clans."+clan(attacker.getUniqueId())+".settings.fire-friendly",false);
    }
    public boolean canBuildInClanClaim(Player player, UUID claimOwner) {
        if(player==null||claimOwner==null||!isSameClan(player.getUniqueId(),claimOwner)) return true;
        String id=clan(player.getUniqueId());
        if(isLeader(id,player.getUniqueId())) return true;
        String role=isOfficer(id,player.getUniqueId())?"officer":"member";
        return data.getBoolean("clans."+id+".permissions."+role+".build",true);
    }
    public boolean canUseInClanClaim(Player player, UUID claimOwner, String permission) {
        if(player==null||claimOwner==null||!isSameClan(player.getUniqueId(),claimOwner)) return true;
        String id=clan(player.getUniqueId());
        if(isLeader(id,player.getUniqueId())) return true;
        String role=isOfficer(id,player.getUniqueId())?"officer":"member";
        return data.getBoolean("clans."+id+".permissions."+role+"."+permission,true);
    }
    private boolean isOfficer(String id,UUID uuid) {
        return data.getStringList("clans."+id+".officers").contains(uuid.toString());
    }
    private boolean canUseClanRole(Player player,String permission) {
        String id=clan(player.getUniqueId());
        if(id==null)return false;
        if(isLeader(id,player.getUniqueId()))return true;
        String role=isOfficer(id,player.getUniqueId())?"officer":"member";
        return data.getBoolean("clans."+id+".permissions."+role+"."+permission,role.equals("officer"));
    }
    private void openSettings(Player p) {
        String id=clan(p.getUniqueId());
        if(id==null||!isLeader(id,p.getUniqueId())) { msg(p,"&cSomente o dono do clã pode acessar as configurações."); return; }
        Inventory inv=Bukkit.createInventory(null,27,SETTINGS_TITLE);
        boolean friendly=data.getBoolean("clans."+id+".settings.fire-friendly",false);
        inv.setItem(11,menuItem(Material.IRON_SWORD,"&cFogo amigo: "+(friendly?"&aATIVADO":"&cDESATIVADO"),"&7Permite dano entre membros do clã","toggle_friendly"));
        inv.setItem(13,menuItem(Material.SHIELD,"&bPermissões dos membros","&7Configurar o cargo Membro","member"));
        inv.setItem(15,menuItem(Material.DIAMOND_CHESTPLATE,"&dPermissões dos oficiais","&7Configurar o cargo Oficial","officer"));
        inv.setItem(22,menuItem(Material.ARROW,"&eVoltar ao menu do clã","&7Retornar","back"));
        p.openInventory(inv);
    }
    private void openRoleSettings(Player p,String role) {
        String id=clan(p.getUniqueId());
        if(id==null||!isLeader(id,p.getUniqueId())) { msg(p,"&cSomente o dono do clã pode alterar permissões."); return; }
        String path="clans."+id+".permissions."+role;
        Inventory inv=Bukkit.createInventory(null,27,ROLE_TITLE+" - "+role);
        String[] keys={"build","containers","doors","interact","invite"};
        Material[] icons={Material.IRON_PICKAXE,Material.CHEST,Material.OAK_DOOR,Material.LEVER,Material.NAME_TAG};
        String[] labels={"Quebrar e colocar blocos","Usar baús e armazenamento","Usar portas e mecanismos","Interagir com objetos","Convidar jogadores"};
        for(int i=0;i<keys.length;i++) {
            boolean enabled=data.getBoolean(path+"."+keys[i],!keys[i].equals("invite")||role.equals("officer"));
            inv.setItem(10+i,menuItem(icons[i],(enabled?"&a✔ ":"&c✘ ")+labels[i],"&7Clique para alterar","perm:"+role+":"+keys[i]));
        }
        inv.setItem(22,menuItem(Material.ARROW,"&eVoltar","&7Configurações","back_settings"));
        p.openInventory(inv);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockFriendlyFire(EntityDamageByEntityEvent event) {
        if(!(event.getEntity() instanceof Player victim)) return;
        Entity source=event.getDamager();
        Player attacker=source instanceof Player pl?pl
            :source instanceof Projectile projectile && projectile.getShooter() instanceof Player pl?pl:null;
        if(attacker!=null&&!canClanDamage(attacker,victim)) {
            event.setCancelled(true);
            attacker.sendActionBar(color("&cFogo amigo do clã está desativado."));
        }
    }

    private String color(String value){return ChatColor.translateAlternateColorCodes('&',value==null?"":value);}
    private void save(){try{data.save(file);}catch(java.io.IOException ex){Bukkit.getLogger().severe("Não foi possível salvar clans.yml: "+ex.getMessage());}}
}
