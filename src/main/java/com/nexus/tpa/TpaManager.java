
package com.nexus.tpa;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class NexusTPA implements ModInitializer {

    public static final String MOD_ID = "nexus_tpa";

    @Override
    public void onInitialize() {

        TpaManager.registerEvents();

        CommandRegistrationCallback.EVENT.register(
            (dispatcher, registryAccess, environment) -> {

                dispatcher.register(
                    CommandManager.literal("nexus")
                        .then(CommandManager.literal("info")
                            .executes(context -> {
                                context.getSource().sendFeedback(
                                    () -> Text.literal(
                                        "§b§lNEXUS TPA §7v1.0.0\n" +
                                        "§aMinecraft 1.21.1 Fabric\n" +
                                        "§7Professional TPA System"
                                    ),
                                    false
                                );
                                return 1;
                            })
                        )
                );

                // /tpa <player>
                dispatcher.register(
                    CommandManager.literal("tpa")
                        .then(CommandManager.argument(
                            "player",
                            net.minecraft.command.argument.EntityArgumentType.player()
                        ).executes(context -> {

                            ServerPlayerEntity sender =
                                context.getSource().getPlayerOrThrow();

                            ServerPlayerEntity target =
                                net.minecraft.command.argument.EntityArgumentType.getPlayer(
                                    context, "player"
                                );

                            TpaManager.sendRequest(sender, target, false);
                            return 1;
                        }))
                );

                // /tpahere <player>
                dispatcher.register(
                    CommandManager.literal("tpahere")
                        .then(CommandManager.argument(
                            "player",
                            net.minecraft.command.argument.EntityArgumentType.player()
                        ).executes(context -> {

                            ServerPlayerEntity sender =
                                context.getSource().getPlayerOrThrow();

                            ServerPlayerEntity target =
                                net.minecraft.command.argument.EntityArgumentType.getPlayer(
                                    context, "player"
                                );

                            TpaManager.sendRequest(sender, target, true);
                            return 1;
                        }))
                );

                // /tpaccept
                dispatcher.register(
                    CommandManager.literal("tpaccept")
                        .executes(context -> {
                            TpaManager.accept(
                                context.getSource().getPlayerOrThrow()
                            );
                            return 1;
                        })
                );

                // /tpdeny
                dispatcher.register(
                    CommandManager.literal("tpdeny")
                        .executes(context -> {
                            TpaManager.deny(
                                context.getSource().getPlayerOrThrow()
                            );
                            return 1;
                        })
                );

                // /tpacancel
                dispatcher.register(
                    CommandManager.literal("tpacancel")
                        .executes(context -> {
                            TpaManager.cancel(
                                context.getSource().getPlayerOrThrow()
                            );
                            return 1;
                        })
                );

                // /tpatoggle
                dispatcher.register(
                    CommandManager.literal("tpatoggle")
                        .executes(context -> {
                            TpaManager.toggle(
                                context.getSource().getPlayerOrThrow()
                            );
                            return 1;
                        })
                );
            }
        );

        System.out.println("[NEXUS TPA] Loaded successfully!");
    }
}
