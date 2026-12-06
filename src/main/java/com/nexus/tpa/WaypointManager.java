package com.nexus.tpa;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;

import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class WaypointManager {

    private static final int MAX_PERSONAL = 10;
    private static final int MAX_PUBLIC = 5;

    private static final Map<UUID, Map<String, Waypoint>> personal =
            new HashMap<>();

    private static final Map<String, Waypoint> publicWaypoints =
            new HashMap<>();

    private static class Waypoint {
        UUID owner;
        String ownerName;
        String name;
        String dimension;
        double x;
        double y;
        double z;
        float yaw;
        float pitch;

        Waypoint(ServerPlayerEntity player, String name) {
            this.owner = player.getUuid();
            this.ownerName = player.getName().getString();
            this.name = name;
            this.dimension =
                    player.getServerWorld().getRegistryKey().getValue().toString();

            this.x = player.getX();
            this.y = player.getY();
            this.z = player.getZ();
            this.yaw = player.getYaw();
            this.pitch = player.getPitch();
        }

        Waypoint(JsonObject json) {
            owner = UUID.fromString(json.get("owner").getAsString());
            ownerName = json.get("ownerName").getAsString();
            name = json.get("name").getAsString();
            dimension = json.get("dimension").getAsString();
            x = json.get("x").getAsDouble();
            y = json.get("y").getAsDouble();
            z = json.get("z").getAsDouble();
            yaw = json.get("yaw").getAsFloat();
            pitch = json.get("pitch").getAsFloat();
        }

        JsonObject toJson() {
            JsonObject json = new JsonObject();

            json.addProperty("owner", owner.toString());
            json.addProperty("ownerName", ownerName);
            json.addProperty("name", name);
            json.addProperty("dimension", dimension);
            json.addProperty("x", x);
            json.addProperty("y", y);
            json.addProperty("z", z);
            json.addProperty("yaw", yaw);
            json.addProperty("pitch", pitch);

            return json;
        }
    }

    public static void registerLifecycleEvents() {
        ServerLifecycleEvents.SERVER_STARTED.register(
                WaypointManager::load
        );

        ServerLifecycleEvents.SERVER_STOPPING.register(
                WaypointManager::save
        );
    }

    private static String key(String name) {
        return name.toLowerCase();
    }

    private static boolean validName(ServerPlayerEntity player, String name) {
        if (name.length() < 1 || name.length() > 24
                || !name.matches("[a-zA-Z0-9_-]+")) {
            player.sendMessage(Text.literal(
                    "§cName must be 1-24 characters: letters, numbers, _ or -."
            ));
            return false;
        }
        return true;
    }

    private static String publicKey(UUID owner, String name) {
    return key(name);
    }

    // PERSONAL WAYPOINTS

    public static void setPersonal(ServerPlayerEntity player, String name) {
        if (!validName(player, name)) return;

        UUID id = player.getUuid();
        Map<String, Waypoint> points =
                personal.computeIfAbsent(id, ignored -> new HashMap<>());

        Waypoint existing = publicWaypoints.get(waypointKey);

if (existing != null && !existing.owner.equals(player.getUuid())) {
    player.sendMessage(Text.literal(
            "§cThat public waypoint name is already taken."
    ));
    return;
}

        if (!points.containsKey(waypointKey)
                && points.size() >= MAX_PERSONAL) {
            player.sendMessage(Text.literal(
                    "§cYou have reached your limit of 10 personal waypoints."
            ));
            return;
        }

        points.put(waypointKey, new Waypoint(player, name));
        save(player.getServer());

        player.sendMessage(Text.literal(
                "§aPersonal waypoint §f" + name + " §asaved."
        ));
    }

    public static void listPersonal(ServerPlayerEntity player) {
        Map<String, Waypoint> points =
                personal.getOrDefault(player.getUuid(), new HashMap<>());

        if (points.isEmpty()) {
            player.sendMessage(Text.literal("§eYou have no personal waypoints."));
            return;
        }

        player.sendMessage(Text.literal("§b§lYour Personal Waypoints:"));

        for (Waypoint point : points.values()) {
            player.sendMessage(Text.literal(
                    "§7- §f" + point.name
                    + " §8(" + point.dimension + ")"
            ));
        }
    }

    public static void teleportPersonal(
            ServerPlayerEntity player, String name) {

        Waypoint point = personal
                .getOrDefault(player.getUuid(), new HashMap<>())
                .get(key(name));

        if (point == null) {
            player.sendMessage(Text.literal("§cPersonal waypoint not found."));
            return;
        }

        teleport(player, point);
    }

    public static void deletePersonal(
            ServerPlayerEntity player, String name) {

        Map<String, Waypoint> points = personal.get(player.getUuid());

        if (points == null || points.remove(key(name)) == null) {
            player.sendMessage(Text.literal("§cPersonal waypoint not found."));
            return;
        }

        save(player.getServer());

        player.sendMessage(Text.literal(
                "§aPersonal waypoint deleted."
        ));
    }

    public static void renamePersonal(
            ServerPlayerEntity player, String oldName, String newName) {

        if (!validName(player, newName)) return;

        Map<String, Waypoint> points = personal.get(player.getUuid());

        if (points == null || !points.containsKey(key(oldName))) {
            player.sendMessage(Text.literal("§cWaypoint not found."));
            return;
        }

        if (!key(oldName).equals(key(newName))
                && points.containsKey(key(newName))) {
            player.sendMessage(Text.literal("§cThat waypoint name already exists."));
            return;
        }

        Waypoint point = points.remove(key(oldName));
        point.name = newName;
        points.put(key(newName), point);

        save(player.getServer());

        player.sendMessage(Text.literal(
                "§aWaypoint renamed to §f" + newName
        ));
    }

    public static void infoPersonal(
            ServerPlayerEntity player, String name) {

        Waypoint point = personal
                .getOrDefault(player.getUuid(), new HashMap<>())
                .get(key(name));

        if (point == null) {
            player.sendMessage(Text.literal("§cWaypoint not found."));
            return;
        }

        showInfo(player, point);
    }

    // PUBLIC WAYPOINTS

    public static void setPublic(ServerPlayerEntity player, String name) {
        if (!validName(player, name)) return;

        String waypointKey = publicKey(player.getUuid(), name);

        long ownedCount = publicWaypoints.values().stream()
                .filter(point -> point.owner.equals(player.getUuid()))
                .count();

        if (!publicWaypoints.containsKey(waypointKey)
                && ownedCount >= MAX_PUBLIC) {
            player.sendMessage(Text.literal(
                    "§cYou have reached your limit of 5 public waypoints."
            ));
            return;
        }

        publicWaypoints.put(
                waypointKey,
                new Waypoint(player, name)
        );

        save(player.getServer());

        player.sendMessage(Text.literal(
                "§aPublic waypoint §f" + name + " §asaved."
        ));
    }

    public static void listPublic(ServerPlayerEntity player) {
        if (publicWaypoints.isEmpty()) {
            player.sendMessage(Text.literal("§eNo public waypoints exist."));
            return;
        }

        player.sendMessage(Text.literal("§b§lPublic Waypoints:"));

        for (Waypoint point : publicWaypoints.values()) {
            player.sendMessage(Text.literal(
                    "§7- §f" + point.name
                    + " §8by §e" + point.ownerName
                    + " §8(" + point.dimension + ")"
            ));
        }
    }

    public static void teleportPublic(
            ServerPlayerEntity player, String name) {

        String search = key(name);

        for (Waypoint point : publicWaypoints.values()) {
            if (key(point.name).equals(search)) {
                teleport(player, point);
                return;
            }
        }

        player.sendMessage(Text.literal("§cPublic waypoint not found."));
    }

    
public static void deletePublic(
        ServerPlayerEntity player, String name) {

    String search = key(name);
    String foundKey = null;

    for (Map.Entry<String, Waypoint> entry : publicWaypoints.entrySet()) {
        Waypoint point = entry.getValue();

        if (key(point.name).equals(search)
                && (point.owner.equals(player.getUuid())
                || player.hasPermissionLevel(2))) {
            foundKey = entry.getKey();
            break;
        }
    }

    if (foundKey == null) {
        player.sendMessage(Text.literal(
                "§cWaypoint not found or you cannot delete it."
        ));
        return;
    }

    publicWaypoints.remove(foundKey);
    save(player.getServer());

    player.sendMessage(Text.literal("§aPublic waypoint deleted."));
}
    // TELEPORTATION

    private static void teleport(
            ServerPlayerEntity player, Waypoint point) {

        Identifier identifier = Identifier.tryParse(point.dimension);

        if (identifier == null) {
            player.sendMessage(Text.literal("§cInvalid waypoint dimension."));
            return;
        }

        RegistryKey<World> worldKey =
                RegistryKey.of(RegistryKeys.WORLD, identifier);

        ServerWorld world = player.getServer().getWorld(worldKey);

        if (world == null) {
            player.sendMessage(Text.literal(
                    "§cThat waypoint's dimension is unavailable."
            ));
            return;
        }

        BlockPos saved = BlockPos.ofFloored(
                point.x, point.y, point.z
        );

        BlockPos safe = findSafePosition(world, saved);

        if (safe == null) {
            player.sendMessage(Text.literal(
                    "§cNo safe teleport position found near this waypoint."
            ));
            return;
        }

        player.teleport(
                world,
                safe.getX() + 0.5,
                safe.getY(),
                safe.getZ() + 0.5,
                point.yaw,
                point.pitch
        );

        player.sendMessage(Text.literal(
                "§aTeleported to waypoint §f" + point.name + "§a."
        ));
    }

    private static BlockPos findSafePosition(
            ServerWorld world, BlockPos center) {

        for (int dy = 0; dy <= 3; dy++) {
            for (int radius = 0; radius <= 2; radius++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {

                        BlockPos feet = center.add(dx, dy, dz);
                        BlockPos head = feet.up();
                        BlockPos floor = feet.down();

                        boolean clear =
                                world.getBlockState(feet).isAir()
                                && world.getBlockState(head).isAir()
                                && world.getFluidState(feet).isEmpty()
                                && world.getFluidState(head).isEmpty();

                        boolean solidFloor =
                                !world.getBlockState(floor).isAir()
                                && world.getFluidState(floor).isEmpty();

                        if (clear && solidFloor) {
                            return feet;
                        }
                    }
                }
            }
        }

        return null;
    }

    private static void showInfo(
            ServerPlayerEntity player, Waypoint point) {

        player.sendMessage(Text.literal(
                "§b§lWaypoint: §f" + point.name
                + "\n§7Owner: §f" + point.ownerName
                + "\n§7Dimension: §f" + point.dimension
                + "\n§7X: §f" + String.format("%.1f", point.x)
                + " §7Y: §f" + String.format("%.1f", point.y)
                + " §7Z: §f" + String.format("%.1f", point.z)
        ));
    }

    // SAVE AND LOAD

    private static Path dataFile(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT)
                .resolve("nexus_waypoints.json");
    }

    public static void save(MinecraftServer server) {
        if (server == null) return;

        JsonObject root = new JsonObject();
        JsonArray personalArray = new JsonArray();
        JsonArray publicArray = new JsonArray();

        for (Map<String, Waypoint> points : personal.values()) {
            for (Waypoint point : points.values()) {
                personalArray.add(point.toJson());
            }
        }

        for (Waypoint point : publicWaypoints.values()) {
            publicArray.add(point.toJson());
        }

        root.add("personal", personalArray);
        root.add("public", publicArray);

        Path file = dataFile(server);

        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, root.toString());
        } catch (IOException exception) {
            System.err.println("[NEXUS TPA] Could not save waypoints: "
                    + exception.getMessage());
        }
    }

    private static void load(MinecraftServer server) {
        personal.clear();
        publicWaypoints.clear();

        Path file = dataFile(server);

        if (!Files.exists(file)) return;

        try {
            JsonObject root =
                    JsonParser.parseString(Files.readString(file))
                            .getAsJsonObject();

            JsonArray personalArray = root.getAsJsonArray("personal");
            JsonArray publicArray = root.getAsJsonArray("public");

            if (personalArray != null) {
                for (JsonElement element : personalArray) {
                    Waypoint point = new Waypoint(element.getAsJsonObject());

                    personal.computeIfAbsent(
                            point.owner, ignored -> new HashMap<>()
                    ).put(key(point.name), point);
                }
            }

            if (publicArray != null) {
                for (JsonElement element : publicArray) {
                    Waypoint point = new Waypoint(element.getAsJsonObject());

                    publicWaypoints.put(
                            publicKey(point.owner, point.name), point
                    );
                }
            }

            System.out.println("[NEXUS TPA] Waypoints loaded.");
        } catch (Exception exception) {
            System.err.println("[NEXUS TPA] Could not load waypoints: "
                    + exception.getMessage());
        }
    }

    // COMMAND REGISTRATION

    public static void registerCommands(
            CommandDispatcher<ServerCommandSource> dispatcher) {

        dispatcher.register(
                CommandManager.literal("waypoint")

                .then(CommandManager.literal("personal")

                    .then(CommandManager.literal("set")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                setPersonal(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )

                    .then(CommandManager.literal("list")
                        .executes(context -> {
                            listPersonal(
                                    context.getSource().getPlayerOrThrow()
                            );
                            return 1;
                        })
                    )

                    .then(CommandManager.literal("tp")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                teleportPersonal(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )

                    .then(CommandManager.literal("delete")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                deletePersonal(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )

                    .then(CommandManager.literal("rename")
                        .then(CommandManager.argument(
                                "old", StringArgumentType.word())
                            .then(CommandManager.argument(
                                    "new", StringArgumentType.word())
                                .executes(context -> {
                                    renamePersonal(
                                            context.getSource().getPlayerOrThrow(),
                                            StringArgumentType.getString(context, "old"),
                                            StringArgumentType.getString(context, "new")
                                    );
                                    return 1;
                                })
                            )
                        )
                    )

                    .then(CommandManager.literal("info")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                infoPersonal(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )
                )

                .then(CommandManager.literal("public")

                    .then(CommandManager.literal("set")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                setPublic(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )

                    .then(CommandManager.literal("list")
                        .executes(context -> {
                            listPublic(
                                    context.getSource().getPlayerOrThrow()
                            );
                            return 1;
                        })
                    )

                    .then(CommandManager.literal("tp")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                teleportPublic(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )

                    .then(CommandManager.literal("delete")
                        .then(CommandManager.argument(
                                "name", StringArgumentType.word())
                            .executes(context -> {
                                deletePublic(
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")
                                );
                                return 1;
                            })
                        )
                    )
                )
        );
    }
}
