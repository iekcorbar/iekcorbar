package com.iekcorbar.relics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Relics: placeable props from the lore of Iekcorbar. Collection 1,
 * "Shoutlander's Shadow" (Halloween 2026), uses only the known history of the
 * Story Room lore (Base): Shoutlander laid the world waste, his creatures stayed
 * among the ruins, the First Settlement was destroyed and its survivors fled to
 * the Guild. Nothing that later chapters are meant to reveal is hinted at.
 */
public final class RelicsPlugin extends JavaPlugin implements TabExecutor {
    /** Our own protection probe - ignored by our break handler. */
    static final class ProbeBreakEvent extends BlockBreakEvent {
        ProbeBreakEvent(Block block, Player player) {
            super(block, player);
        }
    }

    long tick;
    /** Time zone for Advent, the advent calendar and the New Year countdown (config: timezone). */
    static java.time.ZoneId zone = java.time.ZoneId.systemDefault();

    /**
     * 0.7.11 (owner): NO relic is craftable any more - every relic is crate/event stock.
     * Hard-coded on purpose: an old server config.yml with crafting.<id>: true would otherwise
     * re-enable a recipe after an update. To re-enable one later, add an explicit exception here.
     * 0.7.15 (owner): all gingerbread is craftable, so the Cookie Plate and Gingerbread House
     * are now explicit exceptions; every other relic stays crate/event/staff only.
     */
    boolean craftable(RelicType t) {
        return t == RelicType.COOKIE_PLATE || t == RelicType.GINGERBREAD_HOUSE;
    }

    // ------------------------------------------------------------ shop crates (0.5.0)

    /** crates.yml in the plugin folder (bundled default; saveResource on first start). */
    YamlConfiguration crateConfig() {
        return YamlConfiguration.loadConfiguration(new File(getDataFolder(), "crates.yml"));
    }

    /** Who already opened the once-per-player crates (crates-used.yml, own file: keeps config.yml's comments). */
    private YamlConfiguration usedC;

