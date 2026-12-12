package com.iekcorbar.steamworks;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Smart Item Attraction: every player toggles their own magnet independently.
 * Items are nudged toward the player with a gentle velocity change (never a
 * teleport), with a small sparkle trail and a quiet chime when a pull starts.
 */
final class Magnets implements Listener {
    private static final String ON = "attract", OFF = "off";

    private final SteamworksPlugin plugin;
    private final NamespacedKey modeKey;
    private final Map<UUID, Long> lastSound = new HashMap<>();

    private boolean enabled = true, particles = true, sound = true, pullOther = false;
    private double radius = 10, speed = 0.35;
    private int maxItems = 16, soundCooldown = 20;

    Magnets(SteamworksPlugin plugin) {
        this.plugin = plugin;
        modeKey = new NamespacedKey(plugin, "magnet_mode");
    }

    void load() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("magnetism.magnet");
        enabled = c == null || c.getBoolean("enabled", true);
        particles = c == null || c.getBoolean("particles", true);
        sound = c == null || c.getBoolean("sound", true);
        pullOther = c != null && c.getBoolean("pull-other-players-items", false);
        if (c != null) {
            radius = Math.max(1, c.getDouble("radius", 10));
            speed = Math.max(0.05, Math.min(1.0, c.getDouble("speed", 0.35)));
            maxItems = Math.max(1, c.getInt("max-items-per-tick", 16));
            soundCooldown = Math.max(1, c.getInt("sound-cooldown-ticks", 20));
        }
        if (!enabled) lastSound.clear();
    }

    private boolean isMagnet(ItemStack item) {
        return item != null && plugin.items().materialOf(item) == MaterialType.MAGNET;
    }

    private boolean active(ItemStack item) {
        ItemMeta meta = item == null ? null : item.getItemMeta();
        return meta != null && ON.equals(meta.getPersistentDataContainer().get(modeKey, PersistentDataType.STRING));
    }

    private void toggle(ItemStack item, Player p) {
        ItemMeta meta = item.getItemMeta();
        boolean nowOn = !active(item);
        meta.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, nowOn ? ON : OFF);
        item.setItemMeta(meta);
        p.sendActionBar(Component.text(nowOn
                        ? "Magnet ON - pulling your dropped items within " + (int) radius + " blocks"
                        : "Magnet OFF",
                nowOn ? NamedTextColor.AQUA : NamedTextColor.GRAY));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.25f, nowOn ? 1.5f : 0.8f);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (!enabled) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack held = e.getItem();
        if (!isMagnet(held)) return;
        toggle(held, e.getPlayer());
        e.setUseItemInHand(Event.Result.DENY);
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setUseInteractedBlock(Event.Result.DENY);
    }

    private ItemStack carriedMagnet(Player p) {
        for (ItemStack item : p.getInventory().getContents()) if (isMagnet(item) && active(item)) return item;
        ItemStack off = p.getInventory().getItemInOffHand();
        return isMagnet(off) && active(off) ? off : null;
    }

    void tick(long tick) {
        if (!enabled || tick % 2 != 0) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            GameMode mode = p.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) continue;
            if (carriedMagnet(p) == null) continue;
            Vector target = p.getLocation().clone().add(0, 0.6, 0).toVector();
            int moved = 0;
            for (Entity entity : p.getWorld().getNearbyEntities(p.getLocation(), radius, radius, radius, e -> e instanceof Item)) {
                Item item = (Item) entity;
                if (moved >= maxItems) break;
                UUID owner = item.getOwner() != null ? item.getOwner() : item.getThrower();
                if (owner != null && !owner.equals(p.getUniqueId()) && !pullOther) continue;
                Vector direction = target.clone().subtract(item.getLocation().toVector());
                double distance = direction.length();
                if (distance < 0.65) continue;
                direction.normalize().multiply(speed);
                direction.setY(Math.max(0.04, direction.getY()));
                item.setVelocity(direction);
                moved++;
                if (particles) {
                    item.getWorld().spawnParticle(Particle.END_ROD, item.getLocation(), 1, 0.03, 0.03, 0.03, 0);
                }
            }
            if (moved > 0 && sound && tick - lastSound.getOrDefault(p.getUniqueId(), -1000L) >= soundCooldown) {
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.12f, 1.6f);
                lastSound.put(p.getUniqueId(), tick);
            }
        }
    }
}
