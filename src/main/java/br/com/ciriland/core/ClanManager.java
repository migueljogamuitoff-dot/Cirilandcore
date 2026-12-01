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
import org.bukkit.configuration.file.YamlConfiguration;

/** Clãs persistentes do The World SMP. */
public final class ClanManager {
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
        if (args.length == 0) { help(p); return true; }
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
            default -> help(p);
        }
        return true;
    }

    private void create(Player p,String[] a) {
        if (clan(p.getUniqueId())!=null) { msg(p,"&cVocê já pertence a um clã."); return; }
        if (a.length<2 || !a[1].matches("[A-Za-z0-9_]{3,16}")) { msg(p,"&eUse /clan criar <nome> (3–16 letras, números ou _)."); return; }
        String id=a[1].toLowerCase(Locale.ROOT);
        if (data.contains("clans."+id)) { msg(p,"&cEsse nome já está em uso."); return; }
        data.set("clans."+id+".name",a[1]);
        data.set("clans."+id+".leader",p.getUniqueId().toString());
        data.set("clans."+id+".members",List.of(p.getUniqueId().toString()));
        data.set("clans."+id+".officers",new ArrayList<String>());
        data.set("players."+p.getUniqueId(),id); save();
        msg(p,"&aClã &e"+a[1]+" &acriado! Você é o líder.");
    }

    private void invite(Player p,String[] a) {
        String id=requireClan(p); if(id==null)return;
        if(!leaderOrOfficer(id,p.getUniqueId())){msg(p,"&cSomente líder ou oficial pode convidar.");return;}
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
        msg(p,"&d&l"+name(id)+" &7- &f"+memberIds(id).size()+"/"+MAX_MEMBERS+" membros");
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
    private void save(){try{data.save(file);}catch(java.io.IOException ex){Bukkit.getLogger().severe("Não foi possível salvar clans.yml: "+ex.getMessage());}}
}
