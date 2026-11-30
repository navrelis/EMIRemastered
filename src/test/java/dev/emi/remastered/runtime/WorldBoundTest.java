package dev.emi.remastered.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorldBoundTest {

	/** Stands in for a client world. */
	private static final class World {
	}

	/** Stands in for an entity: it keeps its world. */
	private record Value(World world) {
	}

	private final AtomicInteger made = new AtomicInteger();

	private WorldBound<World, Value> bound(Value initial) {
		return new WorldBound<>(world -> {
			made.incrementAndGet();
			return new Value(world);
		}, Value::world, initial);
	}

	@BeforeEach
	void reset() {
		WorldBound.releaseAll();
	}

	@Test
	void makesOncePerWorld() {
		World world = new World();
		WorldBound<World, Value> bound = bound(null);
		Value first = bound.get(world);
		assertSame(world, first.world());
		assertSame(first, bound.get(world));
		assertEquals(1, made.get());
	}

	@Test
	void anotherWorldReplacesTheValueWithoutAnEvent() {
		World a = new World();
		World b = new World();
		WorldBound<World, Value> bound = bound(null);
		bound.get(a);
		Value inB = bound.get(b);
		assertSame(b, inB.world());
		assertEquals(2, made.get());
	}

	@Test
	void releaseAllDropsEveryValue() {
		World world = new World();
		WorldBound<World, Value> one = bound(null);
		WorldBound<World, Value> two = bound(null);
		Value first = one.get(world);
		two.get(world);
		assertEquals(2, WorldBound.liveCount());
		WorldBound.releaseAll();
		assertEquals(0, WorldBound.liveCount());
		assertNotSame(first, one.get(world));
		assertEquals(3, made.get());
	}

	@Test
	void noWorldGivesNullAndDropsTheValue() {
		World world = new World();
		WorldBound<World, Value> bound = bound(null);
		Value first = bound.get(world);
		assertNull(bound.get(null));
		assertNotSame(first, bound.get(world));
		assertEquals(2, made.get());
	}

	@Test
	void initialValueIsUsedForItsWorldAndReleased() {
		World world = new World();
		Value initial = new Value(world);
		WorldBound<World, Value> bound = bound(initial);
		assertSame(initial, bound.get(world));
		assertEquals(0, made.get());
		assertEquals(1, WorldBound.liveCount());
		WorldBound.releaseAll();
		assertNotSame(initial, bound.get(world));
	}

	@Test
	void failureIsNotRetriedUntilTheNextRelease() {
		AtomicInteger tries = new AtomicInteger();
		Function<World, Value> failing = world -> {
			tries.incrementAndGet();
			throw new IllegalStateException("cannot be made");
		};
		WorldBound<World, Value> throwing = new WorldBound<>(failing, Value::world, null);
		WorldBound<World, Value> giveNull = new WorldBound<>(world -> {
			tries.incrementAndGet();
			return null;
		}, Value::world, null);
		World world = new World();
		assertNull(throwing.get(world));
		assertNull(throwing.get(world));
		assertNull(giveNull.get(world));
		assertNull(giveNull.get(world));
		assertEquals(2, tries.get());
		WorldBound.releaseAll();
		assertNull(throwing.get(world));
		assertNull(giveNull.get(world));
		assertEquals(4, tries.get());
	}

	/** Remote disconnect: DISCONNECT on the network thread, a frame while the world is still set, then the world goes. */
	@Test
	void tickWithoutWorldReleasesWhatAFrameMadeAfterDisconnect() throws InterruptedException {
		World world = new World();
		WeakReference<World> ref = new WeakReference<>(world);
		WorldBound<World, Value> bound = bound(null);
		bound.get(world);
		WorldBound.releaseAll(); // DISCONNECT
		Value again = bound.get(world); // a frame drawn before the client drops the world
		assertSame(world, again.world());
		assertEquals(2, made.get());
		// ticks while the world is in use change nothing
		assertFalse(WorldBound.releaseIfNoWorld(world));
		assertSame(again, bound.get(world));
		// the world is gone: the first tick releases, the next ones find nothing to do
		assertTrue(WorldBound.releaseIfNoWorld(null));
		assertEquals(0, WorldBound.liveCount());
		assertFalse(WorldBound.releaseIfNoWorld(null));
		// a frame without a world keeps nothing and makes nothing
		assertNull(bound.get(null));
		assertFalse(WorldBound.releaseIfNoWorld(null));
		again = null;
		world = null;
		for (int i = 0; i < 50 && ref.get() != null; i++) {
			System.gc();
			Thread.sleep(10);
		}
		assertNull(ref.get(), "the old world is still reachable");
		// the next world works as before
		World next = new World();
		Value inNext = bound.get(next);
		assertSame(next, inNext.world());
		assertSame(inNext, bound.get(next));
		assertFalse(WorldBound.releaseIfNoWorld(next));
		assertEquals(3, made.get());
	}

	@Test
	void oldWorldCanBeCollectedAfterRelease() throws InterruptedException {
		World world = new World();
		WeakReference<World> ref = new WeakReference<>(world);
		WorldBound<World, Value> bound = bound(null);
		bound.get(world);
		world = null;
		WorldBound.releaseAll();
		for (int i = 0; i < 50 && ref.get() != null; i++) {
			System.gc();
			Thread.sleep(10);
		}
		assertNull(ref.get(), "the released world is still reachable");
		// the holder itself is still in use and still works
		assertTrue(bound.get(new World()) != null);
	}
}
