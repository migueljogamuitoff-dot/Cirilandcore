package br.com.ciriland.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class TpaManager implements Listener {
    private static final String MENU = color("&8✦ &5THE WORLD SMP &8- &dTeleportar para jogador");
    private static final String TAG = color("&0TWS_TPA_PLAYER:");
    private static final long REQUEST_MILLIS = 60_000L;
    private static final int COUNTDOWN_SECONDS = 5;

    private record Request(UUID requester, long expiresAt) {}
    private static final class Countdown {
        final UUID player;
        final UUID target;
        final org.bukkit.Location origin;
        final long endsAt;
        final BossBar bar;
        Countdown(Player player, Player target, long endsAt, BossBar bar) {
            this.player=player.getUniqueId(); this.target=target.getUniqueId();
            this.origin=player.getLocation().clone(); this.endsAt=endsAt; this.bar=bar;
        }
    }

    private final CirilandCore plugin;
    private final Map<UUID, Request> incoming = new HashMap<>();
    private final Map<UUID, Countdown> countdowns = new HashMap<>();
    private final Map<UUID, BossBar> genericBars = new HashMap<>();

    public TpaManager(CirilandCore plugin) {
        this.plugin=plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 2L);
    }

    public boolean command(Player player, String label, String[] args) {
        switch (label.toLowerCase(java.util.Locale.ROOT)) {
            case "tpa" -> openMenu(player);
            case "tpaccept" -> accept(player);
            case "tpdeny" -> deny(player);
            case "tpacancel" -> cancelRequest(player);
            default -> openMenu(player);
        }
        return true;
    }

    private void openMenu(Player player) {
        Inventory inv=Bukkit.createInventory(null,54,MENU);
        int slot=0;
        for(Player target:Bukkit.getOnlinePlayers()) {
            if(target.equals(player)||slot>=45) continue;
            ItemStack head=new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta=(SkullMeta)head.getItemMeta();
            meta.setOwningPlayer(target);
            meta.setDisplayName(color("&d&l"+target.getName()));
            meta.setLore(java.util.List.of(color("&7Clique para solicitar teleporte"),
                color("&aSolicitar /tpa"), TAG+target.getUniqueId()));
            head.setItemMeta(meta);
            inv.setItem(slot++,head);
        }
        if(slot==0) inv.setItem(22,icon(Material.BARRIER,"&cNenhum jogador online","&7Não há ninguém para teleportar."));
        inv.setItem(49,icon(Material.ARROW,"&eAtualizar lista","&7Feche e use /tpa novamente."));
        player.openInventory(inv);
    }

    @EventHandler
    public void menuClick(InventoryClickEvent event) {
        if(!MENU.equals(event.getView().getTitle())) return;
        event.setCancelled(true);
        if(!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack item=event.getCurrentItem();
        if(item==null||!item.hasItemMeta()||item.getItemMeta().getLore()==null) return;
        String raw=item.getItemMeta().getLore().stream().map(ChatColor::stripColor)
            .filter(line->line.startsWith("TWS_TPA_PLAYER:")).findFirst().orElse(null);
        if(raw==null) return;
        UUID id;
        try{id=UUID.fromString(raw.substring("TWS_TPA_PLAYER:".length()));}
        catch(IllegalArgumentException ex){return;}
        Player target=Bukkit.getPlayer(id);
        if(target==null||!target.isOnline()){player.sendMessage(msg("&cEsse jogador não está mais online."));openMenu(player);return;}
        if(target.equals(player))return;
        player.closeInventory();
        request(player,target);
    }

    @EventHandler
    public void menuDrag(InventoryDragEvent event) {
        if(MENU.equals(event.getView().getTitle())) event.setCancelled(true);
    }

    private void request(Player requester,Player target) {
        if(inCombat(requester)||inCombat(target)){requester.sendMessage(msg("&cNão é possível solicitar TPA durante combate."));return;}
        incoming.put(target.getUniqueId(),new Request(requester.getUniqueId(),System.currentTimeMillis()+REQUEST_MILLIS));
        requester.sendMessage(msg("&aSolicitação enviada para &f"+target.getName()+"&a."));
        target.sendMessage(msg("&d&lPEDIDO DE TPA"));
        target.sendMessage(color("&f"+requester.getName()+" &7quer teleportar até você."));
        target.sendMessage(color("&a/tpaccept &7aceitar  &c/tpdeny &7recusar"));
    }

    private void accept(Player target) {
        Request request=incoming.remove(target.getUniqueId());
        if(request==null||request.expiresAt()<System.currentTimeMillis()){
            target.sendMessage(msg("&cVocê não tem pedidos de TPA pendentes."));return;
        }
        Player requester=Bukkit.getPlayer(request.requester());
        if(requester==null||!requester.isOnline()){
            target.sendMessage(msg("&cO jogador saiu do servidor."));return;
        }
        if(inCombat(target)||inCombat(requester)){
            target.sendMessage(msg("&cTPA bloqueado durante combate."));return;
        }
        startCountdown(requester,target,COUNTDOWN_SECONDS,()->{
            if(!requester.isOnline()||!target.isOnline())return;
            if(inCombat(requester)||inCombat(target))return;
            requester.teleportAsync(target.getLocation()).thenAccept(ok->{
                if(ok){requester.sendMessage(msg("&aTeleporte concluído."));target.sendMessage(msg("&a"+requester.getName()+" chegou até você."));}
            });
        });
        target.sendMessage(msg("&aVocê aceitou o pedido de &f"+requester.getName()+"&a."));
    }

    private void deny(Player target) {
        Request request=incoming.remove(target.getUniqueId());
        if(request==null){target.sendMessage(msg("&cVocê não tem pedidos pendentes."));return;}
        Player requester=Bukkit.getPlayer(request.requester());
        target.sendMessage(msg("&ePedido recusado."));
        if(requester!=null)requester.sendMessage(msg("&c"+target.getName()+" recusou seu pedido de TPA."));
    }

    private void cancelRequest(Player player) {
        boolean removed=incoming.entrySet().removeIf(e->e.getValue().requester().equals(player.getUniqueId()));
        cancelCountdown(player.getUniqueId(),"&cTeleporte cancelado.");
        player.sendMessage(msg(removed?"&ePedidos de TPA cancelados.":"&eNenhum pedido seu estava pendente."));
    }

    public void startCountdown(Player player,String title,int seconds,Runnable completion) {
        if(player==null||!player.isOnline()||inCombat(player))return;
        startCountdown(player,null,seconds,completion,title);
    }

    private void startCountdown(Player player,Player target,int seconds,Runnable completion) {
        startCountdown(player,target,seconds,completion,"&dTeleportando");
    }

    private void startCountdown(Player player,Player target,int seconds,Runnable completion,String title) {
        cancelCountdown(player.getUniqueId(),null);
        BossBar bar=Bukkit.createBossBar(color(title+" &7em &f"+seconds+"s"),BarColor.PURPLE,BarStyle.SOLID);
        bar.setProgress(1.0);bar.addPlayer(player);bar.setVisible(true);
        Countdown countdown=new Countdown(player,target,System.currentTimeMillis()+seconds*1000L,bar);
        countdowns.put(player.getUniqueId(),countdown);
        // Completion stored in the callback map, keyed to the same player.
        completions.put(player.getUniqueId(),completion);
    }

    private final Map<UUID,Runnable> completions=new HashMap<>();

    private void tick() {
        long now=System.currentTimeMillis();
        incoming.entrySet().removeIf(e->e.getValue().expiresAt()<now);
        for(var entry:new HashMap<>(countdowns).entrySet()) {
            UUID id=entry.getKey(); Countdown c=entry.getValue(); Player player=Bukkit.getPlayer(id);
            if(player==null||!player.isOnline()||inCombat(player)
                ||player.getWorld()!=c.origin.getWorld()
                ||player.getLocation().distanceSquared(c.origin)>0.16) {
                cancelCountdown(id,"&cTeleporte cancelado: você se moveu ou entrou em combate.");continue;
            }
            if(c.target!=null&&Bukkit.getPlayer(c.target)==null) {
                cancelCountdown(id,"&cTeleporte cancelado: o destino saiu.");continue;
            }
            long left=Math.max(0,c.endsAt-now);
            c.bar.setProgress(Math.max(0.0,Math.min(1.0,left/Math.max(1.0,(double)COUNTDOWN_SECONDS*1000L))));
            c.bar.setTitle(color("&dTeleportando &7• &f"+((left+999)/1000)+"s"));
            if(left<=0) {
                Runnable done=completions.remove(id);
                countdowns.remove(id);c.bar.removeAll();
                if(done!=null)done.run();
            }
        }
    }

    private void cancelCountdown(UUID id,String message) {
        Countdown c=countdowns.remove(id);
        completions.remove(id);
        if(c!=null){c.bar.removeAll();Player p=Bukkit.getPlayer(id);if(p!=null&&message!=null)p.sendMessage(msg(message));}
    }

    private boolean inCombat(Player player) {
        return plugin.getCombatManager()!=null&&plugin.getCombatManager().isInCombat(player);
    }

    @EventHandler
    public void cancelOnMove(PlayerMoveEvent event) {
        if(event.getTo()==null)return;
        if(event.getFrom().getX()==event.getTo().getX()&&event.getFrom().getY()==event.getTo().getY()
            &&event.getFrom().getZ()==event.getTo().getZ())return;
        if(countdowns.containsKey(event.getPlayer().getUniqueId()))
            cancelCountdown(event.getPlayer().getUniqueId(),"&cTeleporte cancelado porque você se moveu.");
    }

    @EventHandler
    public void cancelOnDamage(EntityDamageEvent event) {
        if(event.getEntity() instanceof Player player&&countdowns.containsKey(player.getUniqueId()))
            cancelCountdown(player.getUniqueId(),"&cTeleporte cancelado porque você recebeu dano.");
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        UUID id=event.getPlayer().getUniqueId();
        incoming.remove(id);cancelRequest(event.getPlayer());cancelCountdown(id,null);
    }

    public void shutdown() {
        for(UUID id:new java.util.ArrayList<>(countdowns.keySet()))cancelCountdown(id,null);
        genericBars.values().forEach(BossBar::removeAll);genericBars.clear();
    }

    private ItemStack icon(Material material,String name,String lore) {
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(color(name));meta.setLore(java.util.List.of(color(lore)));item.setItemMeta(meta);return item;
    }
    private String msg(String text){return color(plugin.getConfig().getString("messages.prefix","&8[&5The World SMP&8] &r")+text);}
    private static String color(String text){return ChatColor.translateAlternateColorCodes('&',text==null?"":text);}
}
