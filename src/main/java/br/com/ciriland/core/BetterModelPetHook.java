package br.com.ciriland.core;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;

public final class BetterModelPetHook {
    private final CirilandCore plugin;
    private final String modelName;

    public BetterModelPetHook(CirilandCore plugin) {
        this.plugin = plugin;
        this.modelName = plugin.getConfig().getString("pets.model", "theworld_companion");
    }

    public void attach(Entity entity) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        ModelRenderer renderer = BetterModel.model(modelName).orElse(null);
        if (renderer == null) {
            plugin.getLogger().warning("BetterModel está ativo, mas o modelo '" + modelName
                + "' não foi encontrado. Coloque " + modelName + ".bbmodel em plugins/BetterModel/models/.");
            return;
        }
        try {
            renderer.getOrCreate(BukkitAdapter.adapt(entity));
            play(entity, "idle", false);
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Não foi possível anexar o modelo do pet: " + throwable.getMessage());
        }
    }

    public void play(Entity entity, String animation, boolean once) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            EntityTracker tracker = BetterModel.registry(BukkitAdapter.adapt(entity))
                .map(registry -> registry.tracker(modelName))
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
            BetterModel.registry(BukkitAdapter.adapt(entity))
                .ifPresent(registry -> registry.remove(modelName));
        } catch (Throwable throwable) {
            plugin.getLogger().fine("Não foi possível remover o modelo do pet: " + throwable.getMessage());
        }
    }
}
