package br.com.ciriland.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.ChatColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

public final class CombatManager implements Listener {
    private static final long QUIET_CHECK_MS = 5_000L;
    private static final long COMBAT_COOLDOWN_MS = 15_000L;
    private static final double DISENGAGE_DISTANCE_SQUARED = 48.0 * 48.0;

    private static final class Fight {
        private long lastHitAt;
        private long countdownStartedAt;
        private Fight(long now) { lastHitAt = now; }
    }

    private final CirilandCore plugin;
    private final Map<UUID, Map<UUID, Fight>> fights = new HashMap<>();
    private final Set<UUID> combatLogout = new HashSet<>();
    private final Map<UUID, BossBar> combatBars = new HashMap<>();
    private final BukkitTask ticker;

    public CombatManager(CirilandCore plugin) {
        this.plugin = plugin;
        // A verificação de silêncio e distância acontece a cada 5 segundos.
        this.ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 100L);
    }

    public boolean isInCombat(Player player) {
        return player!=null && !bypass(player) && isCombatTagged(player);
    }

    /** Estado real do vínculo PvP, inclusive para jogadores com bypass administrativo. */
    public boolean isCombatTagged(Player player) {
        if(player==null)return false;
        Map<UUID,Fight> opponents=fights.get(player.getUniqueId());
        return opponents!=null&&!opponents.isEmpty();
    }

    public int remainingSeconds(Player player) {
        if(player==null)return 0;
        Map<UUID,Fight> opponents=fights.get(player.getUniqueId());
        if(opponents==null||opponents.isEmpty())return 0;
        long now=System.currentTimeMillis(),maximum=0;
        for(Fight fight:opponents.values()){
            long start=fight.countdownStartedAt==0L?fight.lastHitAt+QUIET_CHECK_MS:fight.countdownStartedAt;
            long left=Math.max(0L,start+COMBAT_COOLDOWN_MS-now);
            maximum=Math.max(maximum,(left+999L)/1000L);
        }
        return (int)maximum;
    }

    public String combatNames(Player player) {
        if(player==null)return "";
        Map<UUID,Fight> opponents=fights.get(player.getUniqueId());
        if(opponents==null||opponents.isEmpty())return "";
        List<String> names=new ArrayList<>();
        for(UUID id:opponents.keySet()){
            Player opponent=Bukkit.getPlayer(id);
            if(opponent!=null&&opponent.isOnline())names.add(opponent.getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        if(names.isEmpty())return "";
        String joined=String.join(", ",names);
        return joined.length()>48?joined.substring(0,45)+"...":joined;
    }

    private boolean bypass(Player player) {
        return player.hasPermission("ciriland.combat.bypass");
    }

    private String prefix() {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r"));
    }

    private void clearAllPotionEffects(Player player) {
        if (player == null || !player.isOnline()) return;
        for (org.bukkit.potion.PotionEffect effect : new ArrayList<>(player.getActivePotionEffects()))
            player.removePotionEffect(effect.getType());
    }

    private void startCombatEffects(Player player) {
        if(player==null||!player.isOnline())return;
        ProgressionManager progression=plugin.getProgressionManager();
        if(progression!=null)progression.onCombatStarted(player);
        PetManager pets=plugin.getPetManager();
        if(pets!=null)pets.onCombatStarted(player);
    }

    private void endCombatEffects(Player player) {
        if(player==null||!player.isOnline())return;
        ProgressionManager progression=plugin.getProgressionManager();
        if(progression!=null)progression.onCombatEnded(player);
        PetManager pets=plugin.getPetManager();
        if(pets!=null)pets.onCombatEnded(player);
    }

    private void tagPair(Player first,Player second) {
        if(first==null||second==null||first.equals(second))return;
        // /effect clear para os dois lados: nenhum buff de pet ou poção permanece no PvP.
        clearAllPotionEffects(first);
        clearAllPotionEffects(second);
        long now=System.currentTimeMillis();
        UUID a=first.getUniqueId(),b=second.getUniqueId();
        Map<UUID,Fight> firstMap=fights.computeIfAbsent(a,k->new HashMap<>());
        Map<UUID,Fight> secondMap=fights.computeIfAbsent(b,k->new HashMap<>());
        Fight fight=firstMap.get(b);
        if(fight==null){
            fight=new Fight(now);
            boolean firstWasEmpty=firstMap.isEmpty(),secondWasEmpty=secondMap.isEmpty();
            firstMap.put(b,fight);
            secondMap.put(a,fight);
            if(firstWasEmpty)startCombatEffects(first);
            if(secondWasEmpty)startCombatEffects(second);
            if(!bypass(first))first.sendMessage(prefix()+ChatColor.RED+"Você entrou em combate com "+ChatColor.YELLOW+second.getName()+ChatColor.RED+".");
            if(!bypass(second))second.sendMessage(prefix()+ChatColor.RED+"Você entrou em combate com "+ChatColor.YELLOW+first.getName()+ChatColor.RED+".");
        }else{
            fight.lastHitAt=now;
            fight.countdownStartedAt=0L;
        }
    }

    private void removePair(UUID a,UUID b,String reason) {
        Map<UUID,Fight> ma=fights.get(a),mb=fights.get(b);
        boolean removedA=ma!=null&&ma.remove(b)!=null;
        boolean removedB=mb!=null&&mb.remove(a)!=null;
        if(ma!=null&&ma.isEmpty()){fights.remove(a);endCombatEffects(Bukkit.getPlayer(a));}
        if(mb!=null&&mb.isEmpty()){fights.remove(b);endCombatEffects(Bukkit.getPlayer(b));}
        Player pa=Bukkit.getPlayer(a),pb=Bukkit.getPlayer(b);
        if(reason!=null&&!reason.isBlank()){
            if(removedA&&pa!=null)pa.sendMessage(prefix()+ChatColor.GREEN+reason);
            if(removedB&&pb!=null)pb.sendMessage(prefix()+ChatColor.GREEN+reason);
        }
    }

    private void clearPlayerFights(UUID id,String reason) {
        Map<UUID,Fight> linked=fights.get(id);
        if(linked==null)return;
        for(UUID other:new ArrayList<>(linked.keySet()))removePair(id,other,reason);
        fights.remove(id);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onPlayerFight(EntityDamageByEntityEvent event) {
        if(!(event.getEntity() instanceof Player victim))return;
        Entity source=event.getDamager();
        Player attacker=source instanceof Player player?player
            :source instanceof Projectile projectile&&projectile.getShooter() instanceof Player player?player:null;
        if(attacker==null||attacker.equals(victim)||!attacker.getWorld().equals(victim.getWorld()))return;
        tagPair(attacker,victim);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockCombatTeleport(PlayerTeleportEvent event) {
        Player player=event.getPlayer();
        if(!isInCombat(player))return;
        event.setCancelled(true);
        player.sendMessage(prefix()+ChatColor.RED+"Teleporte bloqueado: você está em combate por mais "+remainingSeconds(player)+"s.");
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockCombatCommands(PlayerCommandPreprocessEvent event) {
        Player player=event.getPlayer();
        if(!isInCombat(player))return;
        String message=event.getMessage().toLowerCase(Locale.ROOT).trim();
        String root=message.startsWith("/")?message.substring(1).split("\\s+",2)[0]:message;
        int namespace=root.indexOf(':');if(namespace>=0)root=root.substring(namespace+1);
        Set<String> blocked=Set.of("rtp","spawn","netherlobby","endlobby","tpa","tpahere",
            "tpaccept","tpdeny","tp","teleport","home","homes","warp","back",
            "terreno","terrenos","sethome","delhome");
        if(!blocked.contains(root))return;
        event.setCancelled(true);
        player.sendMessage(prefix()+ChatColor.RED+"Comando bloqueado durante o combate. Aguarde "+remainingSeconds(player)+"s sem receber golpes.");
    }

    private void tick() {
        long now=System.currentTimeMillis();
        Set<String> processed=new HashSet<>();
        for(Map.Entry<UUID,Map<UUID,Fight>> entry:new ArrayList<>(fights.entrySet())){
            UUID a=entry.getKey();
            for(Map.Entry<UUID,Fight> opponentEntry:new ArrayList<>(entry.getValue().entrySet())){
                UUID b=opponentEntry.getKey();
                String pairKey=a.toString().compareTo(b.toString())<0?a+":"+b:b+":"+a;
                if(!processed.add(pairKey))continue;
                Fight fight=opponentEntry.getValue();
                Player pa=Bukkit.getPlayer(a),pb=Bukkit.getPlayer(b);
                if(pa==null||pb==null||!pa.isOnline()||!pb.isOnline()){
                    removePair(a,b,"Combate encerrado: um participante saiu.");
                    continue;
                }
                if(pa.getWorld()!=pb.getWorld()||pa.getLocation().distanceSquared(pb.getLocation())>DISENGAGE_DISTANCE_SQUARED){
                    removePair(a,b,"Combate encerrado: vocês se afastaram.");
                    continue;
                }
                if(now-fight.lastHitAt<QUIET_CHECK_MS){
                    fight.countdownStartedAt=0L;
                    continue;
                }
                if(fight.countdownStartedAt==0L){
                    fight.countdownStartedAt=now;
                    pa.sendMessage(prefix()+ChatColor.YELLOW+"Sem golpes por 5 segundos: sua contagem de saída do combate começou (15s).");
                    pb.sendMessage(prefix()+ChatColor.YELLOW+"Sem golpes por 5 segundos: sua contagem de saída do combate começou (15s).");
                }else if(now-fight.countdownStartedAt>=COMBAT_COOLDOWN_MS){
                    removePair(a,b,"Combate encerrado. Seus efeitos e comandos foram liberados.");
                }
            }
        }
        for(Player player:Bukkit.getOnlinePlayers()){
            if(!isCombatTagged(player)){
                BossBar old=combatBars.remove(player.getUniqueId());
                if(old!=null)old.removeAll();
                continue;
            }
            String names=combatNames(player);
            BossBar bar=combatBars.computeIfAbsent(player.getUniqueId(),id->{
                BossBar created=Bukkit.createBossBar("",BarColor.RED,BarStyle.SOLID);
                created.addPlayer(player);created.setVisible(true);return created;
            });
            int seconds=remainingSeconds(player);
            bar.setTitle(ChatColor.RED+"⚔ PVP "+ChatColor.GRAY+"• "+ChatColor.YELLOW+names
                +ChatColor.DARK_GRAY+"  |  "+ChatColor.RED+seconds+"s");
            bar.setProgress(Math.max(0.0,Math.min(1.0,seconds/(double)COMBAT_COOLDOWN_MS*1000.0)));
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onCombatLogout(PlayerQuitEvent event) {
        Player player=event.getPlayer();UUID id=player.getUniqueId();
        if(!isInCombat(player)||bypass(player)){clearPlayerFights(id,"Combate encerrado: um participante saiu.");return;}
        combatLogout.add(id);
        for(org.bukkit.inventory.ItemStack stack:player.getInventory().getStorageContents())dropLogoutStack(player,stack);
        for(org.bukkit.inventory.ItemStack stack:player.getInventory().getArmorContents())dropLogoutStack(player,stack);
        dropLogoutStack(player,player.getInventory().getItemInOffHand());
        player.getInventory().clear();
        player.getInventory().setArmorContents(new org.bukkit.inventory.ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        if(player.getHealth()>0.0)player.setHealth(0.0);
        clearPlayerFights(id,"Combate encerrado: um participante saiu.");
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player dead=event.getEntity();
        clearPlayerFights(dead.getUniqueId(),dead.getName()+" foi derrotado. O vínculo de combate foi encerrado.");
    }

    private void dropLogoutStack(Player player,org.bukkit.inventory.ItemStack stack) {
        if(stack!=null&&!stack.getType().isAir())player.getWorld().dropItemNaturally(player.getLocation(),stack.clone());
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void forceCombatDrops(PlayerDeathEvent event) {
        UUID id=event.getEntity().getUniqueId();
        if(!combatLogout.remove(id))return;
        event.setKeepInventory(false);event.getItemsToKeep().clear();event.setKeepLevel(false);
        event.setDroppedExp(Math.max(event.getDroppedExp(),0));event.setDeathMessage(null);
    }

    public void shutdown() {
        ticker.cancel();
        for(UUID id:new ArrayList<>(fights.keySet()))clearPlayerFights(id,"");
        combatLogout.clear();
        combatBars.values().forEach(BossBar::removeAll);
        combatBars.clear();
    }
}
