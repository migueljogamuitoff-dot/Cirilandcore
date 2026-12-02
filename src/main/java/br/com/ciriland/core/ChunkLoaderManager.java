package br.com.ciriland.core;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Mantém um único chunk carregado por terreno através de plugin chunk tickets.
 * Não cria portais, entidades, redstone ou blocos no mundo.
 */
public final class ChunkLoaderManager {
    private final CirilandCore plugin;
    private final ClaimsManager claims;
    private final File file;
    private final YamlConfiguration data;
    private final Map<String, Ticket> active = new HashMap<>();
    private BukkitTask validator;

    private record Ticket(String claimId, UUID owner, String world, int x, int z) {}

    public ChunkLoaderManager(CirilandCore plugin, ClaimsManager claims) {
        this.plugin = plugin;
        this.claims = claims;
        this.file = new File(plugin.getDataFolder(), "chunk-loaders.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        restoreSavedLoaders();
        validator = Bukkit.getScheduler().runTaskTimer(plugin, this::validateTickets, 1200L, 1200L);
    }

    public boolean command(Player player, String command, String[] args) {
        if (command.equals("chunkloader")) {
            if (args.length != 0) {
                player.sendMessage(msg("&eUse /chunkloader, /set chunkloader ou /unset chunkloader."));
                return true;
            }
            String claimId = claims.claimIdAt(player.getLocation());
            if (claimId == null || !claims.isClaimOwner(player, claimId)) {
                player.sendMessage(msg("&cO Chunk Loader só funciona dentro do seu próprio terreno."));
                return true;
            }
            Ticket ticket = active.get(claimId);
            player.sendMessage(msg(ticket == null
                ? "&eEste terreno não tem Chunk Loader ativo. Use &f/set chunkloader&e."
                : "&aChunk Loader ativo no chunk &f" + ticket.x() + ", " + ticket.z() + "&a. Use &f/unset chunkloader&a para desligar."));
            return true;
        }

        if (args.length != 1 || !args[0].equalsIgnoreCase("chunkloader")) {
            player.sendMessage(msg("&eUse: /" + command + " chunkloader"));
            return true;
        }

        String claimId = claims.claimIdAt(player.getLocation());
        if (claimId == null || !claims.isClaimOwner(player, claimId)) {
            player.sendMessage(msg("&cVocê precisa estar dentro do seu próprio terreno. Membros e visitantes não podem alterar."));
            return true;
        }

        if (command.equals("unset")) {
            Ticket ticket = active.get(claimId);
            if (ticket == null) {
                player.sendMessage(msg("&eEste terreno não tem Chunk Loader ativo."));
                return true;
            }
            removeTicket(ticket);
            active.remove(claimId);
            data.set("loaders." + claimId, null);
            save();
            player.sendMessage(msg("&cChunk Loader desativado. O chunk poderá descarregar normalmente."));
            return true;
        }

        if (active.containsKey(claimId)) {
            Ticket old = active.get(claimId);
            if (old.x() == player.getLocation().getChunk().getX()
                && old.z() == player.getLocation().getChunk().getZ()
                && old.world().equals(player.getWorld().getName())) {
                player.sendMessage(msg("&eO Chunk Loader deste terreno já está ativo neste chunk."));
                return true;
            }
            player.sendMessage(msg("&cEste terreno já tem um Chunk Loader. Use &f/unset chunkloader &cantes de mudar de chunk."));
            return true;
        }

        var chunk = player.getLocation().getChunk();
        Ticket ticket = new Ticket(claimId, player.getUniqueId(), player.getWorld().getName(), chunk.getX(), chunk.getZ());
        if (!addTicket(ticket)) {
            player.sendMessage(msg("&cO servidor não conseguiu carregar este chunk. Tente novamente."));
            return true;
        }
        active.put(claimId, ticket);
        String path = "loaders." + claimId;
        data.set(path + ".owner", player.getUniqueId().toString());
        data.set(path + ".world", ticket.world());
        data.set(path + ".x", ticket.x());
        data.set(path + ".z", ticket.z());
        if (!save()) {
            removeTicket(ticket);
            active.remove(claimId);
            data.set(path, null);
            player.sendMessage(msg("&cNão foi possível salvar o Chunk Loader; ele foi desligado."));
            return true;
        }
        player.sendMessage(msg("&aChunk Loader ativado! Este chunk ficará carregado mesmo quando você sair."));
        player.sendMessage(msg("&7Limite: &f1 chunk por terreno&7. A farm precisa ficar dentro deste chunk."));
        return true;
    }

    private void restoreSavedLoaders() {
        var section = data.getConfigurationSection("loaders");
        if (section == null) return;
        for (String claimId : section.getKeys(false)) {
            String path = "loaders." + claimId;
            try {
                UUID owner = UUID.fromString(data.getString(path + ".owner", ""));
                String worldName = data.getString(path + ".world", "");
                World world = Bukkit.getWorld(worldName);
                int x = data.getInt(path + ".x");
                int z = data.getInt(path + ".z");
                if (world == null) continue;
                Location center = new Location(world, (x << 4) + 8, Math.max(world.getMinHeight(), 64), (z << 4) + 8);
                if (!claimId.equals(claims.claimIdAt(center))) {
                    data.set(path, null);
                    continue;
                }
                Ticket ticket = new Ticket(claimId, owner, worldName, x, z);
                if (addTicket(ticket)) active.put(claimId, ticket);
            } catch (IllegalArgumentException ignored) {
                data.set(path, null);
            }
        }
        save();
    }

    private boolean addTicket(Ticket ticket) {
        World world = Bukkit.getWorld(ticket.world());
        return world != null && world.addPluginChunkTicket(ticket.x(), ticket.z(), plugin);
    }

    private void removeTicket(Ticket ticket) {
        World world = Bukkit.getWorld(ticket.world());
        if (world != null) world.removePluginChunkTicket(ticket.x(), ticket.z(), plugin);
    }

    private void validateTickets() {
        for (var entry : new HashMap<>(active).entrySet()) {
            Ticket ticket = entry.getValue();
            World world = Bukkit.getWorld(ticket.world());
            Location center = world == null ? null : new Location(world, (ticket.x() << 4) + 8,
                Math.max(world.getMinHeight(), 64), (ticket.z() << 4) + 8);
            if (center == null || !ticket.claimId().equals(claims.claimIdAt(center))) {
                removeTicket(ticket);
                active.remove(entry.getKey());
                data.set("loaders." + entry.getKey(), null);
            }
        }
        save();
    }

    private boolean save() {
        try {
            data.save(file);
            return true;
        } catch (Exception ex) {
            plugin.getLogger().severe("Falha ao salvar chunk-loaders.yml: " + ex.getMessage());
            return false;
        }
    }

    public void shutdown() {
        if (validator != null) validator.cancel();
        for (Ticket ticket : active.values()) removeTicket(ticket);
        active.clear();
    }

    private String msg(String message) {
        return ChatColor.translateAlternateColorCodes('&',
            plugin.getConfig().getString("messages.prefix", "&8[&5The World SMP&8] &r") + message);
    }
}
