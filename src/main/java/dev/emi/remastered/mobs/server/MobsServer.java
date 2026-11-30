package dev.emi.remastered.mobs.server;

import java.util.ArrayList;
import java.util.List;

import dev.emi.remastered.mobs.Mobs;
import dev.emi.remastered.mobs.data.SpawnRow;
import dev.emi.remastered.mobs.data.SpawnWire;
import dev.emi.remastered.mobs.network.MobSpawnsPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.SpawnSettings;

/**
 * Server side of the mobs module: collects the natural spawn entries of every biome (biome spawn settings are not
 * synced to clients) and sends them to clients that can receive them. Safe to load on a dedicated server.
 */
public final class MobsServer {

	/** The encoded batches and their row count, built once per server registries and data pack load. */
	private record Encoded(int rows, List<byte[]> batches) {
	}

	private static final SyncCache<Encoded> ENCODED = new SyncCache<>();

	private MobsServer() {
	}

	public static void registerPayloads() {
		PayloadTypeRegistry.playS2C().register(MobSpawnsPayload.TYPE, MobSpawnsPayload.CODEC);
	}

	/** {@code ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS}: on join and after a data pack reload. */
	public static void onSyncDataPackContents(ServerPlayerEntity player, boolean joined) {
		// Clients without the module switched on (or vanilla clients) did not register the receiver
		if (!ServerPlayNetworking.canSend(player, MobSpawnsPayload.TYPE)) {
			return;
		}
		// nothing in the rows depends on the player, so all players get the same bytes; a new payload per send
		Encoded encoded = ENCODED.get(player.server.getRegistryManager(), player.server.getReloadableRegistries(), () -> {
			List<SpawnRow> rows = collect(player.server.getRegistryManager());
			return new Encoded(rows.size(), List.copyOf(SpawnWire.encode(rows, SpawnWire.ROWS_PER_BATCH)));
		});
		List<byte[]> batches = encoded.batches();
		for (int i = 0; i < batches.size(); i++) {
			ServerPlayNetworking.send(player, new MobSpawnsPayload(i == 0, i == batches.size() - 1, batches.get(i)));
		}
		Mobs.LOGGER.info("Sent {} spawn entries in {} payloads to {}", encoded.rows(), batches.size(), player.getGameProfile().getName());
	}

	/** Drops the encoded batches: end of a data pack reload and server stop. */
	public static void invalidate() {
		ENCODED.clear();
	}

	/** Every spawn entry of every biome of the registry, in biome and spawn group order. */
	public static List<SpawnRow> collect(DynamicRegistryManager registries) {
		List<SpawnRow> rows = new ArrayList<>();
		Registry<Biome> biomes = registries.get(RegistryKeys.BIOME);
		biomes.getEntrySet().forEach(entry -> {
			String biome = entry.getKey().getValue().toString();
			SpawnSettings settings = entry.getValue().getSpawnSettings();
			for (SpawnGroup group : SpawnGroup.values()) {
				for (SpawnSettings.SpawnEntry spawn : settings.getSpawnEntries(group).getEntries()) {
					rows.add(new SpawnRow(Registries.ENTITY_TYPE.getId(spawn.type).toString(), biome, group.getName(),
						spawn.getWeight().getValue(), spawn.minGroupSize, spawn.maxGroupSize));
				}
			}
		});
		return rows;
	}
}
