package br.com.ciriland.core;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.profile.ModelProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;

public final class BetterModelPetHook {
    private final CirilandCore plugin;
    private final String modelName;
    private final Map<UUID, String> activeModelKeys = new HashMap<>();

    public BetterModelPetHook(CirilandCore plugin) {
        this.plugin = plugin;
        this.modelName = plugin.getConfig().getString("pets.model", "theworld_companion");
    }

    public void attach(Entity entity, String skinName) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            String account = skinName == null || skinName.isBlank() ? "Steve" : skinName.trim();
            ModelRenderer skinRenderer = BetterModel.limb("steve").orElse(null);
            if (skinRenderer != null) {
                ModelProfile.Uncompleted profile = ModelProfile.of(
                    BukkitAdapter.adapt(Bukkit.getOfflinePlayer(account)));
                skinRenderer.getOrCreate(BukkitAdapter.adapt(entity), profile);
                activeModelKeys.put(entity.getUniqueId(), skinRenderer.name());
                play(entity, "idle", false);
                return;
            }

            ModelRenderer renderer = BetterModel.model(modelName).orElse(null);
            if (renderer == null) {
                plugin.getLogger().warning("BetterModel está ativo, mas não encontrou o modelo 'steve' nem '"
                    + modelName + "'.");
                return;
            }
            renderer.getOrCreate(BukkitAdapter.adapt(entity));
            activeModelKeys.put(entity.getUniqueId(), renderer.name());
            play(entity, "idle", false);
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Não foi possível aplicar a skin 3D do pet: " + throwable.getMessage());
        }
    }

    public void play(Entity entity, String animation, boolean once) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            String key = activeModelKeys.getOrDefault(entity.getUniqueId(), modelName);
            EntityTracker tracker = BetterModel.registry(BukkitAdapter.adapt(entity))
                .map(registry -> registry.tracker(key))
                .orElse(null);
            if (tracker == null) return;
            tracker.animate(animation, once
                ? AnimationModifier.DEFAULT_WITH_PLAY_ONCE
                : AnimationModifier.DEFAULT);
        } catch (Throwable throwable) {
            plugin.getLogger().fine("Animação de pet indisponível (" + animation + "): " + throwable.getMessage());
        }
    }

    public void remove(Entity entity) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            String key = activeModelKeys.remove(entity.getUniqueId());
            if (key == null) key = modelName;
            final String modelKey = key;
            BetterModel.registry(BukkitAdapter.adapt(entity))
                .ifPresent(registry -> registry.remove(modelKey));
        } catch (Throwable throwable) {
            plugin.getLogger().fine("Não foi possível remover o modelo do pet: " + throwable.getMessage());
        }
    }
}
