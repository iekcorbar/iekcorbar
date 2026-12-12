package com.iekcorbar.steamworks;

import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Reed fields: natural patches near water, with a structure void at the base
 * and a non-persistent ItemDisplay showing the growth stage. Positions and
 * stages live in chunk PDC (PdcText), so a chunk reload simply respawns them.
 * No note-block state is used: those are all reserved by ores and decor.
 */
final class Reeds implements Listener {
    private record Reed(int x, int y, int z, int stage) {
        String line() { return x + "," + y + "," + z + "," + stage; }
        static Reed from(String s) {
            String[] p = s.split(",");
            if (p.length != 4) return null;
            try { return new Reed(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])); }
            catch (NumberFormatException e) { return null; }
        }
    }

    private static final java.util.Set<Material> GROUND = java.util.EnumSet.of(
            Material.GRASS_BLOCK, Material.DIRT, Material.MUD, Material.SAND, Material.COARSE_DIRT, Material.PODZOL);

    private final SteamworksPlugin plugin;
    private final NamespacedKey reedKey, genKey;
    private final Map<Chunk, List<Reed>> fields = new LinkedHashMap<>();
    private final Map<Chunk, List<ItemDisplay>> displays = new LinkedHashMap<>();

    private boolean enabled = true, growEnabled = true;
    private int patches = 2, stems = 18, maxStage = 3, growSeconds = 20, waterRange = 2;

    Reeds(SteamworksPlugin plugin) {
        this.plugin = plugin;
        reedKey = new NamespacedKey(plugin, "reeds");
        genKey = new NamespacedKey(plugin, "reeds_v1");
    }

    void load(ConfigurationSection c) {
        unloadAll();
        if (c == null) return;
        enabled = c.getBoolean("enabled", true);
        growEnabled = c.getBoolean("grow-enabled", true);
        patches = Math.max(0, c.getInt("patches-per-chunk", 2));
        stems = Math.max(1, c.getInt("stems-per-patch", 18));
        maxStage = Math.max(1, c.getInt("max-stage", 3));
        growSeconds = Math.max(5, c.getInt("grow-seconds", 20));
        waterRange = Math.max(1, c.getInt("water-range", 2));
    }

    // ------------------------------------------------------------ chunk storage

    @EventHandler
    public void onLoad(ChunkLoadEvent e) {
        if (!enabled) return;
        Chunk chunk = e.getChunk();
        List<Reed> list = new ArrayList<>();
        for (String line : PdcText.read(chunk, reedKey).split("\n")) {
            Reed reed = Reed.from(line);
            if (reed != null) list.add(reed);
        }
        if (list.isEmpty() && !chunk.getPersistentDataContainer().has(genKey, PersistentDataType.BYTE)) {
            generate(chunk, list);
            chunk.getPersistentDataContainer().set(genKey, PersistentDataType.BYTE, (byte) 1);
            save(chunk, list);
        }
        fields.put(chunk, list);
        List<ItemDisplay> spawned = new ArrayList<>();
        for (Reed reed : list) {
            ItemDisplay d = spawn(chunk.getWorld(), reed);
            if (d != null) spawned.add(d);
        }
        displays.put(chunk, spawned);
    }

    /** Re-read PDC and respawn displays for an already-loaded chunk (used by /sw reload). */
    void reloadChunk(Chunk chunk) {
        if (!enabled) return;
        List<Reed> list = new ArrayList<>();
        for (String line : PdcText.read(chunk, reedKey).split("\n")) {
            Reed reed = Reed.from(line);
            if (reed != null) list.add(reed);
        }
        fields.put(chunk, list);
        List<ItemDisplay> spawned = new ArrayList<>();
        for (Reed reed : list) {
            ItemDisplay d = spawn(chunk.getWorld(), reed);
            if (d != null) spawned.add(d);
        }
        displays.put(chunk, spawned);
    }

    @EventHandler
    public void onUnload(ChunkUnloadEvent e) {
        Chunk chunk = e.getChunk();
        for (ItemDisplay d : displays.remove(chunk)) d.remove();
        fields.remove(chunk);
    }

    private void unloadAll() {
        for (List<ItemDisplay> list : displays.values()) for (ItemDisplay d : list) d.remove();
        displays.clear();
        fields.clear();
    }

    private void save(Chunk chunk, List<Reed> list) {
        StringBuilder sb = new StringBuilder();
        for (Reed reed : list) sb.append(reed.line()).append('\n');
        PdcText.write(chunk, reedKey, sb.toString().trim());
    }

    private ItemDisplay spawn(World world, Reed reed) {
        if (!world.isChunkLoaded(reed.x >> 4, reed.z >> 4)) return null;
        return world.spawn(
                new org.bukkit.Location(world, reed.x + 0.5, reed.y + 0.5, reed.z + 0.5),
                ItemDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setItemStack(plugin.items().displayItem("sw_reed_stage" + reed.stage()));
                    e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    e.setViewRange(plugin.settings().viewRange);
                    e.setInterpolationDuration(0);
                    e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
                });
    }

    // ------------------------------------------------------------ world generation

    private void generate(Chunk chunk, List<Reed> out) {
        World world = chunk.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int p = 0; p < patches; p++) {
            int wx = chunk.getX() * 16 + 2 + r.nextInt(12);
            int wz = chunk.getZ() * 16 + 2 + r.nextInt(12);
            int y = world.getHighestBlockYAt(wx, wz);
            Block ground = world.getBlockAt(wx, y, wz);
            if (!GROUND.contains(ground.getType()) || !nearWater(ground)) continue;
            int baseY = y + 1;
            int count = Math.min(stems, 8 + r.nextInt(Math.max(1, stems - 8)));
            for (int i = 0; i < count; i++) {
                int x = wx + r.nextInt(5) - 2, z = wz + r.nextInt(5) - 2;
                int top = world.getHighestBlockYAt(x, z) + 1;
                Block b = world.getBlockAt(x, top, z);
                if (!GROUND.contains(world.getBlockAt(x, top - 1, z).getType()) || !nearWater(b) || maxStage == 0) continue;
                b.setType(Material.STRUCTURE_VOID, false);
                out.add(new Reed(b.getX(), b.getY(), b.getZ(), 1 + r.nextInt(maxStage)));
            }
        }
    }

    private boolean nearWater(Block b) {
        World w = b.getWorld();
        for (int dx = -waterRange; dx <= waterRange; dx++) {
            for (int dz = -waterRange; dz <= waterRange; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (w.getBlockAt(b.getX() + dx, b.getY() + dy, b.getZ() + dz).getType() == Material.WATER) return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------ growth and use

    void tick(long tick) {
        if (!enabled || !growEnabled || tick % (growSeconds * 20L) != 0) return;
        for (var entry : fields.entrySet()) {
            Chunk chunk = entry.getKey();
            if (!chunk.isLoaded()) continue;
            List<Reed> list = entry.getValue();
            boolean changed = false;
            for (int i = 0; i < list.size(); i++) {
                Reed reed = list.get(i);
                if (reed.stage() >= maxStage) continue;
                Block b = chunk.getWorld().getBlockAt(reed.x(), reed.y(), reed.z());
                if (b.getType() != Material.STRUCTURE_VOID || !nearWater(b)) continue;
                Reed grown = new Reed(reed.x(), reed.y(), reed.z(), reed.stage() + 1);
                list.set(i, grown);
                ItemDisplay d = displays.get(chunk) == null || i >= displays.get(chunk).size() ? null : displays.get(chunk).get(i);
                if (d != null) d.setItemStack(plugin.items().displayItem("sw_reed_stage" + grown.stage()));
                changed = true;
            }
            if (changed) save(chunk, list);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (!enabled || e.getClickedBlock() == null || e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = e.getClickedBlock();
        if (clicked.getType() != Material.STRUCTURE_VOID) {
            if (plugin.items().materialOf(e.getItem()) == MaterialType.REED) {
                plant(e.getPlayer(), clicked, e.getItem());
                e.setCancelled(true);
            }
            return;
        }
        Chunk chunk = clicked.getChunk();
        List<Reed> list = fields.get(chunk);
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) {
            Reed reed = list.get(i);
            if (reed.x() != clicked.getX() || reed.y() != clicked.getY() || reed.z() != clicked.getZ()) continue;
            Player p = e.getPlayer();
            if (p.getGameMode() == GameMode.CREATIVE) return;
            list.remove(i);
            List<ItemDisplay> ds = displays.get(chunk);
            if (ds != null && i < ds.size()) ds.remove(i).remove();
            save(chunk, list);
            clicked.setType(Material.AIR, false);
            clicked.getWorld().dropItemNaturally(clicked.getLocation().add(0.5, 0.5, 0.5),
                    plugin.items().createMaterial(MaterialType.REED, reed.stage() + 1));
            e.setCancelled(true);
            return;
        }
    }

    /** Plant a reed on damp ground near water (right-click with the reed item). */
    void plant(Player p, Block ground, ItemStack item) {
        if (!enabled || plugin.items().materialOf(item) != MaterialType.REED) return;
        if (!GROUND.contains(ground.getType()) || !nearWater(ground)) return;
        Block above = ground.getRelative(BlockFace.UP);
        if (above.getType() != Material.AIR) return;
        Chunk chunk = ground.getChunk();
        List<Reed> list = fields.computeIfAbsent(chunk, c -> new ArrayList<>());
        Reed reed = new Reed(above.getX(), above.getY(), above.getZ(), 1);
        above.setType(Material.STRUCTURE_VOID, false);
        list.add(reed);
        displays.computeIfAbsent(chunk, c -> new ArrayList<>()).add(spawn(chunk.getWorld(), reed));
        save(chunk, list);
        if (p.getGameMode() != GameMode.CREATIVE) item.setAmount(item.getAmount() - 1);
    }
}
