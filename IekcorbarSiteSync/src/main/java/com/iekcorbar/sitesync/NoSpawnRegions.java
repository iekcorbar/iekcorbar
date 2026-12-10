package com.iekcorbar.sitesync;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * No hostile mobs or EliteMobs inside named WorldGuard regions; passive animals
 * are allowed (config: no-spawn-regions).
 *
 * Why this exists: EliteMobs picks spawn locations for natural elites and event
 * bosses, then checks three WorldGuard flags at that location (elitemobs-events,
 * elitemob-spawning, mob-spawning). When a flag is deny it throws the location
 * away and logs "wasn't considered to be valid. Trying spawn again" - even
 * though WorldGuard would have blocked the spawn anyway. In cristmastown that
 * happens constantly, with no mob ever appearing.
 *
 * The fix is a two-part deploy: set those three flags to ALLOW on the region
 * (so EliteMobs stops retrying) and let THIS listener enforce the rule instead.
 * Hostile mobs (including elites on a hostile base) are cancelled at spawn.
 * EliteMobs event bosses often use a PASSIVE base (rabbit, fox, wolf, cod, ...),
 * so those are removed one tick later, once EliteMobs' EntityTracker knows
 * about them. With the flags still on deny this listener is harmless: the
 * region behaves exactly as before. Nothing outside the configured regions is
 * touched.
 */
public final class NoSpawnRegions implements Listener {

    private final IekcorbarSiteSync plugin;
    private final Set<String> regions = new HashSet<>();
    private Method isEliteMob;
    private boolean enabled;
    private boolean warned;

    public NoSpawnRegions(IekcorbarSiteSync plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        List<String> configured = plugin.getConfig().getStringList("no-spawn-regions.regions");
        regions.addAll(configured);
        enabled = plugin.getConfig().getBoolean("no-spawn-regions.enabled", true)
                && Bukkit.getPluginManager().getPlugin("WorldGuard") != null;

        // Reflection only - plugin.yml deliberately has no EliteMobs softdepend
        // (EliteMobs depends on FMM, which would make a load cycle).
        try {
            Class<?> tracker = Class.forName("com.magmaguy.elitemobs.entitytracker.EntityTracker");
            isEliteMob = tracker.getMethod("isEliteMob", Entity.class);
        } catch (Throwable ignored) {
            isEliteMob = null;
        }

        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("No-spawn regions: " + (enabled ? regions : "uit")
                + " (hostile + EliteMobs, passive allowed; EliteMobs "
                + (isEliteMob != null ? "gevonden" : "niet gevonden") + ")");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!enabled || regions.isEmpty() || event.isCancelled()) {
            return;
        }
        if (!inRegion(event.getLocation())) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity instanceof Monster) {
            // Every hostile mob, including elites on a hostile base type.
            event.setCancelled(true);
            return;
        }
        if (isEliteMob != null) {
            // An EliteMobs boss can have a passive base type (rabbit, cod, ...).
            // EliteMobs registers it in its tracker just after this event, so
            // check on the next tick and remove only if it really is an elite.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!entity.isValid()) {
                    return;
                }
                try {
                    if (Boolean.TRUE.equals(isEliteMob.invoke(null, entity))) {
                        entity.remove();
                    }
                } catch (Exception ignored) {
                    // Never let a reflection mismatch affect normal spawns.
                }
            });
        }
    }

    private boolean inRegion(org.bukkit.Location location) {
        try {
            ApplicableRegionSet set = WorldGuard.getInstance().getPlatform().getRegionContainer()
                    .createQuery().getApplicableRegions(BukkitAdapter.adapt(location));
            for (ProtectedRegion region : set) {
                if (regions.contains(region.getId())) {
                    return true;
                }
            }
        } catch (Exception ex) {
            // A WorldGuard API mismatch must never break spawning elsewhere.
            enabled = false;
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("No-spawn regions: WorldGuard-opvraag mislukt, uitgezet: " + ex);
            }
        }
        return false;
    }
}
