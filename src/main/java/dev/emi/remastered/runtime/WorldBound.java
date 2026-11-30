package dev.emi.remastered.runtime;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;

/**
 * A value that belongs to one world (an entity for a preview), made on demand for the current world and dropped when
 * that world is no longer the current one, so that it never keeps an old world in memory. The value itself is the only
 * link to its world ({@code worldOf}); {@link #releaseAll()} drops the values of every instance (on a world change and
 * on disconnect), and {@link #get} replaces a value whose world is not the given one. Pure logic, so it can be tested.
 */
public final class WorldBound<W, V> {
	/** Every instance that holds a value or a failure; weak, so instances of recipes that are gone are not kept. Also the lock of all state. */
	private static final Set<WorldBound<?, ?>> LIVE = Collections.newSetFromMap(new WeakHashMap<>());

	private final Function<W, V> factory;
	private final Function<V, W> worldOf;
	private @Nullable V value;
	/** The factory gave null or threw for the current world; not tried again until the next release. */
	private boolean failed;

	/**
	 * @param factory makes the value for a world; may return null or throw when it cannot
	 * @param worldOf the world a value belongs to
	 * @param initial a value already made for the current world, or null
	 */
	public WorldBound(Function<W, V> factory, Function<V, W> worldOf, @Nullable V initial) {
		this.factory = factory;
		this.worldOf = worldOf;
		if (initial != null) {
			synchronized (LIVE) {
				value = initial;
				LIVE.add(this);
			}
		}
	}

	/** The value for the given world, made now if needed; null without a world or when it cannot be made. */
	public @Nullable V get(@Nullable W world) {
		synchronized (LIVE) {
			if (value != null && worldOf.apply(value) == world) {
				return value;
			}
			value = null;
			if (world == null || failed) {
				return null;
			}
			try {
				value = factory.apply(world);
			} catch (RuntimeException e) {
				value = null;
			}
			failed = value == null;
			LIVE.add(this);
			return value;
		}
	}

	/** Drops the values of every instance; the next {@link #get} makes them again. */
	public static void releaseAll() {
		synchronized (LIVE) {
			for (WorldBound<?, ?> bound : LIVE) {
				bound.value = null;
				bound.failed = false;
			}
			LIVE.clear();
		}
	}

	/**
	 * Client tick: drops every value once when there is no world but something is still held. The disconnect event can
	 * run on the network thread while the world is still set, and a frame drawn after it makes a value again.
	 *
	 * @return whether values were dropped
	 */
	public static boolean releaseIfNoWorld(@Nullable Object world) {
		if (world != null) {
			return false;
		}
		synchronized (LIVE) {
			if (LIVE.isEmpty()) {
				return false;
			}
			releaseAll();
			return true;
		}
	}

	/** Number of instances that hold a value or a failure (tests). */
	static int liveCount() {
		synchronized (LIVE) {
			return LIVE.size();
		}
	}
}
