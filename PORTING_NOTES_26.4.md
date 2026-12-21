# Porting notes: Minecraft 26.3 -> 26.4

Written after the port so a future port (or a new contributor) doesn't have to rediscover this.
Names are Mojang's official names, as used throughout the 26.x versions.

## Versions used

| Component | Version |
|---|---|
| Minecraft | 26.4.1 (`fabric.mod.json` still allows `>=26.4`) |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.170.0+26.4.1 |
| Fabric Loom (`build.gradle`) | 1.19 |
| Gradle (wrapper) | 9.8.0 |
| Cloth Config | 26.4.173 |
| Mod Menu | 22.0.0-rc.3 |

Source for the build requirements: the Fabric blog post for 26.4 (fabricmc.net, 2026-12-08).
26.4.1 is a bugfix release; the code needed no changes for it, only the dependency versions above.

## The one big change: serialized commands

In 26.4 the command tree is serialized with codecs and sent to clients. Brigadier types still
*compile* in `.requires(...)` and `.suggests(...)`, but crash when a world loads. What had to change:

1. **Argument types.** `StringArgumentType` -> `net.minecraft.commands.arguments.StringArgument`.
2. **Suggestion providers.** A provider that depends on server data must be wrapped in
   `SuggestionProviders.serverOnly(...)`. The class lives in `net.minecraft.commands.suggestions`
   (not `...synchronization`, which is where it was before). The lambda receives
   `(MinecraftServer, CommandContext<? extends SuggestionContext>, SuggestionsBuilder)`; the context's
   source is a `SuggestionContext`, not a `CommandSourceStack`. Read `entity()` and `permissions()` from it
   directly (don't cast it). `FileSuggestionProvider` implements `ServerOnlyCustomSuggestion` for this.
3. **Permissions.** `.requires(...)` can no longer hold an arbitrary lambda, so the whitelist /
   blacklist / permission-level / singleplayer logic moved from the command tree to
   `commands/CommandGuard.java` (`canUse(entity, permissions, server)`), which runs at execution time. Every `.executes(...)` is wrapped in
   `CommandGuard.guard(...)`. The root `/backup` has a level-0 `requires` (always true).

Consequences of (3):
- Players without access see `/backup` in tab-complete and get "You do not have permission" when they
  run it. The access rules themselves are unchanged.
- `FileSuggestionProvider` runs the same check and returns nothing to players who aren't allowed, so
  backup names and comments aren't exposed.
- When adding a new command, wrap its `.executes(...)` in `CommandGuard.guard(...)`, or it will be
  runnable by anyone.

## Fixes made while porting that are not 26.4 related

- `CommandGuard.isAllowed` no longer swallows every exception (the old code treated any error as
  "allowed"). Non-entity sources (console, command blocks) are allowed explicitly.
- Console tab-complete suggested `<ISO timestamp>#comment`, which the restore/delete argument can't
  parse. It now suggests the plain formatted timestamp.
- Removed redundant `Commands.sendCommands(player)` calls in the whitelist/blacklist commands.

## How it was tested

- CI build (GitHub Actions, Java 25, `./gradlew build`): passes.
- Singleplayer: world load, `/backup start` (with and without comment), `/backup list`, tab-complete
  for restore/delete, whitelist/blacklist commands, Mod Menu config screen.
- Dedicated server: clean startup (the watchdog mixin still applies), `/backup start` from the console.

Not verified at the time of writing: the non-op denial path on a dedicated server, `/backup restore`,
and console tab-complete after the last fixes.

## Things most likely to break in a future port

- `mixin/DedicatedServerWatchdogMixin` targets a local variable named `l` in `ServerWatchdog.run()`.
  A compile cannot detect a mismatch; it shows up as a crash at dedicated-server startup
  (`defaultRequire: 1`). Singleplayer never loads this mixin.
- `mixin/MinecraftServerSessionAccessor` accesses a server field by name.
- The command API above has changed in each recent version; expect more of it.
- Dependencies (Cloth Config, Mod Menu) lag the Minecraft release by days to weeks. Check that a
  build exists for the target version before starting.

## Known behavior (not a bug in the port)

`BackupScheduler` runs from the server tick. Dedicated servers stop ticking after
`pause-when-empty-seconds` (default 60) with no players, so a "final backup" that was due while the
server was empty fires on the next login. Setting `pause-when-empty-seconds=-1` in
`server.properties` avoids it.

## Workflow that worked

Compile errors appear one stage at a time. Push, read the GitHub Actions log, fix, repeat. A minimal
workflow: `actions/setup-java` (Temurin 25), `chmod +x gradlew && ./gradlew build`, then upload
`build/libs/*.jar` as an artifact.
