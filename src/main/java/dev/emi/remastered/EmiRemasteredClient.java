package dev.emi.remastered;

import java.util.ArrayList;
import java.util.List;

import dev.emi.remastered.module.Module;
import dev.emi.remastered.module.Modules;
import dev.emi.remastered.runtime.WorldBound;
import dev.emi.remastered.theme.TextColors;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * Client entrypoint (fabric.mod.json {@code client}, after EMI's {@code EmiClientFabric}, which loads emi.css).
 * Runs {@link Module#initClient()} for every module whose switch is on.
 */
public class EmiRemasteredClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		TextColors.register();
		// preview entities (mob pictures of loot and mob pages) belong to one client world; let go of it when it is left
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> WorldBound.releaseAll());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> WorldBound.releaseAll());
		List<String> enabled = new ArrayList<>();
		List<String> disabled = new ArrayList<>();
		for (Module module : Modules.all()) {
			if (!module.isEnabled()) {
				disabled.add(module.getId());
				continue;
			}
			enabled.add(module.getId());
			try {
				module.initClient();
			} catch (Throwable t) {
				EmiRemastered.LOGGER.error("Module {} failed to initialize on the client", module.getId(), t);
				throw t;
			}
		}
		EmiRemastered.LOGGER.info("Client modules on: [{}], off: [{}]", String.join(", ", enabled), String.join(", ", disabled));
	}
}
