package cn.bigblackdog.backpacks.integration;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Fail-closed menu-clock protection. Only the previously verified public,
 * static, read-only bound(ItemStack) entry point is consulted. No other plugin
 * is started, stopped, enabled, or modified.
 */
public final class MenuClockGate {
    private final BooleanSupplier live;
    private final Predicate<ItemStack> bound;

    MenuClockGate(BooleanSupplier live, Predicate<ItemStack> bound) {
        this.live = Objects.requireNonNull(live, "live");
        this.bound = bound;
    }

    static MenuClockGate unavailable() {
        return new MenuClockGate(() -> false, null);
    }

    public static MenuClockGate discover() {
        Plugin source = Bukkit.getPluginManager().getPlugin("DogServerCore");
        Predicate<ItemStack> probe = null;
        if (source != null && source.isEnabled()) {
            try {
                probe = resolvePublic(Class.forName(
                        "cn.dogserver.core.compat.MenuClockUseGuard", false, source.getClass().getClassLoader()));
            } catch (ReflectiveOperationException | LinkageError error) {
                probe = null;
            }
        }
        return new MenuClockGate(
                () -> source != null && source.isEnabled()
                        && Bukkit.getPluginManager().getPlugin("DogServerCore") == source,
                probe);
    }

    static Predicate<ItemStack> resolvePublic(Class<?> type) {
        try {
            Method method = type.getMethod("bound", ItemStack.class);
            if (!Modifier.isPublic(method.getModifiers())
                    || !Modifier.isStatic(method.getModifiers())
                    || method.getReturnType() != boolean.class) {
                return null;
            }
            return item -> {
                try {
                    return (boolean) method.invoke(null, item);
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("menu-clock API failed", error);
                }
            };
        } catch (NoSuchMethodException | SecurityException error) {
            return null;
        }
    }

    /** Any CLOCK fails closed if the guard is unavailable, missing, or throws. */
    public boolean refuses(ItemStack item) {
        if (item == null || item.isEmpty() || item.getType() != Material.CLOCK) return false;
        try {
            return bound == null || !live.getAsBoolean() || bound.test(item);
        } catch (RuntimeException | LinkageError error) {
            return true;
        }
    }
}
