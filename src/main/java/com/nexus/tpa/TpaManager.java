
package com.nexus.tpa;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

public class TpaManager {

    private static final int REQUEST_EXPIRY = 600;
    private static final int TELEPORT_DELAY = 60;

    private static final Map<UUID, Request> requests = new HashMap<>();
    private static final Map<UUID, Countdown> countdowns = new HashMap<>();
    private static final Set<UUID> disabledPlayers = new HashSet<>();

    private static class Request {
        UUID requester;
        UUID recipient;
        boolean here;
        int ticks;

        Request(UUID requester, UUID recipient, boolean here) {
            this.requester = requester;
            this.recipient = recipient;
            this.here = here;
            this.ticks = REQUEST_EXPIRY;
        }
    }

    private static class Countdown {
        UUID player;
        UUID destination;
        Vec3d startPosition;
        float startHealth;
        int ticks;

        Countdown(ServerPlayerEntity player, ServerPlayerEntity destination) {
            this.player = player.getUuid();
            this.destination = destination.getUuid();
            this.startPosition = player.getPos();
            this.startHealth = player.getHealth();
            this.ticks = TELEPORT_DELAY;
        }
    }

    public static void registerEvents() {
        ServerTickEvents.END_SERVER_TICK.register(TpaManager::tick);
    }

    public static void sendRequest(
            ServerPlayerEntity sender,
            ServerPlayerEntity target,
            boolean here) {

        if (sender.getUuid().equals(target.getUuid())) {
            sender.sendMessage(Text.literal("§cYou cannot teleport to yourself."));
            return;
        }

        if (disabledPlayers.contains(target.getUuid())) {
            sender.sendMessage(Text.literal("§cThis player has disabled TPA requests."));
            return;
        }

        if (requests.containsKey(target.getUuid())) {
            sender.sendMessage(Text.literal("§cThis player already has a pending request."));
            return;
        }

        for (Request request : requests.values()) {
            if (request.requester.equals(sender.getUuid())) {
                sender.sendMessage(Text.literal("§cYou already have a pending request."));
                return;
            }
        }

        Request request = new Request(sender.getUuid(), target.getUuid(), here);
        requests.put(target.getUuid(), request);

        sender.sendMessage(Text.literal(
            "§b[NEXUS] §aRequest sent to §f"
            + target.getName().getString()
            + "§a. Expires in 30 seconds."
        ));

        target.sendMessage(Text.literal(
            "§b[NEXUS] §f" + sender.getName().getString()
            + (here
                ? " §awants you to teleport to them."
                : " §awants to teleport to you.")
            + " §eUse /tpaccept or /tpdeny."
        ));
    }

    public static void accept(ServerPlayerEntity recipient) {

        Request request = requests.get(recipient.getUuid());

        if (request == null) {
            recipient.sendMessage(Text.literal("§cNo pending TPA request."));
            return;
        }

        MinecraftServer server = recipient.getServer();

        ServerPlayerEntity requester =
            server.getPlayerManager().getPlayer(request.requester);

        if (requester == null) {
            requests.remove(recipient.getUuid());
            recipient.sendMessage(Text.literal("§cThe requester is offline."));
            return;
        }

        ServerPlayerEntity teleporter =
            request.here ? recipient : requester;

        ServerPlayerEntity destination =
            request.here ? requester : recipient;

        if (countdowns.containsKey(teleporter.getUuid())) {
            recipient.sendMessage(Text.literal("§cThat player is already teleporting."));
            return;
        }

        requests.remove(recipient.getUuid());

        countdowns.put(
            teleporter.getUuid(),
            new Countdown(teleporter, destination)
        );

        teleporter.sendMessage(Text.literal(
            "§b[NEXUS] §eTeleporting in 3 seconds. Don't move or take damage!"
        ));

        destination.sendMessage(Text.literal("§aTeleport accepted!"));
    }

    public static void deny(ServerPlayerEntity recipient) {

        Request request = requests.remove(recipient.getUuid());

        if (request == null) {
            recipient.sendMessage(Text.literal("§cNo pending TPA request."));
            return;
        }

        ServerPlayerEntity requester =
            recipient.getServer().getPlayerManager()
                .getPlayer(request.requester);

        recipient.sendMessage(Text.literal("§cTPA request denied."));

        if (requester != null) {
            requester.sendMessage(Text.literal("§cYour TPA request was denied."));
        }
    }

    public static void cancel(ServerPlayerEntity sender) {

        UUID recipientId = null;

        for (Map.Entry<UUID, Request> entry : requests.entrySet()) {
            if (entry.getValue().requester.equals(sender.getUuid())) {
                recipientId = entry.getKey();
                break;
            }
        }

        if (recipientId == null) {
            sender.sendMessage(Text.literal("§cYou have no outgoing request."));
            return;
        }

        requests.remove(recipientId);
        sender.sendMessage(Text.literal("§eTPA request cancelled."));

        ServerPlayerEntity recipient =
            sender.getServer().getPlayerManager().getPlayer(recipientId);

        if (recipient != null) {
            recipient.sendMessage(Text.literal("§cThe TPA request was cancelled."));
        }
    }

    public static void toggle(ServerPlayerEntity player) {

        UUID id = player.getUuid();

        if (disabledPlayers.remove(id)) {
            player.sendMessage(Text.literal("§aTPA requests enabled."));
        } else {
            disabledPlayers.add(id);
            player.sendMessage(Text.literal("§cTPA requests disabled."));
        }
    }

    private static void tick(MinecraftServer server) {

        requests.entrySet().removeIf(entry -> {
            Request request = entry.getValue();
            request.ticks--;

            if (request.ticks <= 0) {
                ServerPlayerEntity requester =
                    server.getPlayerManager().getPlayer(request.requester);

                ServerPlayerEntity recipient =
                    server.getPlayerManager().getPlayer(request.recipient);

                if (requester != null) {
                    requester.sendMessage(Text.literal("§cYour TPA request expired."));
                }

                if (recipient != null) {
                    recipient.sendMessage(Text.literal("§cTPA request expired."));
                }

                return true;
            }

            return false;
        });

        countdowns.entrySet().removeIf(entry -> {

            Countdown countdown = entry.getValue();

            ServerPlayerEntity player =
                server.getPlayerManager().getPlayer(countdown.player);

            ServerPlayerEntity destination =
                server.getPlayerManager().getPlayer(countdown.destination);

            if (player == null || destination == null) {
                return true;
            }

            if (player.getPos().squaredDistanceTo(countdown.startPosition) > 0.01
                    || player.getHealth() < countdown.startHealth) {

                player.sendMessage(Text.literal(
                    "§cTeleport cancelled: you moved or took damage."
                ));

                return true;
            }

            countdown.ticks--;

            if (countdown.ticks == 40 || countdown.ticks == 20) {
                player.sendMessage(Text.literal(
                    "§eTeleporting in " + (countdown.ticks / 20) + "..."
                ));
            }

            if (countdown.ticks <= 0) {

                ServerWorld world = (ServerWorld) destination.getWorld();

                player.teleport(
                    world,
                    destination.getX(),
                    destination.getY(),
                    destination.getZ(),
                    destination.getYaw(),
                    destination.getPitch()
                );

                player.sendMessage(Text.literal(
                    "§a[NEXUS] Teleport successful!"
                ));

                return true;
            }

            return false;
        });
    }
}
