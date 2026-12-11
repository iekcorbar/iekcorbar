package com.iekcorbar.relics;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Crafting recipes for the four MMOItems "Gingerbread" armour pieces (the old
 * Xmas 2018 set in plugins/MMOItems/item/armor.yml). The items themselves stay
 * MMOItems - only the normal-table recipes are ours, like the relic and treat
 * recipes next door. MMOItems is reached by reflection so Relics keeps building
 * without a compile dependency on it; when MMOItems is absent nothing is added.
 *
 * Paper 26.2 only accepts vanilla RecipeChoice implementations, so every
 * ingredient here is a plain Bukkit Material (no custom choice class).
 */
final class GingerbreadArmorRecipes {
    private final RelicsPlugin plugin;
    private final List<NamespacedKey> keys = new ArrayList<>();

    GingerbreadArmorRecipes(RelicsPlugin plugin) {
        this.plugin = plugin;
    }

    void register() {
        unregister();
        Plugin mmo = Bukkit.getPluginManager().getPlugin("MMOItems");
        if (mmo == null || !mmo.isEnabled()) {
            plugin.getLogger().info("MMOItems is not enabled - no gingerbread armour recipes.");
            return;
        }
        Object mmoPlugin;
        Method getItem;
        try {
            Class<?> cls = Class.forName("net.Indyuce.mmoitems.MMOItems");
            mmoPlugin = cls.getField("plugin").get(null);
            getItem = cls.getMethod("getItem", String.class, String.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().warning("Could not hook into MMOItems for gingerbread armour: " + e);
            return;
        }
        add("gingerbread_helm", "GINGERBREAD_HELM", Material.LEATHER_HELMET, 4, 1, getItem, mmoPlugin);
        add("gingerbread_tunic", "GINGERBREAD_TUNIC", Material.LEATHER_CHESTPLATE, 6, 2, getItem, mmoPlugin);
        add("gingerbread_leggings", "GINGERBREAD_LEGGINGS", Material.LEATHER_LEGGINGS, 5, 1, getItem, mmoPlugin);
        add("gingerbread_boots", "GINGERBREAD_BOOTS", Material.LEATHER_BOOTS, 4, 1, getItem, mmoPlugin);
        for (Player p : Bukkit.getOnlinePlayers()) p.discoverRecipes(keys);
        plugin.getLogger().info("Gingerbread armour: " + keys.size() + " crafting recipes registered.");
    }

    private void add(String name, String itemId, Material base, int cookies, int sugar,
                     Method getItem, Object mmoPlugin) {
        ItemStack result;
        try {
            result = (ItemStack) getItem.invoke(mmoPlugin, "ARMOR", itemId);
        } catch (Exception e) {
            plugin.getLogger().warning("Could not build MMOItems item " + itemId + ": " + e);
            return;
        }
        if (result == null || result.getType().isAir()) {
            plugin.getLogger().warning("MMOItems has no ARMOR/" + itemId + " - skipping its recipe.");
            return;
        }
        NamespacedKey key = new NamespacedKey(plugin, name);
        Bukkit.removeRecipe(key, false);
        ShapelessRecipe recipe = new ShapelessRecipe(key, result);
        recipe.addIngredient(base);
        for (int i = 0; i < cookies; i++) recipe.addIngredient(Material.COOKIE);
        for (int i = 0; i < sugar; i++) recipe.addIngredient(Material.SUGAR);
        Bukkit.addRecipe(recipe);
        keys.add(key);
    }

    List<NamespacedKey> keys() {
        return keys;
    }

    void unregister() {
        for (NamespacedKey key : keys) Bukkit.removeRecipe(key, false);
        keys.clear();
    }
}
