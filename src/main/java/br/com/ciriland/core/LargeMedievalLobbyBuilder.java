package br.com.ciriland.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import java.util.ArrayList;
import java.util.List;

/** Expansão do lobby principal para um hub medieval de 500x500. */
final class LargeMedievalLobbyBuilder implements Listener {
    private final CirilandCore plugin;
    private final NamespacedKey npcKey;
    private final NamespacedKey tagKey;

    LargeMedievalLobbyBuilder(CirilandCore plugin) {
        this.plugin = plugin;
        npcKey = new NamespacedKey(plugin, "medieval_lobby_command");
        tagKey = new NamespacedKey(plugin, "medieval_lobby_hologram");
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void build(World world) {
        // O terreno é construído em pequenos lotes por tick para não congelar o servidor.
        List<int[]> chunks = new ArrayList<>();
        for (int cx = -16; cx < 16; cx++) {
            for (int cz = -16; cz < 16; cz++) chunks.add(new int[]{cx, cz});
        }
        final int[] cursor = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int processed = 0;
            while (cursor[0] < chunks.size() && processed++ < 4) {
                int[] c = chunks.get(cursor[0]++);
                int minX = c[0] * 16, minZ = c[1] * 16;
                for (int x = minX; x < minX + 16; x++) {
                    for (int z = minZ; z < minZ + 16; z++) {
                        world.getBlockAt(x, 62, z).setType(Material.GRASS_BLOCK, false);
                        for (int y = 63; y <= 78; y++) world.getBlockAt(x, y, z).setType(Material.AIR, false);
                    }
                }
            }
            if (cursor[0] >= chunks.size()) {
                task.cancel();
                buildStructures(world);
                plugin.getLogger().info("Terreno Large Medieval Hub 500x500 concluído em " + world.getName());
            }
        }, 1L, 1L);
    }

    private void buildStructures(World w) {
        // Muralha perimetral e quatro portões monumentais.
        for (int i = -250; i <= 250; i++) {
            pillar(w, i, 63, -250, 9, Material.STONE_BRICKS, Material.DEEPSLATE_TILES);
            pillar(w, i, 63, 250, 9, Material.STONE_BRICKS, Material.DEEPSLATE_TILES);
            pillar(w, -250, 63, i, 9, Material.STONE_BRICKS, Material.DEEPSLATE_TILES);
            pillar(w, 250, 63, i, 9, Material.STONE_BRICKS, Material.DEEPSLATE_TILES);
            if (i % 8 == 0) {
                w.getBlockAt(i, 73, -250).setType(Material.LANTERN, false);
                w.getBlockAt(i, 73, 250).setType(Material.LANTERN, false);
                w.getBlockAt(-250, 73, i).setType(Material.LANTERN, false);
                w.getBlockAt(250, 73, i).setType(Material.LANTERN, false);
            }
        }
        gate(w, 0, 63, -250);
        gate(w, 0, 63, 250);
        gate(w, -250, 63, 0);
        gate(w, 250, 63, 0);

        // Avenidas principais cruzando o reino.
        road(w, -12, 63, -238, 12, 63, 238);
        road(w, -238, 63, -12, 238, 63, 12);
        road(w, -190, 63, -190, 190, 63, 190);
        road(w, -190, 63, 190, 190, 63, -190);

        // Castelo real ao norte, praça central e fonte.
        castle(w, 0, 63, -125);
        plaza(w, 0, 63, 0);
        fountain(w, 0, 64, 0);

        // Distrito comercial a oeste.
        marketDistrict(w, -105, 63, -5);
        // Porto e docas ao leste.
        harbor(w, 130, 63, 20);
        // Distrito residencial ao sul.
        village(w, 0, 63, 125);
        // Bosque de exploração decorativa no quadrante sudoeste.
        forest(w, -145, 63, 145);
        // Jardins e pequenas torres nos quatro quadrantes.
        for (int x : new int[]{-205, 205}) for (int z : new int[]{-205, 205}) {
            tower(w, x, 63, z);
            garden(w, x / 2, 63, z / 2);
        }

        spawnNpc(w, "LOJA", "/loja", -104, 64, -2, Villager.Profession.WEAPONSMITH);
        spawnNpc(w, "KITS", "/kit", -88, 64, -2, Villager.Profession.ARMORER);
        spawnNpc(w, "TERRENOS", "/terreno", -72, 64, -2, Villager.Profession.MASON);
        spawnNpc(w, "JOBS", "/jobs", -56, 64, -2, Villager.Profession.FARMER);
        spawnNpc(w, "PETS", "/pet", -40, 64, -2, Villager.Profession.CLERIC);
        spawnNpc(w, "MERCADO", "/mercado", -24, 64, -2, Villager.Profession.FLETCHER);
        spawnNpc(w, "CLÃS", "/clan", 24, 64, -2, Villager.Profession.LEATHERWORKER);
        spawnNpc(w, "RTP", "/rtp", 40, 64, -2, Villager.Profession.CARTOGRAPHER);
        spawnNpc(w, "RANKING", "/baltop", 56, 64, -2, Villager.Profession.LIBRARIAN);

        hologram(w, new Location(w, 0.5, 78, -8.5),
            "§6§lCIRILAND §8• §fREINO MEDIEVAL\n§eBem-vindo ao nosso mundo!\n§7Explore, conquiste e faça sua história.");
        hologram(w, new Location(w, -105.5, 73, -15.5),
            "§6§lDISTRITO COMERCIAL\n§fLojas • Kits • Mercado • Terrenos");
        hologram(w, new Location(w, 130.5, 76, 20.5),
            "§b§lPORTO DE CIRILAND\n§fEmbarque para novas aventuras");
        hologram(w, new Location(w, 0.5, 76, 125.5),
            "§a§lVILA DOS AVENTUREIROS\n§fJobs • Pets • Clãs • Comunidade");
    }

    private void road(World w, int x1, int y, int z1, int x2, int y2, int z2) {
        int minX=Math.min(x1,x2), maxX=Math.max(x1,x2), minZ=Math.min(z1,z2), maxZ=Math.max(z1,z2);
        fill(w,minX,y,minZ,maxX,y,maxZ,Material.COBBLESTONE);
        if (x1 == x2) {
            fill(w,x1-2,y+1,minZ,x1+2,y+1,maxZ,Material.AIR);
            for (int z=minZ;z<=maxZ;z+=8) {
                w.getBlockAt(x1-3,y,z).setType(Material.MOSSY_STONE_BRICKS,false);
                w.getBlockAt(x1+3,y,z).setType(Material.MOSSY_STONE_BRICKS,false);
            }
        } else if (z1 == z2) {
            for (int x=minX;x<=maxX;x+=8) {
                w.getBlockAt(x,y,z1-3).setType(Material.MOSSY_STONE_BRICKS,false);
                w.getBlockAt(x,y,z1+3).setType(Material.MOSSY_STONE_BRICKS,false);
            }
        }
    }

    private void castle(World w,int cx,int y,int cz) {
        fill(w,cx-42,y,cz-35,cx+42,y+2,cz+35,Material.DEEPSLATE_BRICKS);
        fill(w,cx-36,y+3,cz-29,cx+36,y+27,cz+29,Material.STONE_BRICKS);
        fill(w,cx-32,y+4,cz-25,cx+32,y+25,cz+25,Material.AIR);
        fill(w,cx-8,y+3,cz+25,cx+8,y+20,cz+30,Material.DARK_OAK_PLANKS);
        fill(w,cx-5,y+4,cz+24,cx+5,y+17,cz+30,Material.AIR);
        for(int dx:new int[]{-34,34}) for(int dz:new int[]{-27,27}) {
            tower(w,cx+dx,y,cz+dz);
        }
        fill(w,cx-38,y+28,cz-31,cx+38,y+28,cz+31,Material.DEEPSLATE_TILES);
        fill(w,cx-30,y+29,cz-23,cx+30,y+29,cz+23,Material.PURPLE_CONCRETE);
        fill(w,cx-3,y+30,cz-3,cx+3,y+42,cz+3,Material.GOLD_BLOCK);
        w.getBlockAt(cx,y+43,cz).setType(Material.GLOWSTONE,false);
    }

    private void plaza(World w,int cx,int y,int cz) {
        fill(w,cx-48,y,cz-48,cx+48,y,cz+48,Material.STONE_BRICKS);
        fill(w,cx-42,y+1,cz-42,cx+42,y+1,cz+42,Material.POLISHED_ANDESITE);
        fill(w,cx-35,y+2,cz-35,cx+35,y+2,cz+35,Material.STONE_BRICKS);
        for(int d=-44;d<=44;d+=8) {
            w.getBlockAt(cx+d,y+2,cz).setType(Material.GOLD_BLOCK,false);
            w.getBlockAt(cx,y+2,cz+d).setType(Material.GOLD_BLOCK,false);
        }
    }

    private void fountain(World w,int x,int y,int z) {
        fill(w,x-8,y,z-8,x+8,y,z+8,Material.QUARTZ_BLOCK);
        fill(w,x-6,y+1,z-6,x+6,y+1,z+6,Material.WATER);
        fill(w,x-2,y+2,z-2,x+2,y+7,z+2,Material.QUARTZ_PILLAR);
        w.getBlockAt(x,y+8,z).setType(Material.SEA_LANTERN,false);
    }

    private void marketDistrict(World w,int x,int y,int z) {
        for(int dx=-24;dx<=24;dx+=16) for(int dz=-24;dz<=24;dz+=16) {
            house(w,x+dx,y,z+dz,Material.SPRUCE_PLANKS,Material.RED_WOOL);
        }
        for(int i=-20;i<=20;i+=10) {
            stall(w,x+i,y,z+42,Material.SPRUCE_PLANKS,Material.YELLOW_WOOL);
        }
    }

    private void harbor(World w,int x,int y,int z) {
        fill(w,x-60,y-2,z-35,x+60,y-1,z+35,Material.WATER);
        fill(w,x-55,y,z-10,x+55,y,z+10,Material.SPRUCE_PLANKS);
        fill(w,x-48,y+1,z-4,x+48,y+1,z+4,Material.DARK_OAK_PLANKS);
        for(int dx:new int[]{-42,-14,14,42}) {
            fill(w,x+dx,y+1,z-28,x+dx+3,y+1,z+28,Material.SPRUCE_PLANKS);
            pillar(w,x+dx+1,y+2,z-26,12,Material.DARK_OAK_LOG,Material.LANTERN);
            pillar(w,x+dx+1,y+2,z+26,12,Material.DARK_OAK_LOG,Material.LANTERN);
        }
        // Farol costeiro.
        tower(w,x+54,y,z-24);
    }

    private void village(World w,int x,int y,int z) {
        for(int dx:new int[]{-42,-14,14,42}) for(int dz:new int[]{-24,20}) {
            house(w,x+dx,y,z+dz,Material.OAK_PLANKS,Material.BROWN_WOOL);
        }
        road(w,x-55,y,z,x+55,y,z);
        garden(w,x,y,z+52);
    }

    private void forest(World w,int x,int y,int z) {
        for(int dx=-42;dx<=42;dx+=14) for(int dz=-42;dz<=42;dz+=14) {
            if(Math.abs(dx)+Math.abs(dz)<20) continue;
            tree(w,x+dx,y,z+dz);
        }
        fill(w,x-50,y,z-5,x+50,y,z+5,Material.MOSS_BLOCK);
        for(int i=-42;i<=42;i+=14) {
            w.getBlockAt(x+i,y+1,z).setType(Material.LANTERN,false);
        }
    }

    private void house(World w,int x,int y,int z,Material wood,Material roof) {
        fill(w,x-6,y,z-6,x+6,y+7,z+6,wood);
        fill(w,x-5,y+1,z-5,x+5,y+6,z+5,Material.AIR);
        fill(w,x-7,y+8,z-7,x+7,y+8,z+7,roof);
        fill(w,x-3,y+1,z+6,x+3,y+4,z+6,Material.AIR);
        w.getBlockAt(x,y+2,z+6).setType(Material.DARK_OAK_DOOR,false);
        w.getBlockAt(x-4,y+3,z-6).setType(Material.GLASS_PANE,false);
        w.getBlockAt(x+4,y+3,z-6).setType(Material.GLASS_PANE,false);
    }

    private void stall(World w,int x,int y,int z,Material wood,Material cloth) {
        fill(w,x-4,y,z-3,x+4,y,z+3,Material.SMOOTH_STONE);
        for(int dx:new int[]{-3,3}) for(int dz:new int[]{-2,2}) pillar(w,x+dx,y+1,z+dz,4,wood,Material.LANTERN);
        fill(w,x-4,y+5,z-3,x+4,y+5,z+3,cloth);
        fill(w,x-3,y+1,z-1,x+3,y+2,z+2,Material.AIR);
    }

    private void tower(World w,int x,int y,int z) {
        fill(w,x-5,y,z-5,x+5,y+15,z+5,Material.STONE_BRICKS);
        fill(w,x-4,y+1,z-4,x+4,y+13,z+4,Material.AIR);
        fill(w,x-6,y+16,z-6,x+6,y+16,z+6,Material.DEEPSLATE_TILES);
        fill(w,x-3,y+17,z-3,x+3,y+20,z+3,Material.PURPLE_CONCRETE);
        w.getBlockAt(x,y+21,z).setType(Material.LANTERN,false);
    }

    private void garden(World w,int x,int y,int z) {
        fill(w,x-8,y,z-8,x+8,y,z+8,Material.MOSS_BLOCK);
        for(int dx:new int[]{-8,8}) for(int dz=-8;dz<=8;dz++) {
            w.getBlockAt(x+dx,y,z+dz).setType(Material.STONE_BRICKS,false);
            w.getBlockAt(x+dz,y,z+dx).setType(Material.STONE_BRICKS,false);
        }
        tree(w,x,y,z);
    }

    private void tree(World w,int x,int y,int z) {
        fill(w,x,y+1,z,x,y+8,z,Material.SPRUCE_LOG);
        fill(w,x-4,y+5,z-4,x+4,y+9,z+4,Material.SPRUCE_LEAVES);
        fill(w,x-2,y+10,z-2,x+2,y+11,z+2,Material.SPRUCE_LEAVES);
    }

    private void gate(World w,int x,int y,int z) {
        fill(w,x-12,y,z-3,x-8,y+18,z+3,Material.STONE_BRICKS);
        fill(w,x+8,y,z-3,x+12,y+18,z+3,Material.STONE_BRICKS);
        fill(w,x-12,y+18,z-3,x+12,y+22,z+3,Material.DEEPSLATE_TILES);
        fill(w,x-7,y+1,z-2,x+7,y+16,z+2,Material.AIR);
        fill(w,x-7,y+1,z-3,x+7,y+1,z+3,Material.COBBLESTONE);
    }

    private void pillar(World w,int x,int y,int z,int height,Material body,Material cap) {
        fill(w,x,y,z,x,y+height-1,z,body);
        w.getBlockAt(x,y+height,z).setType(cap,false);
    }

    private void spawnNpc(World w,String title,String command,int x,int y,int z,Villager.Profession profession) {
        Villager npc = null;
        for(Entity e:w.getNearbyEntities(new Location(w,x,y,z),2,3,2)) {
            if(e instanceof Villager v && command.equals(v.getPersistentDataContainer().get(npcKey,PersistentDataType.STRING))) { npc=v; break; }
        }
        if(npc==null) npc=w.spawn(new Location(w,x+0.5,y,z+0.5),Villager.class);
        npc.setAI(false); npc.setInvulnerable(true); npc.setSilent(true); npc.setCollidable(false);
        npc.setPersistent(true); npc.setCanPickupItems(false); npc.setProfession(profession);
        npc.setCustomName("§6§l"+title+" §8• §f"+command); npc.setCustomNameVisible(true);
        npc.getPersistentDataContainer().set(npcKey,PersistentDataType.STRING,command);
        Location above=npc.getLocation().clone().add(0,2.4,0);
        TextDisplay tag=null;
        for(Entity e:w.getNearbyEntities(above,1,1,1)) if(e instanceof TextDisplay d && d.getPersistentDataContainer().has(tagKey,PersistentDataType.BYTE)) {tag=d;break;}
        if(tag==null) tag=w.spawn(above,TextDisplay.class);
        tag.getPersistentDataContainer().set(tagKey,PersistentDataType.BYTE,(byte)1);
        tag.setText("§e§l"+title+"\n§fClique para abrir §7"+command);
        tag.setBillboard(Display.Billboard.CENTER); tag.setAlignment(TextDisplay.TextAlignment.CENTER);
        tag.setShadowed(true); tag.setSeeThrough(true); tag.setDefaultBackground(false); tag.setPersistent(true);
    }

    private void fill(World world, int minX, int minY, int minZ,
                       int maxX, int maxY, int maxZ, Material material) {
        for (int x = Math.min(minX, maxX); x <= Math.max(minX, maxX); x++) {
            for (int y = Math.min(minY, maxY); y <= Math.max(minY, maxY); y++) {
                for (int z = Math.min(minZ, maxZ); z <= Math.max(minZ, maxZ); z++) {
                    world.getBlockAt(x, y, z).setType(material, false);
                }
            }
        }
    }

    @EventHandler
    public void onLobbyNpcClick(PlayerInteractEntityEvent event) {
        String command = event.getRightClicked().getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
        if (command == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        player.performCommand(command.startsWith("/") ? command.substring(1) : command);
    }
    private void hologram(World w,Location loc,String text) {
        TextDisplay d=w.spawn(loc,TextDisplay.class);
        d.setText(text); d.setBillboard(Display.Billboard.CENTER);
        d.setAlignment(TextDisplay.TextAlignment.CENTER); d.setShadowed(true);
        d.setSeeThrough(true); d.setDefaultBackground(false); d.setPersistent(true);
    }
}
