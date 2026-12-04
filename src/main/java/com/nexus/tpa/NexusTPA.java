
package com.nexus.tpa;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.text.Text;

public class NexusTPA implements ModInitializer {

    public static final String MOD_ID = "nexus_tpa";

    @Override
    public void onInitialize() {

        TpaManager.registerEvents();

WaypointManager.register();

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
                                        "§7TPA System"
                                    ), false
                                );
                                return 1;
                            })
                        )
                );

                dispatcher.register(
                    CommandManager.literal("tpa")
                        .then(CommandManager.argument("player", EntityArgumentType.player())
                            .executes(context -> {
                                TpaManager.sendRequest(
                                    context.getSource().getPlayerOrThrow(),
                                    EntityArgumentType.getPlayer(context, "player"),
                                    false
                                );
                                return 1;
                            })
                        )
                );

                dispatcher.register(
                    CommandManager.literal("tpahere")
                        .then(CommandManager.argument("player", EntityArgumentType.player())
                            .executes(context -> {
                                TpaManager.sendRequest(
                                    context.getSource().getPlayerOrThrow(),
                                    EntityArgumentType.getPlayer(context, "player"),
                                    true
                                );
                                return 1;
                            })
                        )
                );

                dispatcher.register(CommandManager.literal("tpaccept")
                    .executes(context -> {
                        TpaManager.accept(context.getSource().getPlayerOrThrow());
                        return 1;
                    }));

                dispatcher.register(CommandManager.literal("tpdeny")
                    .executes(context -> {
                        TpaManager.deny(context.getSource().getPlayerOrThrow());
                        return 1;
                    }));

                dispatcher.register(CommandManager.literal("tpcancel")
                    .executes(context -> {
                        TpaManager.cancel(context.getSource().getPlayerOrThrow());
                        return 1;
                    }));

                dispatcher.register(CommandManager.literal("tpatoggle")
                    .executes(context -> {
                        TpaManager.toggle(context.getSource().getPlayerOrThrow());
                        return 1;
                    }));
            }
        );

        System.out.println("[NEXUS TPA] Mod initialized!");
    }
}
