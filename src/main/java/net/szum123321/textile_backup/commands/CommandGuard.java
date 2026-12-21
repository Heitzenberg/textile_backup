/*
 * A simple backup mod for Fabric
 * Copyright (C)  2022   Szum123321
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.szum123321.textile_backup.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permission.HasCommandLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.entity.Entity;
import net.szum123321.textile_backup.config.ConfigHelper;

import javax.annotation.Nullable;

/**
 * Since Minecraft 26.4 the command tree (including its permission checks) is serialised and sent to the clients,
 * so {@code .requires(...)} can no longer hold an arbitrary lambda. The whitelist/blacklist/singleplayer logic
 * therefore has to be evaluated when a command is executed instead of when the tree is built.
 */
public final class CommandGuard {
    private static final ConfigHelper config = ConfigHelper.INSTANCE;

    private static final SimpleCommandExceptionType NOT_ALLOWED =
            new SimpleCommandExceptionType(Component.literal("You do not have permission to use this command."));

    private CommandGuard() {}

    public static boolean isAllowed(CommandSourceStack source) {
        return canUse(source.getEntity(), source.permissions(), source.getServer());
    }

    /**
     * Takes the pieces separately so it can also be used by suggestion providers, whose source is a
     * {@link net.minecraft.commands.suggestions.SuggestionContext} and not a {@link CommandSourceStack}.
     */
    public static boolean canUse(@Nullable Entity entity, PermissionSet permissions, MinecraftServer server) {
        // Server console, command blocks etc. are not bound by the player lists.
        if (entity == null) return true;

        String name = entity.getScoreboardName();

        return ((config.get().playerWhitelist.contains(name) ||
                permissions.hasPermission(
                        new HasCommandLevel(PermissionLevel.byId(config.get().permissionLevel)))) &&
                !config.get().playerBlacklist.contains(name)) ||
                (server.isSingleplayer() && config.get().alwaysSingleplayerAllowed);
    }

    public static Command<CommandSourceStack> guard(Command<CommandSourceStack> command) {
        return ctx -> {
            if (!isAllowed(ctx.getSource())) throw NOT_ALLOWED.create();

            return command.run(ctx);
        };
    }
}
