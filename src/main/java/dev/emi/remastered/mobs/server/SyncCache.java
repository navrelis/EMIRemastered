package dev.emi.remastered.mobs.server;

import java.util.function.Supplier;

/**
 * Keeps one built value for as long as the server registries and the reloadable registries it was built from are the
 * same objects (compared by identity), so that every player gets the result of one build. A data pack reload gives the
 * server new reloadable registries, a new server new registries; {@link #clear()} drops the value (reload end, server
 * stop). Pure logic, so it can be tested.
 */
final class SyncCache<V> {
	private Object registries;
	private Object reloadable;
	private V value;

	synchronized V get(Object registries, Object reloadable, Supplier<V> build) {
		if (value == null || this.registries != registries || this.reloadable != reloadable) {
			clear();
			V built = build.get();
			this.registries = registries;
			this.reloadable = reloadable;
			value = built;
		}
		return value;
	}

	synchronized void clear() {
		registries = null;
		reloadable = null;
		value = null;
	}
}
