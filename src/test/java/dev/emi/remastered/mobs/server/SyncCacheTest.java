package dev.emi.remastered.mobs.server;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import dev.emi.remastered.mobs.data.SpawnRow;
import dev.emi.remastered.mobs.data.SpawnWire;

class SyncCacheTest {

	private final AtomicInteger builds = new AtomicInteger();
	private final SyncCache<List<byte[]>> cache = new SyncCache<>();

	private static List<SpawnRow> rows() {
		List<SpawnRow> rows = new ArrayList<>();
		for (int i = 0; i < 1500; i++) {
			rows.add(new SpawnRow("minecraft:zombie", "minecraft:biome_" + i, "monster", 100, 4, 4));
		}
		return rows;
	}

	private final Supplier<List<byte[]>> build = () -> {
		builds.incrementAndGet();
		return List.copyOf(SpawnWire.encode(rows(), SpawnWire.ROWS_PER_BATCH));
	};

	@Test
	void everyPlayerGetsTheBytesOfOneBuild() {
		Object registries = new Object();
		Object reloadable = new Object();
		List<byte[]> first = cache.get(registries, reloadable, build);
		List<byte[]> second = cache.get(registries, reloadable, build);
		assertSame(first, second);
		assertEquals(1, builds.get());
		// the cached bytes are what a fresh build sends, and they decode to all rows
		List<byte[]> fresh = SpawnWire.encode(rows(), SpawnWire.ROWS_PER_BATCH);
		assertEquals(fresh.size(), first.size());
		List<SpawnRow> decoded = new ArrayList<>();
		for (int i = 0; i < fresh.size(); i++) {
			assertArrayEquals(fresh.get(i), first.get(i));
			decoded.addAll(SpawnWire.decode(first.get(i)));
		}
		assertEquals(rows(), decoded);
	}

	@Test
	void dataPackReloadBuildsAgain() {
		Object registries = new Object();
		cache.get(registries, new Object(), build);
		// a reload gives the server new reloadable registries; the sync after it builds again
		cache.get(registries, new Object(), build);
		assertEquals(2, builds.get());
		// end of the reload (and server stop) drops the value
		Object reloadable = new Object();
		cache.get(registries, reloadable, build);
		cache.clear();
		cache.get(registries, reloadable, build);
		assertEquals(4, builds.get());
	}

	@Test
	void secondServerInTheSameRunBuildsAgain() {
		Object reloadable = new Object();
		List<byte[]> first = cache.get(new Object(), reloadable, build);
		cache.clear();
		List<byte[]> second = cache.get(new Object(), new Object(), build);
		assertEquals(2, builds.get());
		// even without the stop event a new server's registries are never served the old value
		cache.get(new Object(), new Object(), build);
		assertEquals(3, builds.get());
		assertEquals(first.size(), second.size());
	}

	@Test
	void failedBuildKeepsNothing() {
		Object registries = new Object();
		Object reloadable = new Object();
		cache.get(registries, reloadable, build);
		assertThrows(IllegalStateException.class, () -> cache.get(new Object(), reloadable, () -> {
			throw new IllegalStateException("broken registry");
		}));
		// the old value is not served for the old key either after a failed rebuild
		cache.get(registries, reloadable, build);
		assertEquals(2, builds.get());
	}
}
