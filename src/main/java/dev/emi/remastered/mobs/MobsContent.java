package dev.emi.remastered.mobs;

import dev.emi.emi.api.EmiInitRegistry;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.remastered.info.api.ItemInfoRegistry;
import dev.emi.remastered.mobs.client.MobInfoProvider;
import dev.emi.remastered.mobs.client.MobsClient;
import dev.emi.remastered.mobs.emi.MobsEmiRegistration;
import dev.emi.remastered.mobs.server.MobsServer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * Entry points of the mobs module. Nothing reachable from {@link #init()} touches client classes.
 */
public class MobsContent {

	/** Runs on the client and on the dedicated server, also when the module is switched off on the client. */
	public static void init() {
		MobsServer.registerPayloads();
		ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register(MobsServer::onSyncDataPackContents);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> MobsServer.invalidate());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> MobsServer.invalidate());
	}

	/** Client only, called when the module is enabled. */
	public static void initClient() {
		MobsClient.init();
		ItemInfoRegistry.register(new MobInfoProvider());
	}

	/** EMI initialisation (stack serializers), only while the module is enabled. */
	public static void initialize(EmiInitRegistry registry) {
		MobsEmiRegistration.initialize(registry);
	}

	public static void register(EmiRegistry registry) {
		MobsEmiRegistration.register(registry);
	}
}
