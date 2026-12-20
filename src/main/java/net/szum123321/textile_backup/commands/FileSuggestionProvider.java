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

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.szum123321.textile_backup.Globals;
import net.szum123321.textile_backup.core.RestoreableFile;
import net.szum123321.textile_backup.core.Utilities;
import net.szum123321.textile_backup.core.restore.RestoreHelper;

import java.util.concurrent.CompletableFuture;

public final class FileSuggestionProvider {
    /**
     * Minecraft 26.4 serialises suggestion providers to the client. This one depends on server-side data (the list of
     * backups), so it has to be registered as server-only.
     */
    private static final SuggestionProvider<CommandSourceStack> INSTANCE =
            SuggestionProviders.serverOnly(FileSuggestionProvider::getSuggestions);

    private FileSuggestionProvider() {}

    public static SuggestionProvider<CommandSourceStack> Instance() { return INSTANCE; }

    private static CompletableFuture<Suggestions> getSuggestions(MinecraftServer server, CommandContext<? extends SuggestionContext> ctx, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();

        // In 26.4 the context's source is a SuggestionContext rather than a CommandSourceStack.
        Object source = ctx.getSource();

        // The command tree is now visible to everybody, so don't leak backup names and comments to players
        // who are not allowed to use the commands.
        if (source instanceof CommandSourceStack s && !CommandGuard.isAllowed(s))
            return builder.buildFuture();

        var files = RestoreHelper.getAvailableBackups(server);

        boolean sentByPlayer = !(source instanceof CommandSourceStack stack) || Utilities.wasSentByPlayer(stack);

        for (RestoreableFile file: files) {
            String formattedCreationTime = file.getCreationTime().format(Globals.defaultDateTimeFormatter);

            if (formattedCreationTime.startsWith(remaining)) {
                if (sentByPlayer) {  //was typed by player
                    if (file.getComment().isPresent()) {
                        builder.suggest(formattedCreationTime, new LiteralMessage("Comment: " + file.getComment().get()));
                    } else {
                        builder.suggest(formattedCreationTime);
                    }
                } else {  //was typed from server console
                    if (file.getComment().isPresent()) {
                        builder.suggest(file.getCreationTime() + "#" + file.getComment().get());
                    } else {
                        builder.suggest(formattedCreationTime);
                    }
                }
            }
        }

        if("latest".startsWith(remaining) && !files.isEmpty()) //suggest latest
            builder.suggest("latest", new LiteralMessage (
                    files.getLast().getCreationTime().format(Globals.defaultDateTimeFormatter) +
                            (files.getLast().getComment().map(s -> "#" + s).orElse("")))
            );

        return builder.buildFuture();
    }
}
