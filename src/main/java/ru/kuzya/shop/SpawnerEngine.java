package ru.kuzya.shop;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Свой «движок» спавнеров. Ванильные спавны отменяются, а мобы появляются по тем же правилам
 * (задержка, радиус, лимит рядом), но БЕЗ ванильных ограничений: не важны свет, время суток и мир.
 * Адские мобы спокойно спавнятся в обычном мире, пиглины не превращаются в зомби-пиглинов.
 */
public final class SpawnerEngine implements Listener {
    private static final class SData {
        String world;
        int x;
        int y;
        int z;
        int timer;
    }

    private static final Set<EntityType> FLYING = Set.of(EntityType.GHAST, EntityType.PHANTOM, EntityType.VEX,
            EntityType.BAT, EntityType.BEE, EntityType.ALLAY, EntityType.PARROT);
    private static final Set<EntityType> AQUATIC = Set.of(EntityType.SQUID, EntityType.GLOW_SQUID,
            EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN, EntityType.COD, EntityType.SALMON,
            EntityType.TROPICAL_FISH, EntityType.PUFFERFISH, EntityType.DOLPHIN, EntityType.AXOLOTL,
            EntityType.TADPOLE);
    /** Враждебные мобы, которым свет не нужен и в ваниле. */
    private static final Set<EntityType> ANY_LIGHT = Set.of(EntityType.BLAZE, EntityType.WITHER_SKELETON,
            EntityType.GHAST, EntityType.MAGMA_CUBE, EntityType.ZOMBIFIED_PIGLIN, EntityType.PIGLIN,
            EntityType.PIGLIN_BRUTE, EntityType.HOGLIN, EntityType.ZOGLIN, EntityType.SHULKER,
            EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN, EntityType.VEX, EntityType.PHANTOM);

    private final KuzyaShop pl;
    private final Map<String, SData> map = new HashMap<>();
    private final Random rnd = new Random();

    public SpawnerEngine(KuzyaShop pl) {
        this.pl = pl;
    }

    private boolean enabled() {
        return pl.getConfig().getBoolean("spawner-engine.enabled", true);
    }

    private int cfg(String key, int def) {
        return pl.getConfig().getInt("spawner-engine." + key, def);
    }

    private static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    private int randomDelay() {
        int min = Math.max(20, cfg("delay-min-ticks", 200));
        int max = Math.max(min, cfg("delay-max-ticks", 800));
        return min + rnd.nextInt(max - min + 1);
    }

    // ---------- Учёт спавнеров ----------

