
package com.nexus.tpa;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;

public class NexusTPA implements ModInitializer {

    public static final String MOD_ID = "nexus_tpa";

    @Override
    public void onInitialize() {

        CommandRegistrationCallback.EVENT.register(
            (dispatcher, registryAccess, environment) -> {

                dispatcher.register(
                    CommandManager.literal("nexus")
                        .then(CommandManager.literal("info")
                            .executes(context -> {
                                context.getSource().sendFeedback(
                                    () -> Text.literal(
                                        "§b§lNEXUS TPA §7v1.0.0\n" +
                                        "§aFabric 1.21.1\n" +
                                        "§7TPA and Waypoint System"
                                    ),
                                    false
                                );
                                return 1;
                            })
                        )
                );

            }
        );

        System.out.println("[NEXUS TPA] Mod initialized!");
    }
}
