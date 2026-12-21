package dev.lazyitemdespawn;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Items only age while their chunk ticks entities. A chunk that ticks blocks but not entities
 * keeps its farms producing drops that never despawn. This plugin advances the age of those items.
 */
public final class LazyItemDespawn extends JavaPlugin {
    private static final int PERIOD_TICKS = 20;
    /** Vanilla marker for "never despawns". */
    private static final int INFINITE_LIFETIME = -32768;

    private MethodHandle getHandle;
    private MethodHandle inactiveTick;
    private VarHandle age;
    private VarHandle despawnRate;

    private int lastRun;
    private long despawned;

    @Override
    public void onEnable() {
        try {
            bindServerInternals();
        } catch (ReflectiveOperationException e) {
            getLogger().log(Level.SEVERE, "Unsupported server version, disabling. Nothing was changed.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        lastRun = Bukkit.getCurrentTick();
        getServer().getScheduler().runTaskTimer(this, this::ageItems, PERIOD_TICKS, PERIOD_TICKS);
    }

    @Override
    public void onDisable() {
        if (despawned > 0) getLogger().info("Despawned " + despawned + " items in chunks that do not tick entities.");
    }

    // The Bukkit API can only set an item's age, not read it, so the server's own field is used.
    private void bindServerInternals() throws ReflectiveOperationException {
        Class<?> itemEntity = Class.forName("net.minecraft.world.entity.item.ItemEntity");
        Class<?> craftItem = Class.forName("org.bukkit.craftbukkit.entity.CraftItem");
        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(itemEntity, MethodHandles.lookup());
        age = lookup.findVarHandle(itemEntity, "age", int.class);
        despawnRate = lookup.findVarHandle(itemEntity, "despawnRate", int.class);
        inactiveTick = lookup.findVirtual(itemEntity, "inactiveTick", MethodType.methodType(void.class))
            .asType(MethodType.methodType(void.class, Object.class));
        getHandle = MethodHandles.publicLookup().findVirtual(craftItem, "getHandle", MethodType.methodType(itemEntity))
            .asType(MethodType.methodType(Object.class, Item.class));
    }

    private void ageItems() {
        int now = Bukkit.getCurrentTick();
        int missed = now - lastRun;
        lastRun = now;
        if (!getServer().getServerTickManager().isRunningNormally()) return; // /tick freeze

        for (World world : getServer().getWorlds()) {
            Map<Long, Boolean> blockTickingOnly = new HashMap<>();
            for (Item item : world.getEntitiesByClass(Item.class)) {
                int x = item.getLocation().getBlockX() >> 4;
                int z = item.getLocation().getBlockZ() >> 4;
                if (blockTickingOnly.computeIfAbsent(Chunk.getChunkKey(x, z), k -> ticksBlocksOnly(world, x, z))) {
                    ageItem(item, missed);
                }
            }
        }
    }

    private static boolean ticksBlocksOnly(World world, int x, int z) {
        return world.isChunkLoaded(x, z) && world.getChunkAt(x, z).getLoadLevel() == Chunk.LoadLevel.TICKING;
    }

    private void ageItem(Item item, int ticks) {
        try {
            Object handle = (Object) getHandle.invokeExact(item);
            int current = (int) age.get(handle);
            if (current == INFINITE_LIFETIME) return;
            // The server's own tick adds the last tick and, once due, fires ItemDespawnEvent and removes the item.
            age.set(handle, Math.min(current + ticks - 1, Math.max(current, (int) despawnRate.get(handle) - 1)));
            inactiveTick.invokeExact(handle);
            if (!item.isValid()) despawned++;
        } catch (Throwable t) {
            throw new IllegalStateException("Could not age item " + item.getUniqueId(), t);
        }
    }
}