    public void start() {
        for (World w : Bukkit.getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) scan(c);
        }
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 40L, 10L);
    }

    private void scan(Chunk c) {
        for (BlockState st : c.getTileEntities(b -> b.getType() == Material.SPAWNER, false)) add(st.getBlock());
    }

    private void add(Block b) {
        String k = key(b);
        if (map.containsKey(k)) return;
        SData d = new SData();
        d.world = b.getWorld().getName();
        d.x = b.getX();
        d.y = b.getY();
        d.z = b.getZ();
        d.timer = randomDelay();
        map.put(k, d);
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        scan(e.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();
        String w = c.getWorld().getName();
        map.values().removeIf(d -> d.world.equals(w) && (d.x >> 4) == c.getX() && (d.z >> 4) == c.getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() == Material.SPAWNER) add(e.getBlockPlaced());
    }

    /** Ванильные спавны спавнеров отключаем: вместо них работает движок. */
    @EventHandler
    public void onVanilla(SpawnerSpawnEvent e) {
        if (enabled()) e.setCancelled(true);
    }

    // ---------- Тик ----------

    private void tick() {
        if (!enabled()) return;
        int playerRange = cfg("player-range", 16);
        for (Iterator<SData> it = map.values().iterator(); it.hasNext();) {
            SData d = it.next();
            World w = Bukkit.getWorld(d.world);
            if (w == null || !w.isChunkLoaded(d.x >> 4, d.z >> 4)) {
                it.remove();
                continue;
            }
            Block b = w.getBlockAt(d.x, d.y, d.z);
            if (b.getType() != Material.SPAWNER) {
                it.remove();
                continue;
            }
            Location c = b.getLocation().add(0.5, 0.5, 0.5);
            Collection<Player> near = w.getNearbyPlayers(c, playerRange);
            if (near.isEmpty()) continue;
            d.timer -= 10;
            if (d.timer > 0) continue;
            d.timer = randomDelay();
            cycle(b, c);
        }
    }

    private void cycle(Block b, Location c) {
        if (!(b.getState() instanceof CreatureSpawner cs)) return;
        EntityType t = cs.getSpawnedType();
        if (t == null) return;
        World w = b.getWorld();
        boolean enemy = t.getEntityClass() != null && Enemy.class.isAssignableFrom(t.getEntityClass());
        if (enemy && w.getDifficulty() == Difficulty.PEACEFUL) return;
        int max = cfg("max-nearby", 6);
        int count = cfg("spawn-count", 4);
        int have = w.getNearbyEntities(c, 8, 4, 8, e -> e.getType() == t).size();
        for (int i = 0; i < count && have < max; i++) {
            Location l = findSpot(b, t, enemy);
            if (l == null) continue;
            Entity e = w.spawnEntity(l, t);
            if (e == null) continue;
            have++;
            e.getPersistentDataContainer().set(pl.reasonKey(), PersistentDataType.STRING, "SPAWNER");
            setup(e);
            w.spawnParticle(Particle.FLAME, l.clone().add(0, 0.5, 0), 8, 0.25, 0.3, 0.25, 0.01);
        }
    }

    private static int[] size(EntityType t, int slimeSize) {
        switch (t) {
            case GHAST: return new int[] {4, 4};
            case ENDERMAN: return new int[] {1, 3};
            case IRON_GOLEM:
            case RAVAGER:
            case WARDEN: return new int[] {2, 3};
            case SLIME:
            case MAGMA_CUBE: {
                int s = slimeSize >= 4 ? 3 : slimeSize;
                return new int[] {s, s};
            }
            default: return new int[] {1, 2};
        }
    }

    private Location findSpot(Block spawner, EntityType t, boolean enemy) {
        int range = cfg("spawn-range", 4);
        boolean flying = FLYING.contains(t);
        boolean aquatic = AQUATIC.contains(t);
        boolean ignoreLight = pl.getConfig().getBoolean("spawner-engine.ignore-light", true);
        int slimeSize = new int[] {1, 2, 4}[rnd.nextInt(3)];
        int[] sz = size(t, slimeSize);
        for (int attempt = 0; attempt < 12; attempt++) {
            int dx = rnd.nextInt(range * 2 + 1) - range;
            int dz = rnd.nextInt(range * 2 + 1) - range;
            int dy = rnd.nextInt(3) - 1;
            Block base = spawner.getRelative(dx, dy, dz);
            if (!free(base, sz[0], sz[1], aquatic)) continue;
            if (!flying && !aquatic) {
                Block below = base.getRelative(0, -1, 0);
                if (!below.getType().isSolid()) continue;
            }
            if (enemy && !ignoreLight && !ANY_LIGHT.contains(t) && base.getLightLevel() > 7) continue;
            Location l = base.getLocation().add(0.5, 0, 0.5);
            l.setYaw(rnd.nextFloat() * 360f);
            return l;
        }
        return null;
    }

    private boolean free(Block base, int w, int h, boolean aquatic) {
        if (aquatic && base.getType() != Material.WATER) return false;
        int off = (w - 1) / 2;
        for (int x = -off; x <= w - 1 - off; x++) {
            for (int z = -off; z <= w - 1 - off; z++) {
                for (int y = 0; y < h; y++) {
                    Block c = base.getRelative(x, y, z);
                    if (aquatic) {
                        if (!c.isPassable()) return false;
                    } else if (!c.isPassable() || c.isLiquid()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void setup(Entity e) {
        if (e instanceof PiglinAbstract pa) pa.setImmuneToZombification(true);
        if (e instanceof Hoglin hg) hg.setImmuneToZombification(true);
        if (e instanceof Slime sl) sl.setSize(new int[] {1, 2, 4}[rnd.nextInt(3)]);
    }

    public Set<String> tracked() {
        return new HashSet<>(map.keySet());
    }
}
