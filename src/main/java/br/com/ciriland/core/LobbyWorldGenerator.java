package br.com.ciriland.core;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Color;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Stairs;

/**
 * Gera três mundos independentes de lobby quando eles ainda não existem.
 * Nunca limpa nem sobrescreve um mundo já existente.
 */
public final class LobbyWorldGenerator implements Listener {
    private final CirilandCore plugin;

    private final NamespacedKey rtpNpcKey;
    private final NamespacedKey rtpNpcTagKey;
    private final LargeMedievalLobbyBuilder largeMedievalBuilder;

    public LobbyWorldGenerator(CirilandCore plugin) {
        this.plugin = plugin;
        this.rtpNpcKey = new NamespacedKey(plugin, "lobby_rtp_npc");
        this.rtpNpcTagKey = new NamespacedKey(plugin, "lobby_rtp_label");
        this.largeMedievalBuilder = new LargeMedievalLobbyBuilder(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskLater(plugin, this::updateAllNpcTags, 1L);
        // Também instala o NPC em lobbies que já existiam antes desta atualização.
        Bukkit.getScheduler().runTask(plugin, () -> {
            String[] keys = {"main-lobby", "nether-lobby", "end-lobby"};
            for (int i = 0; i < keys.length; i++) {
                String name = plugin.getConfig().getString("worlds." + keys[i], "");
                World world = Bukkit.getWorld(name);
                if (world != null) spawnRtpNpc(world, i + 1);
            }
        });
    }

    public int generateMissing() {
        int created = 0;
        created += create("main-lobby", World.Environment.NORMAL, "lobby", 1);
        created += create("nether-lobby", World.Environment.NETHER, "nether_lobby", 2);
        created += create("end-lobby", World.Environment.THE_END, "end_lobby", 3);
        updateAllNpcTags();
        return created;
    }

    /**
     * Cria novos mundos com sufixo de versão, preservando os lobbies antigos.
     * O spawn/configuração passa a apontar para os novos mundos somente após a criação.
     */
    public int regenerateFresh() {
        String[][] defs = {
            {"main-lobby", "lobby", "1"},
            {"nether-lobby", "nether_lobby", "2"},
            {"end-lobby", "end_lobby", "3"}
        };
        int created = 0;
        for (String[] def : defs) {
            String key = def[0];
            String base = def[1] + "_v2";
            int version = 2;
            String candidate = base;
            while (Bukkit.getWorld(candidate) != null
                || java.nio.file.Files.exists(Bukkit.getWorldContainer().toPath().resolve(candidate))) {
                version++;
                candidate = def[1] + "_v" + version;
            }
            plugin.getConfig().set("worlds." + key, candidate);
            int result = create(key,
                key.equals("main-lobby") ? World.Environment.NORMAL
                    : key.equals("nether-lobby") ? World.Environment.NETHER : World.Environment.THE_END,
                candidate, Integer.parseInt(def[2]));
            if (result > 0) created += result;
            else plugin.getLogger().warning("Não foi possível gerar o novo mundo " + candidate);
        }
        plugin.saveConfig();
        return created;
    }

    public void exportWorlds(CommandSender sender) {
        java.util.List<Path> roots = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String key : new String[]{"main-lobby", "nether-lobby", "end-lobby"}) {
            String name = plugin.getConfig().getString("worlds." + key, "");
            World world = Bukkit.getWorld(name);
            if (world == null) {
                sender.sendMessage("§cMundo não carregado: " + name);
                continue;
            }
            world.save();
            roots.add(world.getWorldFolder().toPath());
            names.add(world.getName());
        }
        if (roots.isEmpty()) {
            sender.sendMessage("§cNenhum lobby carregado para exportar.");
            return;
        }
        Path exportDir = plugin.getDataFolder().toPath().resolve("exports");
        try { Files.createDirectories(exportDir); }
        catch (IOException ex) {
            sender.sendMessage("§cNão foi possível criar a pasta de exportação: " + ex.getMessage());
            return;
        }
        sender.sendMessage("§eExportação iniciada. Os três arquivos ZIP serão salvos em plugins/CirilandCore/exports/.");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            java.util.List<String> results = new java.util.ArrayList<>();
            for (int i = 0; i < roots.size(); i++) {
                Path root = roots.get(i);
                String name = names.get(i);
                Path zip = exportDir.resolve(name + ".zip");
                try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zip)))) {
                    try (java.util.stream.Stream<Path> stream = Files.walk(root)) {
                        for (Path file : stream.filter(Files::isRegularFile).toList()) {
                            if (file.getFileName().toString().equalsIgnoreCase("session.lock")) continue;
                            String relative = root.relativize(file).toString().replace((char) 92, '/');
                            out.putNextEntry(new ZipEntry(name + "/" + relative));
                            Files.copy(file, out);
                            out.closeEntry();
                        }
                    }
                    results.add("§a" + name + ".zip exportado.");
                } catch (IOException ex) {
                    results.add("§cFalha em " + name + ".zip: " + ex.getMessage());
                    plugin.getLogger().severe("Falha ao exportar " + name + ": " + ex.getMessage());
                }
            }
            // Pacote único para hosts que só permitem baixar um arquivo de mundo.
            Path ultimateZip = exportDir.resolve("Lobby-Ultimate.zip");
            try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(ultimateZip)))) {
                for (int i = 0; i < roots.size(); i++) {
                    Path root = roots.get(i);
                    String name = names.get(i);
                    try (java.util.stream.Stream<Path> stream = Files.walk(root)) {
                        for (Path file : stream.filter(Files::isRegularFile).toList()) {
                            if (file.getFileName().toString().equalsIgnoreCase("session.lock")) continue;
                            String relative = root.relativize(file).toString().replace('\\', '/');
                            out.putNextEntry(new ZipEntry(name + "/" + relative));
                            Files.copy(file, out);
                            out.closeEntry();
                        }
                    }
                }
                results.add("§aLobby-Ultimate.zip exportado com os três mundos separados.");
            } catch (IOException ex) {
                results.add("§cFalha ao criar Lobby-Ultimate.zip: " + ex.getMessage());
                plugin.getLogger().severe("Falha ao exportar pacote Ultimate: " + ex.getMessage());
            }
            Bukkit.getScheduler().runTask(plugin, () -> results.forEach(sender::sendMessage));
        });
    }

    private int create(String key, World.Environment environment, String fallback, int style) {
        String name = plugin.getConfig().getString("worlds." + key, fallback);
        World world = Bukkit.getWorld(name);
        if (world != null || Bukkit.getWorlds().stream().anyMatch(w -> w.getName().equalsIgnoreCase(name))) {
            return 0;
        }
        WorldCreator creator = new WorldCreator(name).environment(environment).type(WorldType.NORMAL);
        world = Bukkit.createWorld(creator);
        if (world == null) {
            plugin.getLogger().severe("Não foi possível criar o mundo " + name);
            return 0;
        }
        world.setPVP(false);
        world.setDifficulty(org.bukkit.Difficulty.PEACEFUL);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setTime(6000);
        world.setStorm(false);
        world.setSpawnFlags(false, false);
        if (style == 1) { buildMain(world); largeMedievalBuilder.build(world); }
        else if (style == 2) buildNether(world);
        else buildEnd(world);
        Location spawn = new Location(world, 0.5, style == 1 ? 76 : (style == 2 ? 74 : 75), 18.5, 180f, 12f);
        world.setSpawnLocation(spawn);
        spawnRtpNpc(world, style);
        plugin.getConfig().set("spawns." + key + ".set", true);
        plugin.getConfig().set("spawns." + key + ".x", spawn.getX());
        plugin.getConfig().set("spawns." + key + ".y", spawn.getY());
        plugin.getConfig().set("spawns." + key + ".z", spawn.getZ());
        plugin.getConfig().set("spawns." + key + ".yaw", spawn.getYaw());
        plugin.getConfig().set("spawns." + key + ".pitch", spawn.getPitch());
        plugin.saveConfig();
        plugin.getLogger().info("Lobby " + name + " gerado com sucesso.");
        return 1;
    }


    private void spawnRtpNpc(World world, int style) {
        Villager npc = null;
        for (Entity entity : world.getEntities()) {
            if (entity instanceof Villager villager
                && villager.getPersistentDataContainer().has(rtpNpcKey, PersistentDataType.BYTE)) {
                npc = villager;
                break;
            }
        }

        double y = style == 1 ? 67.0 : (style == 2 ? 65.0 : 66.0);
        if (npc == null) {
            Location location = new Location(world, 0.5, y, 0.5, 0f, 0f);
            npc = world.spawn(location, Villager.class);
            npc.setAI(false);
            npc.setInvulnerable(true);
            npc.setSilent(true);
            npc.setCollidable(false);
            npc.setPersistent(true);
            npc.setCanPickupItems(false);
            npc.setProfession(Villager.Profession.CARTOGRAPHER);
            npc.getPersistentDataContainer().set(rtpNpcKey, PersistentDataType.BYTE, (byte) 1);
        }
        npc.setCustomName("§d§lTHE WORLD SMP §8• §fRTP");
        npc.setCustomNameVisible(true);
        createOrUpdateNpcTag(world, npc, style);
    }

    private void createOrUpdateNpcTag(World world, Villager npc, int style) {
        TextDisplay tag = null;
        for (Entity entity : world.getEntities()) {
            if (entity instanceof TextDisplay display
                && display.getPersistentDataContainer().has(rtpNpcTagKey, PersistentDataType.BYTE)) {
                tag = display;
                break;
            }
        }

        Location aboveNpc = npc.getLocation().clone().add(0, 2.35, 0);
        if (tag == null) {
            tag = world.spawn(aboveNpc, TextDisplay.class);
            tag.getPersistentDataContainer().set(rtpNpcTagKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            tag.teleport(aboveNpc);
        }

        String description = switch (style) {
            case 2 -> "§c§lRTP DO NETHER\n§fEscolha onde explorar\n§eClique para abrir os destinos";
            case 3 -> "§5§lRTP DO END\n§fEscolha onde explorar\n§eClique para abrir os destinos";
            default -> "§d§lRTP GLOBAL\n§fSurvival • Nether • End\n§eClique para viajar";
        };
        tag.setText(description);
        tag.setBillboard(Display.Billboard.CENTER);
        tag.setAlignment(TextDisplay.TextAlignment.CENTER);
        tag.setLineWidth(260);
        tag.setShadowed(true);
        tag.setSeeThrough(true);
        tag.setDefaultBackground(false);
        tag.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        tag.setPersistent(true);
        tag.setGravity(false);
        tag.setInvulnerable(true);
        tag.setViewRange(4.0f);
    }

    /** Garante NPCs e placas identificadoras também em mundos já existentes. */
    public int updateAllNpcTags() {
        String[] keys = {"main-lobby", "nether-lobby", "end-lobby"};
        int updated = 0;
        for (int i = 0; i < keys.length; i++) {
            String configuredName = plugin.getConfig().getString("worlds." + keys[i], "");
            World world = Bukkit.getWorld(configuredName);
            if (world == null) continue;
            spawnRtpNpc(world, i + 1);
            updated++;
        }
        return updated;
    }

    @EventHandler
    public void onRtpNpcClick(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        if (!clicked.getPersistentDataContainer().has(rtpNpcKey, PersistentDataType.BYTE)) return;
        event.setCancelled(true);
        if (event.getPlayer() instanceof Player player) {
            plugin.openRtpMenuFromLobby(player);
        }
    }

    private void buildMain(World w) {
        clearColumn(w, -55, 55, -55, 55, 58, 100);
        fill(w, -42, 63, -42, 42, 63, 42, Material.DEEPSLATE_BRICKS);
        fill(w, -39, 64, -39, 39, 64, 39, Material.STONE_BRICKS);
        fill(w, -7, 65, -42, 7, 65, 42, Material.POLISHED_ANDESITE);
        fill(w, -42, 65, -7, 42, 65, 7, Material.POLISHED_ANDESITE);
        // Spawn panorâmico suspenso, voltado para o castelo.
        fill(w, -8, 74, 13, 8, 74, 25, Material.DEEPSLATE_TILES);
        fill(w, -6, 75, 15, 6, 75, 23, Material.POLISHED_BLACKSTONE_BRICKS);
        rail(w, -8, 75, 13, 8, 75, 13, Material.DARK_OAK_FENCE);
        rail(w, -8, 75, 25, 8, 75, 25, Material.DARK_OAK_FENCE);
        rail(w, -8, 75, 13, -8, 75, 25, Material.DARK_OAK_FENCE);
        rail(w, 8, 75, 13, 8, 75, 25, Material.DARK_OAK_FENCE);
        stairs(w, 0, 73, 12, 0, 65, 5, Material.STONE_BRICK_STAIRS);
        castle(w, 0, 64, -25);
        portalArch(w, -25, 65, 0, Material.PURPLE_CONCRETE, Material.OBSIDIAN);
        portalArch(w, 25, 65, 0, Material.CRIMSON_PLANKS, Material.BLACKSTONE);
        portalArch(w, 0, 65, 30, Material.END_STONE_BRICKS, Material.PURPUR_BLOCK);
        marketStall(w, -18, 65, -13, Material.SPRUCE_PLANKS, Material.GOLD_BLOCK);
        marketStall(w, -6, 65, -13, Material.DARK_OAK_PLANKS, Material.EMERALD_BLOCK);
        marketStall(w, 6, 65, -13, Material.SPRUCE_PLANKS, Material.AMETHYST_BLOCK);
        marketStall(w, 18, 65, -13, Material.DARK_OAK_PLANKS, Material.DIAMOND_BLOCK);
        crate(w, -18, 65, 15, Material.GOLD_BLOCK);
        crate(w, -14, 65, 15, Material.AMETHYST_BLOCK);
        crate(w, 14, 65, 15, Material.DIAMOND_BLOCK);
        crate(w, 18, 65, 15, Material.EMERALD_BLOCK);
        trees(w);
        lamps(w);
        textPillars(w);
        ornateMainPlaza(w);
        castleDetails(w, 0, 64, -25);
    }

    private void buildNether(World w) {
        clearColumn(w, -42, 42, -42, 42, 50, 100);
        fill(w, -32, 63, -32, 32, 63, 32, Material.BLACKSTONE);
        fill(w, -29, 64, -29, 29, 64, 29, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(w, -5, 65, -32, 5, 65, 32, Material.NETHER_BRICKS);
        fill(w, -32, 65, -5, 32, 65, 5, Material.NETHER_BRICKS);
        netherGate(w, 0, 65, -22);
        netherGate(w, -20, 65, 0);
        netherGate(w, 20, 65, 0);
        marketStall(w, -12, 65, 13, Material.CRIMSON_PLANKS, Material.GOLD_BLOCK);
        marketStall(w, 0, 65, 13, Material.WARPED_PLANKS, Material.QUARTZ_BLOCK);
        marketStall(w, 12, 65, 13, Material.CRIMSON_PLANKS, Material.ANCIENT_DEBRIS);
        pillars(w, -26, 26, -26, 26, 64, Material.BASALT, Material.GLOWSTONE);
        fill(w, -4, 72, 12, 4, 72, 20, Material.POLISHED_BLACKSTONE);
        fill(w, -3, 73, 13, 3, 73, 19, Material.GILDED_BLACKSTONE);
        lamps(w);
        netherPlazaDetails(w);
    }

    private void buildEnd(World w) {
        clearColumn(w, -42, 42, -42, 42, 50, 100);
        fill(w, -32, 63, -32, 32, 63, 32, Material.END_STONE_BRICKS);
        fill(w, -29, 64, -29, 29, 64, 29, Material.PURPUR_BLOCK);
        fill(w, -5, 65, -32, 5, 65, 32, Material.PURPUR_PILLAR);
        fill(w, -32, 65, -5, 32, 65, 5, Material.PURPUR_PILLAR);
        // Arena central cercada para evento futuro do Dragão.
        fill(w, -12, 65, -12, 12, 65, 12, Material.END_STONE);
        pillars(w, -10, 10, -10, 10, 66, Material.PURPUR_PILLAR, Material.END_ROD);
        endGate(w, 0, 66, -23);
        marketStall(w, -17, 65, 16, Material.PURPUR_BLOCK, Material.GOLD_BLOCK);
        marketStall(w, 0, 65, 16, Material.PURPUR_BLOCK, Material.AMETHYST_BLOCK);
        marketStall(w, 17, 65, 16, Material.PURPUR_BLOCK, Material.DIAMOND_BLOCK);
        fill(w, -4, 73, 13, 4, 73, 21, Material.PURPUR_BLOCK);
        fill(w, -3, 74, 14, 3, 74, 20, Material.END_STONE_BRICKS);
        lamps(w);
        endPlazaDetails(w);
    }

    private void ornateMainPlaza(World w) {
        // Moldura externa e caminhos com faixas de pedra escura e dourado.
        fill(w, -42, 65, -42, 42, 65, -40, Material.DEEPSLATE_TILES);
        fill(w, -42, 65, 40, 42, 65, 42, Material.DEEPSLATE_TILES);
        fill(w, -42, 65, -39, -40, 65, 39, Material.DEEPSLATE_TILES);
        fill(w, 40, 65, -39, 42, 65, 39, Material.DEEPSLATE_TILES);
        for (int p = -38; p <= 38; p += 4) {
            w.getBlockAt(p, 65, -8).setType(Material.POLISHED_ANDESITE, false);
            w.getBlockAt(p, 65, 8).setType(Material.POLISHED_ANDESITE, false);
            w.getBlockAt(-8, 65, p).setType(Material.POLISHED_ANDESITE, false);
            w.getBlockAt(8, 65, p).setType(Material.POLISHED_ANDESITE, false);
        }
        fill(w, -2, 65, -2, 2, 65, 2, Material.GOLD_BLOCK);
        fill(w, -1, 66, -1, 1, 66, 1, Material.AMETHYST_BLOCK);
        // Pórticos decorativos marcando a avenida do castelo.
        for (int z : new int[]{-5, 5}) {
            fill(w, -13, 65, z, -12, 72, z, Material.DEEPSLATE_BRICKS);
            fill(w, 12, 65, z, 13, 72, z, Material.DEEPSLATE_BRICKS);
            fill(w, -14, 73, z, 14, 73, z, Material.PURPLE_CONCRETE);
            w.getBlockAt(-13, 74, z).setType(Material.LANTERN, false);
            w.getBlockAt(13, 74, z).setType(Material.LANTERN, false);
        }
        // Canteiros simétricos com borda, folhas e iluminação.
        for (int x : new int[]{-34, 34}) {
            for (int z : new int[]{-12, 12}) {
                fill(w, x-3, 65, z-3, x+3, 65, z+3, Material.MOSS_BLOCK);
                fill(w, x-4, 65, z-4, x+4, 65, z-3, Material.DEEPSLATE_BRICKS);
                fill(w, x-4, 65, z+3, x+4, 65, z+4, Material.DEEPSLATE_BRICKS);
                fill(w, x-4, 65, z-2, x-3, 65, z+2, Material.DEEPSLATE_BRICKS);
                fill(w, x+3, 65, z-2, x+4, 65, z+2, Material.DEEPSLATE_BRICKS);
                fill(w, x, 66, z, x, 68, z, Material.AZALEA_LEAVES);
                w.getBlockAt(x, 69, z).setType(Material.GLOWSTONE, false);
            }
        }
    }

    private void castleDetails(World w, int x, int y, int z) {
        // Ameias, janelas altas, colunas e detalhes dourados da fachada.
        for (int dx = -15; dx <= 15; dx += 3) {
            fill(w, x+dx, y+15, z-12, x+dx+1, y+17, z-12, Material.STONE_BRICK_WALL);
            fill(w, x+dx, y+15, z+12, x+dx+1, y+17, z+12, Material.STONE_BRICK_WALL);
        }
        for (int dx : new int[]{-10, -5, 5, 10}) {
            fill(w, x+dx, y+5, z+10, x+dx+1, y+9, z+10, Material.PURPLE_STAINED_GLASS);
            fill(w, x+dx-1, y+4, z+10, x+dx+2, y+4, z+10, Material.GOLD_BLOCK);
        }
        fill(w, x-2, y+2, z+13, x+2, y+12, z+13, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(w, x-1, y+3, z+13, x+1, y+10, z+13, Material.AIR);
        fill(w, x-3, y+13, z+13, x+3, y+13, z+13, Material.GOLD_BLOCK);
        for (int dx : new int[]{-15, 15}) {
            fill(w, x+dx-4, y+10, z-1, x+dx+4, y+10, z+1, Material.DEEPSLATE_TILES);
            fill(w, x+dx-2, y+11, z-1, x+dx+2, y+14, z+1, Material.PURPLE_STAINED_GLASS);
        }
    }

    private void netherPlazaDetails(World w) {
        for (int x=-28; x<=28; x+=7) {
            w.getBlockAt(x, 65, -7).setType(Material.GILDED_BLACKSTONE, false);
            w.getBlockAt(x, 65, 7).setType(Material.GILDED_BLACKSTONE, false);
        }
        for (int z=-28; z<=28; z+=7) {
            w.getBlockAt(-7, 65, z).setType(Material.GILDED_BLACKSTONE, false);
            w.getBlockAt(7, 65, z).setType(Material.GILDED_BLACKSTONE, false);
        }
        for (int x : new int[]{-24, 24}) {
            for (int z : new int[]{-24, 24}) {
                fill(w, x-2, 65, z-2, x+2, 65, z+2, Material.POLISHED_BLACKSTONE);
                fill(w, x-1, 66, z-1, x+1, 68, z+1, Material.IRON_BARS);
                w.getBlockAt(x, 69, z).setType(Material.SOUL_LANTERN, false);
            }
        }
    }

    private void endPlazaDetails(World w) {
        for (int x=-28; x<=28; x+=7) {
            w.getBlockAt(x, 65, -7).setType(Material.PURPUR_PILLAR, false);
            w.getBlockAt(x, 65, 7).setType(Material.PURPUR_PILLAR, false);
        }
        for (int z=-28; z<=28; z+=7) {
            w.getBlockAt(-7, 65, z).setType(Material.PURPUR_PILLAR, false);
            w.getBlockAt(7, 65, z).setType(Material.PURPUR_PILLAR, false);
        }
        for (int x : new int[]{-24, 24}) {
            for (int z : new int[]{-24, 24}) {
                fill(w, x-2, 65, z-2, x+2, 65, z+2, Material.PURPUR_BLOCK);
                fill(w, x, 66, z, x, 70, z, Material.END_ROD);
                w.getBlockAt(x, 71, z).setType(Material.SEA_LANTERN, false);
            }
        }
    }

    private void castle(World w, int x, int y, int z) {
        fill(w, x-18,y,z-13,x+18,y+1,z+13,Material.DEEPSLATE_BRICKS);
        fill(w, x-15,y+2,z-10,x+15,y+13,z+10,Material.STONE_BRICKS);
        fill(w, x-13,y+3,z-8,x+13,y+12,z+8,Material.MOSSY_STONE_BRICKS);
        fill(w, x-11,y+3,z-6,x+11,y+11,z+6,Material.AIR);
        fill(w, x-5,y+2,z+9,x+5,y+9,z+10,Material.DARK_OAK_PLANKS);
        fill(w, x-3,y+2,z+8,x+3,y+7,z+10,Material.AIR);
        for (int dx : new int[]{-15,15}) for (int dz : new int[]{-10,10}) {
            fill(w,x+dx-3,y+2,z+dz-3,x+dx+3,y+18,z+dz+3,Material.STONE_BRICKS);
            fill(w,x+dx-2,y+19,z+dz-2,x+dx+2,y+19,z+dz+2,Material.DEEPSLATE_TILES);
            fill(w,x+dx-1,y+20,z+dz-1,x+dx+1,y+22,z+dz+1,Material.PURPLE_CONCRETE);
            w.getBlockAt(x+dx,y+23,z+dz).setType(Material.GLOWSTONE);
        }
        fill(w,x-17,y+14,z-12,x+17,y+14,z+12,Material.DEEPSLATE_TILES);
        fill(w,x-13,y+15,z-9,x+13,y+15,z+9,Material.PURPLE_CONCRETE);
        fill(w,x-4,y+9,z+11,x+4,y+9,z+11,Material.GOLD_BLOCK);
    }

    private void portalArch(World w,int x,int y,int z,Material trim,Material base) {
        fill(w,x-5,y,z-1,x+5,y+7,z+1,base);
        fill(w,x-4,y+1,z-1,x+4,y+6,z+1,Material.AIR);
        fill(w,x-4,y+1,z,x+4,y+6,z,trim);
        fill(w,x-6,y,z-2,x+6,y,z+2,Material.POLISHED_ANDESITE);
        fill(w,x-5,y+8,z-1,x+5,y+8,z+1,trim);
        w.getBlockAt(x-6,y+1,z).setType(Material.LANTERN);
        w.getBlockAt(x+6,y+1,z).setType(Material.LANTERN);
    }

    private void netherGate(World w,int x,int y,int z) {
        portalArch(w,x,y,z,Material.CRIMSON_PLANKS,Material.POLISHED_BLACKSTONE_BRICKS);
        fill(w,x-3,y+1,z,x+3,y+5,z,Material.MAGMA_BLOCK);
        fill(w,x-2,y+2,z,x+2,y+4,z,Material.PURPLE_STAINED_GLASS);
    }

    private void endGate(World w,int x,int y,int z) {
        portalArch(w,x,y,z,Material.PURPUR_BLOCK,Material.END_STONE_BRICKS);
        fill(w,x-3,y+1,z,x+3,y+5,z,Material.END_ROD);
        fill(w,x-2,y+2,z,x+2,y+4,z,Material.PURPLE_STAINED_GLASS);
    }

    private void marketStall(World w,int x,int y,int z,Material wood,Material accent) {
        fill(w,x-4,y,z-3,x+4,y,z+3,Material.SMOOTH_STONE);
        fill(w,x-4,y+1,z-3,x-3,y+4,z-2,wood);
        fill(w,x+3,y+1,z-3,x+4,y+4,z-2,wood);
        fill(w,x-4,y+4,z-3,x+4,y+4,z+3,accent);
        fill(w,x-3,y+2,z-1,x+3,y+3,z+2,Material.AIR);
        fill(w,x-3,y+1,z+2,x+3,y+1,z+2,wood);
        w.getBlockAt(x,y+2,z+1).setType(Material.LANTERN);
        w.getBlockAt(x,y+1,z-1).setType(accent);
    }

    private void crate(World w,int x,int y,int z,Material m) {
        fill(w,x-1,y,z-1,x+1,y+2,z+1,Material.DARK_OAK_PLANKS);
        fill(w,x,y+1,z,x,y+1,z,m);
        w.getBlockAt(x,y+3,z).setType(Material.LANTERN);
    }

    private void trees(World w) {
        for (int[] p : new int[][]{{-32,-24},{32,-24},{-32,24},{32,24},{-24,-32},{24,-32}}) {
            fill(w,p[0],65,p[1],p[0],70,p[1],Material.SPRUCE_LOG);
            fill(w,p[0]-3,68,p[1]-3,p[0]+3,72,p[1]+3,Material.SPRUCE_LEAVES);
            fill(w,p[0]-2,73,p[1]-2,p[0]+2,74,p[1]+2,Material.SPRUCE_LEAVES);
        }
    }

    private void lamps(World w) {
        for (int x=-36;x<=36;x+=12) for (int z=-36;z<=36;z+=12) {
            if (Math.abs(x)<10 && Math.abs(z)<10) continue;
            fill(w,x,65,z,x,69,z,Material.DARK_OAK_FENCE);
            fill(w,x-1,70,z-1,x+1,70,z+1,Material.IRON_BARS);
            w.getBlockAt(x,71,z).setType(Material.LANTERN);
        }
    }

    private void textPillars(World w) {
        for (int x : new int[]{-39,39}) for (int z : new int[]{-39,39}) {
            fill(w,x-1,65,z-1,x+1,75,z+1,Material.STONE_BRICKS);
            fill(w,x-2,76,z-2,x+2,76,z+2,Material.GOLD_BLOCK);
            w.getBlockAt(x,77,z).setType(Material.GLOWSTONE);
        }
    }

    private void pillars(World w,int minX,int maxX,int minZ,int maxZ,int y,Material body,Material cap) {
        for(int x=minX;x<=maxX;x+=maxX-minX) for(int z=minZ;z<=maxZ;z+=maxZ-minZ) {
            fill(w,x-2,y,z-2,x+2,y+12,z+2,body);
            fill(w,x-3,y+13,z-3,x+3,y+13,z+3,cap);
        }
    }

    private void rail(World w,int x1,int y,int z1,int x2,int y2,int z2,Material material) {
        fill(w,x1,y,z1,x2,y2,z2,material);
    }

    private void stairs(World w,int x1,int y1,int z1,int x2,int y2,int z2,Material material) {
        int steps=Math.max(1,y1-y2);
        for(int i=0;i<=steps;i++) {
            int y=y1-i, z=z1-i;
            fill(w,x1-2,y,z,x2+2,y,z+1,material);
        }
    }

    private void clearColumn(World w,int minX,int maxX,int minZ,int maxZ,int minY,int maxY) {
        for(int x=minX;x<=maxX;x++) for(int z=minZ;z<=maxZ;z++)
            for(int y=minY;y<=maxY;y++) w.getBlockAt(x,y,z).setType(Material.AIR,false);
    }

    private void fill(World w,int x1,int y1,int z1,int x2,int y2,int z2,Material material) {
        for(int x=Math.min(x1,x2);x<=Math.max(x1,x2);x++)
            for(int y=Math.min(y1,y2);y<=Math.max(y1,y2);y++)
                for(int z=Math.min(z1,z2);z<=Math.max(z1,z2);z++)
                    w.getBlockAt(x,y,z).setType(material,false);
    }
}
