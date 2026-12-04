
package com.nexus.tpa;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.World;

public class WaypointManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<String, Waypoint> WAYPOINTS = new HashMap<>();

    private static class Waypoint {
        String owner;
        String ownerName;
        String name;
        String world;
        double x, y, z;
        float yaw, pitch;
        boolean isPublic;

        Waypoint(ServerPlayerEntity player, String name, boolean isPublic) {
            this.owner = player.getUuidAsString();
            this.ownerName = player.getName().getString();
            this.name = name;
            this.world = player.getWorld().getRegistryKey().getValue().toString();
            this.x = player.getX();
            this.y = player.getY();
            this.z = player.getZ();
            this.yaw = player.getYaw();
            this.pitch = player.getPitch();
            this.isPublic = isPublic;
        }
    }

    private static String key(String owner, String name) {
        return owner + ":" + name.toLowerCase(Locale.ROOT);
    }

    public static void register() {

        ServerLifecycleEvents.SERVER_STARTED.register(WaypointManager::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(WaypointManager::save);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            dispatcher.register(CommandManager.literal("waypoint")

                .then(CommandManager.literal("set")
                    .then(CommandManager.argument("name", StringArgumentType.word())
                        .then(CommandManager.literal("private")
                            .executes(context -> {
                                set(
                                    context.getSource().getPlayerOrThrow(),
                                    StringArgumentType.getString(context, "name"),
                                    false
                                );
                                return 1;
                            })
                        )
                        .then(CommandManager.literal("public")
                            .executes(context -> {
                                set(
                                    context.getSource().getPlayerOrThrow(),
                                    StringArgumentType.getString(context, "name"),
                                    true
                                );
                                return 1;
                            })
                        )
                    )
                )

                .then(CommandManager.literal("list")
                    .executes(context -> {
                        list(context.getSource().getPlayerOrThrow());
                        return 1;
                    })
                )

                .then(CommandManager.literal("tp")
                    .then(CommandManager.argument("name", StringArgumentType.word())
                        .executes(context -> {
                            ServerPlayerEntity player =
                                context.getSource().getPlayerOrThrow();

                            teleport(
                                player,
                                player.getUuidAsString(),
                                StringArgumentType.getString(context, "name")
                            );
                            return 1;
                        })
                    )
                )

                .then(CommandManager.literal("delete")
                    .then(CommandManager.argument("name", StringArgumentType.word())
                        .executes(context -> {
                            ServerPlayerEntity player =
                                context.getSource().getPlayerOrThrow();

                            delete(
                                player,
                                StringArgumentType.getString(context, "name")
                            );
                            return 1;
                        })
                    )
                )

                .then(CommandManager.literal("tpplayer")
                    .then(CommandManager.argument("player", EntityArgumentType.player())
                        .then(CommandManager.argument("name", StringArgumentType.word())
                            .executes(context -> {
                                ServerPlayerEntity player =
                                    context.getSource().getPlayerOrThrow();

                                ServerPlayerEntity owner =
                                    EntityArgumentType.getPlayer(context, "player");

                                Waypoint waypoint = WAYPOINTS.get(
                                    key(
                                        owner.getUuidAsString(),
                                        StringArgumentType.getString(context, "name")
                                    )
                                );

                                if (waypoint == null || !waypoint.isPublic) {
                                    player.sendMessage(Text.literal(
                                        "§cThat player's public waypoint was not found."
                                    ));
                                    return 0;
                                }

                                teleport(
                                    player,
                                    owner.getUuidAsString(),
                                    waypoint.name
                                );
                                return 1;
                            })
                        )
                    )
                )
            );
        });
    }

    private static void set(ServerPlayerEntity player, String name, boolean isPublic) {

        if (name.length() > 32) {
            player.sendMessage(Text.literal(
                "§cWaypoint name must be 32 characters or less."
            ));
            return;
        }

        String key = key(player.getUuidAsString(), name);

        WAYPOINTS.put(key, new Waypoint(player, name, isPublic));
        save(player.getServer());

        player.sendMessage(Text.literal(
            "§aWaypoint '" + name + "' saved as "
                + (isPublic ? "public." : "private.")
        ));
    }

    private static void list(ServerPlayerEntity player) {

        player.sendMessage(Text.literal("§b§lNEXUS WAYPOINTS"));

        boolean found = false;
        String owner = player.getUuidAsString();

        for (Waypoint waypoint : WAYPOINTS.values()) {

            if (waypoint.owner.equals(owner) || waypoint.isPublic) {

                player.sendMessage(Text.literal(
                    "§e" + waypoint.name
                        + " §7- "
                        + (waypoint.isPublic ? "§aPublic" : "§cPrivate")
                        + " §7(owner: " + waypoint.ownerName + ")"
                ));

                found = true;
            }
        }

        if (!found) {
            player.sendMessage(Text.literal("§7No waypoints found."));
        }
    }

    private static void teleport(
        ServerPlayerEntity player,
        String owner,
        String name
    ) {

        Waypoint waypoint = WAYPOINTS.get(key(owner, name));

        if (waypoint == null ||
            (!owner.equals(player.getUuidAsString()) && !waypoint.isPublic)) {

            player.sendMessage(Text.literal(
                "§cWaypoint not found or private."
            ));
            return;
        }

        Identifier dimension = Identifier.tryParse(waypoint.world);

        if (dimension == null) {
            player.sendMessage(Text.literal("§cInvalid waypoint dimension."));
            return;
        }

        RegistryKey<World> worldKey =
            RegistryKey.of(RegistryKeys.WORLD, dimension);

        MinecraftServer server = player.getServer();
        ServerWorld world = server.getWorld(worldKey);

        if (world == null) {
            player.sendMessage(Text.literal(
                "§cWaypoint world is unavailable."
            ));
            return;
        }

        player.teleport(
            world,
            waypoint.x,
            waypoint.y,
            waypoint.z,
            waypoint.yaw,
            waypoint.pitch
        );

        player.sendMessage(Text.literal(
            "§aTeleported to waypoint: " + waypoint.name
        ));
    }

    private static void delete(ServerPlayerEntity player, String name) {

        String key = key(player.getUuidAsString(), name);

        if (WAYPOINTS.remove(key) == null) {
            player.sendMessage(Text.literal(
                "§cYou don't own that waypoint."
            ));
            return;
        }

        save(player.getServer());

        player.sendMessage(Text.literal(
            "§aWaypoint deleted: " + name
        ));
    }

    private static Path getFile(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT)
            .resolve("nexus_waypoints.json");
    }

    private static void save(MinecraftServer server) {

        if (server == null) return;

        try {
            Files.writeString(
                getFile(server),
                GSON.toJson(WAYPOINTS.values())
            );
        } catch (IOException e) {
            System.err.println(
                "[NEXUS] Could not save waypoints: " + e.getMessage()
            );
        }
    }

    private static void load(MinecraftServer server) {

        WAYPOINTS.clear();

        Path file = getFile(server);

        if (!Files.exists(file)) return;

        try {
            Waypoint[] saved = GSON.fromJson(
                JsonParser.parseString(Files.readString(file)),
                Waypoint[].class
            );

            if (saved != null) {
                for (Waypoint waypoint : saved) {
                    WAYPOINTS.put(
                        key(waypoint.owner, waypoint.name),
                        waypoint
                    );
                }
            }

            System.out.println(
                "[NEXUS] Loaded " + WAYPOINTS.size() + " waypoints."
            );

        } catch (Exception e) {
            System.err.println(
                "[NEXUS] Could not load waypoints: " + e.getMessage()
            );
        }
    }
}