    private YamlConfiguration usedConfig() {
        if (usedC == null) usedC = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "crates-used.yml"));
        return usedC;
    }

    /** One 'items:' entry of crates.yml -> the items it hands out. cmd: entries dispatch and hand nothing back. */
    ItemStack[] crateItems(String entry, Player target) {
        String[] p = entry.toLowerCase(Locale.ROOT).split(":");
        switch (p[0]) {
            case "relic" -> {
                String rid = p.length > 1 ? p[1] : "";
                boolean bless = rid.endsWith("_blessed");           // relic:blood_token_blessed (0.6.0)
                if (bless) rid = rid.substring(0, rid.length() - "_blessed".length());
                RelicType t = RelicType.byId(rid);
                return t == null ? new ItemStack[0] : new ItemStack[]{relics.item(t, 1, bless)};
            }
            case "chance" -> {                                       // chance:<0..1>:<entry> - one roll per opening
                double pr;
                try {
                    pr = p.length > 1 ? Double.parseDouble(p[1]) : 0;
                } catch (NumberFormatException e) {
                    return new ItemStack[0];
                }
                if (java.util.concurrent.ThreadLocalRandom.current().nextDouble() >= pr) return new ItemStack[0];
                return crateItems(String.join(":", java.util.Arrays.copyOfRange(p, 2, p.length)), target);
            }
            case "cmd" -> {                                          // cmd:<console command with {player}> - the MMOItems/TechCore seam (0.7.9)
                if (target == null) return new ItemStack[0];
                String cmd = entry.trim().substring(entry.toLowerCase(Locale.ROOT).indexOf(':') + 1).trim();
                org.bukkit.Bukkit.dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), cmd.replace("{player}", target.getName()));
                return new ItemStack[0];
            }
            case "disc" -> {
                Discs.Disc d = discs.byId(p.length > 1 ? p[1] : "");
                return d == null ? new ItemStack[0] : new ItemStack[]{discs.item(d)};
            }
            case "random" -> {
                var rnd = java.util.concurrent.ThreadLocalRandom.current();
                if (p.length > 1 && p[1].equals("disc")) {          // one random shop-only disc
                    List<Discs.Disc> pool = new ArrayList<>();
                    for (Discs.Disc d : discs.discs.values()) if (d.recipe() == null) pool.add(d);
                    return pool.isEmpty() ? new ItemStack[0] : new ItemStack[]{discs.item(pool.get(rnd.nextInt(pool.size())))};
                }
                // random:relic[:COLLECTION|any] - one random relic from the shop-only stock.
                // "any" = literally every relic (0.7.11: nothing is craftable, so every
                // relic must be win-able) except the Game Night collection, which stays
                // exclusive to the key-crate.
                List<RelicType> pool = new ArrayList<>();
                boolean any = p.length > 2 && p[2].equalsIgnoreCase("any");
                for (RelicType t : RelicType.values()) {
                    if (!any && !randomStock(t)) continue;
                    if (any && t.collection == RelicType.Collection.GAMENIGHT) continue;
                    if (p.length > 2 && !any && !t.collection.name().equalsIgnoreCase(p[2])) continue;
                    pool.add(t);
                }
                return pool.isEmpty() ? new ItemStack[0] : new ItemStack[]{relics.item(pool.get(rnd.nextInt(pool.size())), 1)};
            }
            default -> { }
        }
        return new ItemStack[0];
    }

    /**
     * Relic stock that random draws may hand out (0.7.9 shared by crateItems and GameNight):
     * shop-only (not craftable), never the window-locked ones (gifts, calendar, egg, boards),
     * never the Blood Token (its own crate line) and never the Game Night collection -
     * the winner's prizes and crate itself stay off the shop's random shelves.
     */
    boolean randomStock(RelicType t) {
        // The two gingerbread relics are craftable since 0.7.15, but keep their old
        // crate stock too - making them craftable should not remove them from draws.
        return (!craftable(t) || t == RelicType.COOKIE_PLATE || t == RelicType.GINGERBREAD_HOUSE)
                && t.use != RelicType.Use.GIFT && t.use != RelicType.Use.CALENDAR
                && t != RelicType.EASTER_EGG && t != RelicType.COUNTDOWN_BOARD && t != RelicType.BLOOD_TOKEN
                && t.collection != RelicType.Collection.GAMENIGHT;
    }

    // ------------------------------------------------------------ Game Night winner crate (0.7.9)

    /** Prize keys this player already drew on a Game Night (crates-used.yml, "gamenight.won.<uuid>"). */
    List<String> wonPrizes(Player p) {
        return usedConfig().getStringList("gamenight.won." + p.getUniqueId());
    }

    void recordWon(Player p, String key) {
        String path = "gamenight.won." + p.getUniqueId();
        List<String> won = usedConfig().getStringList(path);
        if (!won.contains(key)) won.add(key);
        usedConfig().set(path, won);
        try {
            usedConfig().save(new File(getDataFolder(), "crates-used.yml"));
        } catch (Exception e) {
            getLogger().warning("Could not save crates-used.yml: " + e.getMessage());
        }
    }

    static String titleize(String id) {
        StringBuilder sb = new StringBuilder();
        for (String w : id.split("_")) sb.append(sb.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return sb.toString();
    }
    private Relics relics;
    private RelicsMenu menu;
    private RelicGuide guide;

    RelicGuide guide() {
        return guide;
    }

    RelicsMenu menu() {
        return menu;
    }
    private Treats treats;
    private Discs discs;
    private Adv adv;
    private GameNight gameNight;
    private GingerbreadArmorRecipes gingerbreadArmor;

    GameNight gameNight() {
        return gameNight;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "crates.yml").exists()) saveResource("crates.yml", false);
        try {
            zone = java.time.ZoneId.of(getConfig().getString("timezone", "Europe/Amsterdam"));
        } catch (Exception e) {
            getLogger().warning("Unknown timezone '" + getConfig().getString("timezone") + "' - using the server's own (" + zone + ").");
        }
        treats = new Treats(this);
        relics = new Relics(this);
        getServer().getPluginManager().registerEvents(relics, this);
        menu = new RelicsMenu(this, relics);
        getServer().getPluginManager().registerEvents(menu, this);
        guide = new RelicGuide(this);
        getServer().getPluginManager().registerEvents(guide, this);
        getServer().getPluginManager().registerEvents(treats, this);
        getServer().getPluginManager().registerEvents(relics.jukebox(), this);
        getServer().getPluginManager().registerEvents(relics.giftBoxes(), this);
        getServer().getPluginManager().registerEvents(relics.hangings(), this);
        relics.registerRecipes();
        // The MMOItems gingerbread armour (2018 Xmas set) is crafted in a normal
        // table too - registrations live in our plugin, the items stay MMOItems.
        gingerbreadArmor = new GingerbreadArmorRecipes(this);
        gingerbreadArmor.register();
        discs = new Discs(this);
        getServer().getPluginManager().registerEvents(discs, this);
        discs.registerRecipes();
        discs.installDatapack();
        gameNight = new GameNight(this);
        adv = Achievements.create(this);
        adv.start();
        getServer().getServicesManager().register(java.util.function.Supplier.class, new ZukanData(this, relics), this, org.bukkit.plugin.ServicePriority.Normal); // recipe viewer (Zukan)
        getServer().getServicesManager().register(java.util.function.BiFunction.class,
                (java.util.function.BiFunction<org.bukkit.Location, Double, java.util.List<org.bukkit.Location>>) (from, r) -> relics.nestsNear(from, r),
                this, org.bukkit.plugin.ServicePriority.Normal);   // Wildlife: where are the dragon nests?
        getCommand("relics").setExecutor(this);
        getCommand("relics").setTabCompleter(this);
        getServer().getScheduler().runTask(this, () -> {
            for (World w : getServer().getWorlds()) for (Chunk c : w.getLoadedChunks()) relics.loadChunk(c);
        });
        getServer().getScheduler().runTaskTimer(this, () -> {
            tick += 10;
            relics.tick(tick);
            if (tick % 20 == 0) relics.newYearTick();
        }, 10L, 10L);
        getLogger().info("Relics enabled (" + RelicType.values().length + " relics).");
    }

    @Override
    public void onDisable() {
        if (relics != null && !getServer().isStopping()) relics.removeAllDisplays(); // vanish with the server anyway
        if (discs != null && !getServer().isStopping()) discs.unregisterRecipes();
        if (gingerbreadArmor != null && !getServer().isStopping()) gingerbreadArmor.unregister();
    }

    Adv adv() {
        return adv;
    }

    Relics relics() {
        return relics;
    }

    Treats treats() {
        return treats;
    }

    GingerbreadArmorRecipes gingerbreadArmor() {
        return gingerbreadArmor;
    }

    Discs discs() {
        return discs;
    }

    /**
     * Hand out one reward spec to a player: "money:&lt;amount&gt;" deposits into the Vault wallet
     * (reflection, same trick as Gouw - fails soft when no economy plugin is present), anything
     * else is an item spec (see {@link #reward}) added to the inventory, dropping the overflow.
     */
    boolean give(Player p, String spec) {
        String s = spec == null ? "" : spec.trim();
        if (s.toLowerCase(Locale.ROOT).startsWith("money:")) {
            try {
                double amount = Double.parseDouble(s.substring(6).trim());
                Object eco = economy();
                if (eco == null) {
                    getLogger().warning("money: reward but no Vault economy on the server - skipped");
                    return false;
                }
                Object r = economyInterface(eco).getMethod("depositPlayer", org.bukkit.OfflinePlayer.class, double.class).invoke(eco, p, amount);
                if (!(boolean) r.getClass().getMethod("transactionSuccess").invoke(r)) return false;
                p.sendMessage(Component.text("+" + (amount == Math.rint(amount) ? (long) amount : amount) + " in your wallet!", NamedTextColor.GOLD));
                return true;
            } catch (NumberFormatException | ReflectiveOperationException bad) {
                getLogger().warning("Bad money reward in config: '" + spec + "' - skipped");
                return false;
            }
        }
        ItemStack it = reward(s);
        if (it == null) return false;
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        return true;
    }

    private static Object economy() {
        try {
            Class<?> c = Class.forName("net.milkbowl.vault.economy.Economy");
            var rsp = Bukkit.getServicesManager().getRegistration(c);
            return rsp == null ? null : rsp.getProvider();
        } catch (ClassNotFoundException ex) {
            return null;
        }
    }

    /** Vault proxies the provider behind its own class - the Economy methods live on the interface. */
    private static Class<?> economyInterface(Object eco) throws ClassNotFoundException {
        for (Class<?> c = eco.getClass(); c != null; c = c.getSuperclass())
            for (Class<?> i : c.getInterfaces())
                if (i.getName().equals("net.milkbowl.vault.economy.Economy")) return i;
        return eco.getClass();
    }

    /** An item spec from the config: "relics:&lt;relic or treat id&gt; [amount]" or "&lt;MATERIAL&gt; [amount]". */
    org.bukkit.inventory.ItemStack reward(String spec) {
        String[] p = spec.trim().split("\\s+");
        int n = 1;
        if (p.length > 1)
            // config is hand-edited: one typo'd amount used to throw right out of the middle of
            // an advent-calendar/interaction handler (audit 10-11) - warn and skip instead
            try { n = Math.max(1, Integer.parseInt(p[1])); }
            catch (NumberFormatException bad) {
                getLogger().warning("Bad reward amount in config: '" + spec + "' - skipped");
                return null;
            }
        String id = p[0].toLowerCase(Locale.ROOT);
        if (id.startsWith("relics:")) {
            RelicType r = RelicType.byId(id.substring(7));
            if (r != null) return relics.item(r, n);
            for (Treats.Treat t : Treats.Treat.values()) if (t.id().equals(id.substring(7))) return treats.item(t, n);
            return null;
        }
        org.bukkit.Material m = org.bukkit.Material.matchMaterial(p[0]);
        return m == null ? null : new org.bukkit.inventory.ItemStack(m, n);
    }

    boolean canBreak(Player p, Block b) {
        ProbeBreakEvent ev = new ProbeBreakEvent(b, p);
        getServer().getPluginManager().callEvent(ev);
        return !ev.isCancelled();
    }

    /** Staff permission check with the standard message. */
    private boolean denied(CommandSender s, String permission) {
        if (s.hasPermission(permission)) return false;
        s.sendMessage(Component.text("You don't have permission for that.", NamedTextColor.RED));
        return true;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if ((a.length == 0 || a[0].equalsIgnoreCase("menu")) && s instanceof Player mp) {
            menu.open(mp);
            return true;
        }
        String sub = a.length == 0 ? "list" : a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("guide")) {
            Player target = a.length > 1 && s.hasPermission("relics.give") ? Bukkit.getPlayerExact(a[1]) : s instanceof Player self ? self : null;
            if (target == null) {
                s.sendMessage(Component.text("/" + label + " guide" + (s.hasPermission("relics.give") ? " [player]" : ""), NamedTextColor.RED));
                return true;
            }
            for (ItemStack left : target.getInventory().addItem(guide.item()).values()) target.getWorld().dropItemNaturally(target.getLocation(), left);
            target.sendMessage(Component.text("Collector's Guide received - right-click it to read. You can also craft one: book + ink sac + feather.", NamedTextColor.GOLD));
            return true;
        }
        if (sub.equals("giveall")) {
            if (denied(s, "relics.give")) return true;
            Player target = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player self ? self : null;
            if (target == null) {
                s.sendMessage(Component.text("/" + label + " giveall [player]", NamedTextColor.RED));
                return true;
            }
            int n = GiveAll.give(target, new ZukanData(this, relics), "Relics");
            s.sendMessage(Component.text("Gave " + n + " relics and treats to " + target.getName() + ".", NamedTextColor.GREEN));
            return true;
        }
        if (sub.equals("disc")) {
            String what = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "list";
            if (what.equals("give")) {
                if (denied(s, "relics.give")) return true;
                Player t = a.length > 2 ? Bukkit.getPlayerExact(a[2]) : s instanceof Player self ? self : null;
                String id = a.length > 3 ? a[3] : "all";
                if (t == null || (!id.equalsIgnoreCase("all") && discs.byId(id) == null)) {
                    s.sendMessage(Component.text("/" + label + " disc give <player> <disc|all>", NamedTextColor.RED));
                    return true;
                }
                int n = 0;
                for (Discs.Disc d : discs.discs.values()) if (id.equalsIgnoreCase("all") || d.id().equalsIgnoreCase(id)) {
                    n++;
                    for (var left : t.getInventory().addItem(discs.item(d)).values()) t.getWorld().dropItemNaturally(t.getLocation(), left);
                }
                s.sendMessage(Component.text("Gave " + n + " music disc(s) to " + t.getName() + ".", NamedTextColor.GREEN));
                return true;
            }
            s.sendMessage(Component.text("Music discs (play them in a jukebox)", NamedTextColor.GOLD));
            for (Discs.Disc d : discs.discs.values())
                s.sendMessage(Component.text(" - " + d.title(), NamedTextColor.GRAY).append(Component.text("  " + d.id() + ", " + d.seconds() + " s"
                        + (d.recipe() == null ? "" : ", craft: note block + paper + black dye + " + d.recipe().name().toLowerCase(Locale.ROOT).replace('_', ' ')), NamedTextColor.DARK_GRAY)));
            s.sendMessage(Component.text("Staff: /" + label + " disc give <player> <disc|all>", NamedTextColor.DARK_GRAY));
            return true;
        }
        if (sub.equals("remove")) {
            if (denied(s, "relics.build")) return true;
            if (!(s instanceof Player self)) {
                s.sendMessage("Players only.");
                return true;
            }
            if (a.length > 1 && a[1].equalsIgnoreCase("target")) {   // the classic staff chore: remove the one thing across the street
                Relics.Relic r = relics.lookingAt(self, 24);
                if (r == null) {
                    s.sendMessage(Component.text("You are not looking at a relic (within 24 blocks).", NamedTextColor.GRAY));
                    return true;
                }
                relics.breakRelic(r, true);
                s.sendMessage(Component.text("Removed " + r.type.displayName + " at " + r.x + ", " + r.y + ", " + r.z + " (dropped as an item).", NamedTextColor.GREEN));
                return true;
            }
            double radius = 3;
            try {
                if (a.length > 1) radius = Math.max(1, Math.min(10, Double.parseDouble(a[1])));
            } catch (NumberFormatException ignored) { }
            int n = relics.removeNear(self.getLocation(), radius);
            s.sendMessage(Component.text("Removed " + n + " relic(s) within " + (int) radius + " blocks.", n > 0 ? NamedTextColor.GREEN : NamedTextColor.GRAY));
            return true;
        }
        if (sub.equals("random")) {
            if (denied(s, "relics.give")) return true;
            Player target = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player p ? p : null;
            if (target == null) {
                s.sendMessage(Component.text("Player not found: " + a[1], NamedTextColor.RED));
                return true;
            }
            String tier = a.length > 2 ? a[2].toLowerCase(Locale.ROOT) : "common";
            List<String> ids = getConfig().getStringList("random." + tier);
            if (ids.isEmpty()) ids = getConfig().getStringList("random.common");
            List<RelicType> pool = new ArrayList<>();
            for (String id : ids) {
                RelicType t = RelicType.byId(id);
                // windowed and staff-y items never come out of a dip
                if (t != null && t.use != RelicType.Use.GIFT && t.use != RelicType.Use.CALENDAR
                        && t != RelicType.EASTER_EGG && t != RelicType.COUNTDOWN_BOARD) pool.add(t);
            }
            if (pool.isEmpty()) {
                s.sendMessage(Component.text("No relics configured for tier '" + tier + "' (config: random.).", NamedTextColor.RED));
                return true;
            }
            RelicType pick = pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
            for (var left : target.getInventory().addItem(relics.item(pick, 1)).values()) target.getWorld().dropItemNaturally(target.getLocation(), left);
            s.sendMessage(Component.text("Rolled " + pick.displayName + " (" + tier + ") for " + target.getName() + ".", NamedTextColor.GREEN));
            target.sendMessage(Component.text("Lucky dip: a " + pick.displayName + " falls into your bag!", NamedTextColor.GOLD));
            target.playSound(target.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            return true;
        }
        // ---------------------------------------------------------------- shop crates (0.5.0)
        // /relics crate <player> <naam> - bundles uit crates.yml. De site-shop levert
        // kits met give_command "relics crate {player} <naam>"; één commando, geen
        // lange ;;-chains (give_command is maar 255 karakters).
        if (sub.equals("crate")) {
            if (denied(s, "relics.give")) return true;
            Player target = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player self ? self : null;
            YamlConfiguration c = crateConfig();
            String id = a.length > 2 ? a[2].toLowerCase(Locale.ROOT) : "";
            ConfigurationSection cr = id.isEmpty() ? null : c.getConfigurationSection(id);
            if (target == null || cr == null) {
                s.sendMessage(Component.text("usage: /" + label + " crate <player> <" + String.join("|", c.getKeys(false)) + ">", NamedTextColor.RED));
                return true;
            }
            String title = cr.getString("title", titleize(id));
            boolean once = cr.getBoolean("once", false);
            YamlConfiguration used = usedConfig();
            if (once && used.getStringList("opened." + id).contains(target.getUniqueId().toString())) {
                s.sendMessage(Component.text(target.getName() + " already opened the " + title + " - this one is once per player.", NamedTextColor.YELLOW));
                target.sendMessage(Component.text("You already opened this " + title + " - one collection per soul.", NamedTextColor.YELLOW));
                return true;
            }
            int n = 0;
            for (String entry : cr.getStringList("items"))
                for (ItemStack it : crateItems(entry, target)) {
                    n++;
                    for (var left : target.getInventory().addItem(it).values())
                        target.getWorld().dropItemNaturally(target.getLocation(), left);
                }
            if (once) {
                List<String> owners = used.getStringList("opened." + id);
                owners.add(target.getUniqueId().toString());
                used.set("opened." + id, owners);
                try {
                    used.save(new File(getDataFolder(), "crates-used.yml"));
                } catch (Exception e) {
                    getLogger().warning("Could not save crates-used.yml: " + e.getMessage());
                }
            }
            s.sendMessage(Component.text("Opened " + title + " for " + target.getName() + ": " + n + " item(s).", NamedTextColor.GREEN));
            target.sendMessage(Component.text("The " + title + " falls open at your feet!", NamedTextColor.GOLD));
            target.playSound(target.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
            target.getWorld().spawnParticle(Particle.FIREWORK, target.getLocation().add(0, 1.2, 0), 30, 0.4, 0.4, 0.4, 0.1);
            return true;
        }
        if (sub.equals("token")) {                                  // 0.6.0: mint the crimson coin
            if (denied(s, "relics.give")) return true;
            Player target = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player who ? who : null;
            if (target == null) {
                s.sendMessage(Component.text("usage: /" + label + " token [player]", NamedTextColor.RED));
                return true;
            }
            boolean bless = BloodMoon.isBloodMoon(this, target.getWorld());
            ItemStack it = relics.item(RelicType.BLOOD_TOKEN, 1, bless);
            for (var left : target.getInventory().addItem(it).values())
                target.getWorld().dropItemNaturally(target.getLocation(), left);
            s.sendMessage(Component.text((bless ? "Blessed" : "Plain") + " Blood Token -> " + target.getName()
                    + (bless ? " - the moon is up." : " - the moon is not up."), bless ? NamedTextColor.GOLD : NamedTextColor.GREEN));
            return true;
        }
        if (sub.equals("protect")) {
            if (denied(s, "relics.admin")) return true;            if (!(s instanceof Player self)) {
                s.sendMessage("Players only.");
                return true;
            }
            Relics.Relic r = relics.lookingAt(self, 24);
            if (r == null) {
                s.sendMessage(Component.text("You are not looking at a relic (within 24 blocks).", NamedTextColor.GRAY));
                return true;
            }
            r.staffPlaced = a.length == 1 || !a[1].equalsIgnoreCase("off");
            relics.save(r);
            s.sendMessage(Component.text(r.type.displayName + (r.staffPlaced ? " is now staff-protected - players cannot break it." : " is breakable again (by whoever placed it)."),
                    r.staffPlaced ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
            return true;
        }
        if (sub.equals("where")) {
            if (denied(s, "relics.build")) return true;
            Player target = s instanceof Player self ? self : null;
            int from = 1;
            if (a.length > 1) {
                Player t2 = Bukkit.getPlayerExact(a[1]);
                if (t2 != null) {
                    target = t2;
                    from = 2;
                }
            }
            if (target == null) {
                s.sendMessage(Component.text("/" + label + " where <player> [radius]", NamedTextColor.RED));
                return true;
            }
            double radius = 48;
            try {
                if (a.length > from) radius = Math.max(2, Math.min(256, Double.parseDouble(a[from])));
            } catch (NumberFormatException ignored) { }
            List<Relics.Relic> found = relics.near(target.getLocation(), radius);
            s.sendMessage(Component.text("Relics within " + (int) radius + " blocks of " + target.getName() + ": " + found.size(), NamedTextColor.GOLD));
            int shown = 0;
            for (Relics.Relic r : found) {
                if (shown == 40) {
                    s.sendMessage(Component.text("  ... and " + (found.size() - shown) + " more (smaller radius shows less).", NamedTextColor.GRAY));
                    break;
                }
                shown++;
                Component line = Component.text(" " + r.type.displayName + " ", NamedTextColor.YELLOW)
                        .append(Component.text(r.world.getName() + " " + r.x + ", " + r.y + ", " + r.z + " (" + r.mount + ") - "
                                + (int) Math.round(r.center().distance(target.getLocation())) + " blocks", NamedTextColor.GRAY));
                if (r.owner != null) line = line.append(Component.text(" - by " + Bukkit.getOfflinePlayer(r.owner).getName(), NamedTextColor.DARK_GRAY));
                if (r.type == RelicType.GIFT_BOX) line = line.append(Component.text("  [" + Gifts.status(r) + "]", NamedTextColor.LIGHT_PURPLE));
                s.sendMessage(line);
            }
            return true;
        }
        if (sub.equals("info")) {
            if (denied(s, "relics.build")) return true;
            if (!(s instanceof Player self)) {
                s.sendMessage("Players only.");
                return true;
            }
            Relics.Relic r = relics.lookingAt(self, 24);
            if (r == null) {
                s.sendMessage(Component.text("You are not looking at a relic (within 24 blocks).", NamedTextColor.GRAY));
                return true;
            }
            s.sendMessage(Component.text(r.type.displayName, NamedTextColor.GOLD)
                    .append(Component.text("  " + r.type.id() + "  (" + r.type.collection.title + ")", NamedTextColor.GRAY)));
            s.sendMessage(Component.text(" " + r.world.getName() + " " + r.x + ", " + r.y + ", " + r.z
                    + " - " + r.mount + ", facing " + r.facing.name().toLowerCase(Locale.ROOT), NamedTextColor.GRAY));
            if (r.owner != null) s.sendMessage(Component.text(" Placed by " + Bukkit.getOfflinePlayer(r.owner).getName(), NamedTextColor.GRAY));
            if (r.type == RelicType.COUNTDOWN_BOARD) s.sendMessage(Component.text(" Counts down to: " + relics.boards().describeZone(r), NamedTextColor.AQUA));
            if (Jukebox.isMusicProp(r)) s.sendMessage(Component.text(" " + relics.jukebox().state(r), NamedTextColor.AQUA));
            if (r.type == RelicType.GIFT_BOX) s.sendMessage(Component.text(" " + Gifts.status(r), NamedTextColor.LIGHT_PURPLE));
            return true;
        }
        if (sub.equals("board")) {
            if (denied(s, "relics.build")) return true;
            String what = a.length > 1 ? a[1] : "list";
            if (what.equalsIgnoreCase("list")) {
                List<Relics.Relic> bs = new ArrayList<>();
                for (Relics.Relic r : relics.all()) if (r.type == RelicType.COUNTDOWN_BOARD) bs.add(r);
                s.sendMessage(Component.text("Countdown boards: " + bs.size(), NamedTextColor.GOLD));
                for (Relics.Relic r : bs)
                    s.sendMessage(Component.text(" " + r.world.getName() + " " + r.x + ", " + r.y + ", " + r.z + " - ", NamedTextColor.YELLOW)
                            .append(Component.text(relics.boards().describeZone(r), NamedTextColor.GRAY)));
                s.sendMessage(Component.text(" Set one: /" + label + " board <world|zone|number> [player] - the board you look at, or else the nearest within 64 blocks.", NamedTextColor.DARK_GRAY));
                return true;
            }
            int z = relics.boards().zoneArg(what);
            if (z < 0) {
                StringBuilder zs = new StringBuilder();
                List<NewYearBoards.Zone> zones = relics.boards().zoneList();
                for (int i = 0; i < zones.size(); i++) zs.append(zs.isEmpty() ? "" : ", ").append(i + 1).append("=").append(zones.get(i).label());
                s.sendMessage(Component.text("Unknown zone '" + what + "'.", NamedTextColor.RED));
                s.sendMessage(Component.text(" Zones: world, " + zs, NamedTextColor.GRAY));
                return true;
            }
            Player target = s instanceof Player self ? self : null;
            if (a.length > 2) {
                Player t2 = Bukkit.getPlayerExact(a[2]);
                if (t2 != null) target = t2;
            }
            if (target == null) {
                s.sendMessage(Component.text("/" + label + " board <world|zone|number> <player>", NamedTextColor.RED));
                return true;
            }
            Relics.Relic r = relics.lookingAt(target, 24);
            if (r == null || r.type != RelicType.COUNTDOWN_BOARD) {
                r = null;
                for (Relics.Relic one : relics.near(target.getLocation(), 64)) if (one.type == RelicType.COUNTDOWN_BOARD) {
                    r = one;
                    break;
                }
            }
            if (r == null) {
                s.sendMessage(Component.text("No countdown board in view or within 64 blocks of " + target.getName() + ".", NamedTextColor.GRAY));
                return true;
            }
            r.count = z;
            r.last = new String[3];
            relics.save(r);
            s.sendMessage(Component.text("Board at " + r.world.getName() + " " + r.x + ", " + r.y + ", " + r.z + " now counts down to ", NamedTextColor.GREEN)
                    .append(Component.text(relics.boards().describeZone(r), NamedTextColor.AQUA)));
            return true;
        }
        if (sub.equals("music")) {
            if (denied(s, "relics.build")) return true;
            if (!(s instanceof Player self)) {
                s.sendMessage("Players only.");
                return true;
            }
            Jukebox jk = relics.jukebox();
            String act = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "list";
            if (act.equals("list")) {
                double radius = 48;
                try {
                    if (a.length > 2) radius = Math.max(2, Math.min(256, Double.parseDouble(a[2])));
                } catch (NumberFormatException ignored) { }
                int n = 0;
                for (Relics.Relic r : relics.near(self.getLocation(), radius)) {
                    if (!Jukebox.isMusicProp(r)) continue;
                    n++;
                    s.sendMessage(Component.text(" " + r.type.displayName + " ", NamedTextColor.YELLOW)
                            .append(Component.text(r.x + ", " + r.y + ", " + r.z + " - " + jk.state(r), NamedTextColor.GRAY)));
                }
                if (n == 0) s.sendMessage(Component.text("No music props within " + (int) radius + " blocks.", NamedTextColor.GRAY));
                else s.sendMessage(Component.text("Look at one and: /" + label + " music <play|pause|skip|shuffle>", NamedTextColor.DARK_GRAY));
                return true;
            }
            Relics.Relic r = relics.lookingAt(self, 24);
            if (r == null || !Jukebox.isMusicProp(r)) {
                s.sendMessage(Component.text("Look at a music prop (music box, harp, xylophone, gramophone).", NamedTextColor.GRAY));
                return true;
            }
            switch (act) {
                case "play" -> {
                    jk.play(r);
                    s.sendMessage(Component.text(r.type.displayName + " - " + jk.state(r), NamedTextColor.GREEN));
                }
                case "pause" -> {
                    jk.stop(r);
                    s.sendMessage(Component.text(r.type.displayName + " - " + jk.state(r), NamedTextColor.GRAY));
                }
                case "skip" -> {
                    jk.skip(r);
                    s.sendMessage(Component.text(r.type.displayName + " - " + jk.state(r), NamedTextColor.GREEN));
                }
                case "shuffle" -> {
                    jk.toggleShuffle(r);
                    s.sendMessage(Component.text(r.type.displayName + " - " + jk.state(r), NamedTextColor.GREEN));
                }
                default -> s.sendMessage(Component.text("/" + label + " music <play|pause|skip|shuffle|list> [radius]", NamedTextColor.RED));
            }
            return true;
        }
        if (sub.equals("gift")) {
            if (denied(s, "relics.build")) return true;
            String what = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "help";
            if (what.equals("find")) {   // every gift box addressed to this player - locked for them, or still being wrapped by them
                Player target = a.length > 2 ? Bukkit.getPlayerExact(a[2]) : s instanceof Player self ? self : null;
                if (target == null) {
                    s.sendMessage(Component.text("/" + label + " gift find <player> [radius]", NamedTextColor.RED));
                    return true;
                }
                double radius = 128;
                try {
                    if (a.length > 3) radius = Math.max(16, Math.min(512, Double.parseDouble(a[3])));
                } catch (NumberFormatException ignored) { }
                UUID t = target.getUniqueId();
                int n = 0;
                for (Relics.Relic r : relics.near(target.getLocation(), radius)) {
                    if (r.type != RelicType.GIFT_BOX) continue;
                    if (!t.equals(r.recipient) && !(!r.locked && t.equals(r.owner))) continue;
                    n++;
                    s.sendMessage(Component.text(" Gift Box ", NamedTextColor.YELLOW)
                            .append(Component.text(r.world.getName() + " " + r.x + ", " + r.y + ", " + r.z + " - " + Gifts.status(r), NamedTextColor.GRAY)));
                }
                if (n == 0) s.sendMessage(Component.text("No gift boxes addressed to " + target.getName() + " within " + (int) radius + " blocks.", NamedTextColor.GRAY));
                return true;
            }
            if (what.equals("rellock")) {   // staff fixes a typo: new recipient, contents untouched, the box stays locked
                if (!(s instanceof Player self)) {
                    s.sendMessage("Players only.");
                    return true;
                }
                if (a.length < 3) {
                    s.sendMessage(Component.text("/" + label + " gift rellock <new recipient>", NamedTextColor.RED));
                    return true;
                }
                Relics.Relic r = relics.lookingAt(self, 24);
                if (r == null || r.type != RelicType.GIFT_BOX) {
                    s.sendMessage(Component.text("Look at a gift box.", NamedTextColor.GRAY));
                    return true;
                }
                if (!r.locked) {
                    s.sendMessage(Component.text("This box is not locked yet - the wrapper is still filling it.", NamedTextColor.GRAY));
                    return true;
                }
                UUID who = Gifts.findByName(a[2]);
                if (who == null) {
                    s.sendMessage(Component.text("No player named '" + a[2] + "' is known to this server.", NamedTextColor.RED));
                    return true;
                }
                if (who.equals(r.owner)) {
                    s.sendMessage(Component.text("A present cannot be locked on the one who wrapped it.", NamedTextColor.RED));
                    return true;
                }
                String was = Gifts.name(r.recipient);
                r.recipient = who;
                relics.save(r);
                s.sendMessage(Component.text("Box at " + r.world.getName() + " " + r.x + ", " + r.y + ", " + r.z
                        + " now locked for " + Gifts.name(who) + " (was " + was + ") - contents untouched.", NamedTextColor.GREEN));
                return true;
            }
            s.sendMessage(Component.text("/" + label + " gift <find <player> [radius] | rellock <new recipient>>", NamedTextColor.RED));
            return true;
        }
        if (sub.equals("secret")) {   // Secret Santa: draw lots among the named players, everyone gets fresh boxes and a private whisper
            if (denied(s, "relics.give")) return true;
            // optional trailing count: "/relics secret <players...> 2" - boxes (and different recipients) per player, default 1
            int count = 1;
            int stop = a.length;
            if (a.length > 1 && a[a.length - 1].matches("\\d{1,2}")) {
                count = Math.max(1, Integer.parseInt(a[a.length - 1]));
                stop = a.length - 1;
            }
            List<Player> players = new ArrayList<>();
            for (int i = 1; i < stop; i++) {
                Player t = Bukkit.getPlayerExact(a[i]);
                if (t == null) {
                    s.sendMessage(Component.text(a[i] + " is not online - Secret Santa hands the boxes out live.", NamedTextColor.RED));
                    return true;
                }
                if (!players.contains(t)) players.add(t);
            }
            if (players.size() < 2) {
                s.sendMessage(Component.text("/" + label + " secret <player> <player> [more...] [boxes-per-player]", NamedTextColor.RED));
                return true;
            }
            if (count > players.size() - 1) {   // you cannot give to more DIFFERENT people than there are others
                s.sendMessage(Component.text("Only " + (players.size() - 1) + " other players to give to - drawing " + (players.size() - 1) + " lots per player instead of " + count + ".", NamedTextColor.YELLOW));
                count = players.size() - 1;
            }
            // Each lot is a fresh derangement (nobody themselves), and no player may draw the same recipient in two lots.
            List<List<Player>> lots = new ArrayList<>();
            for (int l = 0; l < count; l++) {
                List<Player> draw = null;
                for (int attempt = 0; attempt < 100 && draw == null; attempt++) {
                    List<Player> d = new ArrayList<>(players);
                    java.util.Collections.shuffle(d);
                    for (int i = 0; i < players.size(); i++) {   // every fixed point swaps with the next seat
                        if (d.get(i) != players.get(i)) continue;
                        int k = (i + 1) % d.size();
                        Player tmp = d.set(i, d.get(k));
                        d.set(k, tmp);
                    }
                    boolean clash = false;
                    for (List<Player> prev : lots)
                        for (int i = 0; i < players.size() && !clash; i++) if (prev.get(i) == d.get(i)) clash = true;
                    if (!clash) draw = d;
                }
                if (draw == null) {
                    s.sendMessage(Component.text("The draw could not find " + count + " different recipients for everyone this time - run it again.", NamedTextColor.RED));
                    return true;
                }
                lots.add(draw);
            }
            for (int i = 0; i < players.size(); i++) {
                Player giver = players.get(i);
                StringBuilder names = new StringBuilder();
                for (int l = 0; l < count; l++) {
                    ItemStack box = relics.item(RelicType.GIFT_BOX, 1);
                    for (var left : giver.getInventory().addItem(box).values()) giver.getWorld().dropItemNaturally(giver.getLocation(), left);
                    names.append(names.isEmpty() ? "" : (l == count - 1 ? " and " : ", ")).append(lots.get(l).get(i).getName());
                }
                giver.sendMessage(Component.text("Secret Santa: you wrap " + count + " present(s) - one for " + names
                        + (count > 1 ? ", each box locked to a different one of them" : "")
                        + ". Fill a box somewhere, lock it on that name, and only they can open it when the gift window is open ("
                        + relics.giftBoxes().window() + ").", NamedTextColor.GOLD));
                giver.playSound(giver.getLocation(), "minecraft:block.note_block.bell", 1f, 1.2f);
            }
            s.sendMessage(Component.text("Drew " + count + " lot(s) for " + players.size() + " players: everyone got fresh gift boxes and a private whisper of their secret name(s).", NamedTextColor.GREEN));
            return true;
        }
        if (sub.equals("give")) {
            if (denied(s, "relics.give")) return true;
            Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
            if (t != null && a.length > 2 && reward("relics:" + a[2]) != null && RelicType.byId(a[2]) == null) {   // a treat
                t.getInventory().addItem(reward("relics:" + a[2] + " " + (a.length > 3 ? a[3] : "1")));
                s.sendMessage(Component.text("Gave " + a[2] + " to " + t.getName(), NamedTextColor.GREEN));
                return true;
            }
            RelicType r = a.length > 2 ? RelicType.byId(a[2]) : null;
            RelicType.Collection grp = a.length > 2 && r == null ? RelicType.Collection.byId(a[2]) : null;
            if (t != null && grp != null) {
                int count = 0;
                for (RelicType one : RelicType.values()) if (one.collection == grp) {
                    count++;
                    for (var left : t.getInventory().addItem(relics.item(one, 1)).values()) t.getWorld().dropItemNaturally(t.getLocation(), left);
                }
                s.sendMessage(Component.text("Gave " + count + " relics of " + grp.title + " to " + t.getName(), NamedTextColor.GREEN));
                return true;
            }
            if (t == null || (r == null && !(a.length > 2 && a[2].equalsIgnoreCase("all")))) {
                s.sendMessage(Component.text("/" + label + " give <player> <relic|group|all> [amount]", NamedTextColor.RED));
                return true;
            }
            int n = 1;
            try {
                if (a.length > 3) n = Math.max(1, Math.min(64, Integer.parseInt(a[3])));
            } catch (NumberFormatException ignored) { }
            for (RelicType one : r == null ? RelicType.values() : new RelicType[]{r})
                for (var left : t.getInventory().addItem(relics.item(one, n)).values()) t.getWorld().dropItemNaturally(t.getLocation(), left);
            s.sendMessage(Component.text("Gave " + (r == null ? "every relic" : r.displayName) + " to " + t.getName(), NamedTextColor.GREEN));
            return true;
        }
        RelicType.Collection group = a.length > 1 ? RelicType.Collection.byId(a[1]) : sub.equals("list") ? null : RelicType.Collection.byId(sub);
        if (group != null) {
            s.sendMessage(Component.text(group.title + " (" + group.size() + ")", group == RelicType.Collection.SHADOW ? NamedTextColor.DARK_RED : NamedTextColor.GOLD));
            for (RelicType r : RelicType.values()) if (r.collection == group)
                s.sendMessage(Component.text(" - " + r.displayName, NamedTextColor.GRAY).append(Component.text("  " + r.id(), NamedTextColor.DARK_GRAY)));
            s.sendMessage(Component.text("Staff: /" + label + " give <player> " + group.id() + " gives the whole group.", NamedTextColor.DARK_GRAY));
            return true;
        }
        s.sendMessage(Component.text("Relics - groups (click one to see what is in it)", NamedTextColor.GOLD));
        for (RelicType.Collection col : RelicType.Collection.values()) {
            s.sendMessage(Component.text(" " + col.title, col == RelicType.Collection.SHADOW ? NamedTextColor.DARK_RED : NamedTextColor.YELLOW)
                    .append(Component.text("  " + col.size() + " relics", NamedTextColor.GRAY))
                    .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/" + label + " list " + col.id()))
                    .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Component.text("/" + label + " list " + col.id()))));
        }
        StringBuilder food = new StringBuilder();
        for (Treats.Treat t : Treats.Treat.values()) food.append(food.isEmpty() ? "" : ", ").append(t.id());
        s.sendMessage(Component.text(" Treats: " + food, NamedTextColor.GRAY));
        s.sendMessage(Component.text("Craft them (see the recipe book) or get them from staff. Placed: " + relics.count(), NamedTextColor.GRAY));
        s.sendMessage(Component.text("Staff: give, giveall, disc give, remove [target|radius], where [player] [radius], info, board, music, gift find|rellock, secret <players>", NamedTextColor.DARK_GRAY));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 1) {
            for (String v : new String[]{"menu", "guide", "list", "give", "giveall", "random", "crate", "disc", "remove", "protect", "where", "info", "board", "music", "gift", "token", "secret"}) if (v.startsWith(last)) out.add(v);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("crate")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("crate")) {
            for (String k : crateConfig().getKeys(false)) if (k.startsWith(last)) out.add(k);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("remove")) {
            if ("target".startsWith(last)) out.add("target");
        } else if (a.length == 2 && a[0].equalsIgnoreCase("where")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 2 && a[0].equalsIgnoreCase("board")) {
            for (String v : new String[]{"list", "world"}) if (v.startsWith(last)) out.add(v);
            for (NewYearBoards.Zone z : relics.boards().zoneList()) {
                if (z.id().getId().toLowerCase(Locale.ROOT).startsWith(last)) out.add(z.id().getId());
            }
        } else if (a.length == 3 && a[0].equalsIgnoreCase("board") && !a[1].equalsIgnoreCase("list")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 2 && a[0].equalsIgnoreCase("music")) {
            for (String v : new String[]{"list", "play", "pause", "skip", "shuffle"}) if (v.startsWith(last)) out.add(v);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("gift")) {
            for (String v : new String[]{"find", "rellock"}) if (v.startsWith(last)) out.add(v);
        } else if (a.length == 3 && a[0].equalsIgnoreCase("gift") && !a[1].equalsIgnoreCase("help")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length >= 2 && a[0].equalsIgnoreCase("secret")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 2 && a[0].equalsIgnoreCase("list")) {
            for (RelicType.Collection c : RelicType.Collection.values()) if (c.id().startsWith(last)) out.add(c.id());
        } else if (a.length == 2 && a[0].equalsIgnoreCase("disc")) {
            for (String v : new String[]{"list", "give"}) if (v.startsWith(last)) out.add(v);
        } else if (a.length == 3 && a[0].equalsIgnoreCase("disc") && a[1].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 4 && a[0].equalsIgnoreCase("disc") && a[1].equalsIgnoreCase("give")) {
            if ("all".startsWith(last)) out.add("all");
            for (String id : discs.discs.keySet()) if (id.startsWith(last)) out.add(id);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give")) {
            if ("all".startsWith(last)) out.add("all");
            for (RelicType.Collection c : RelicType.Collection.values()) if (c.id().startsWith(last)) out.add(c.id());
            for (RelicType r : RelicType.values()) if (r.id().startsWith(last)) out.add(r.id());
            for (Treats.Treat t : Treats.Treat.values()) if (t.id().startsWith(last)) out.add(t.id());
        }
        return out;
    }
}
