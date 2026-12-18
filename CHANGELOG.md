# Modrinth Changelog

```markdown
🚀 X-API v1.8 - Changelog

## ✨ New Features
- **Unified Integrations (`HookManager`)**: Added reflection-based hooks for **LuckPerms** (prefix, suffix, primary group, group weights), **Vault Chat** (fallback prefixes and groups), **DiscordSRV** (player chat forwarding via `processChatMessage` / `sendDiscordChat` preserving webhooks, avatars, and formats, plus direct channel messages and alerts), and **MiniPlaceholders** tag integration with zero hard dependencies in `pom.xml`.
- **Internal EventBus (`XEventBus`)**: Added a thread-safe, ultra-lightweight internal event bus with global `EventPriority` ordering across event class hierarchies, cancellation support (`XCancellable`), and synchronous/asynchronous dispatches (`XEventBus.global()`, `XAPI.getEventBus()`) for seamless inter-plugin communication across X-Projects.
- **Database & Migration Engine (`DatabaseManager` & `SchemaMigrator`)**: Added connection pooling powered by HikariCP (supporting SQLite, MySQL 8+ with `allowPublicKeyRetrieval` handling, and MariaDB) with runtime driver downloads via Libby (`XAPI.loadDatabaseLibraries`) and automated transactional schema migrations (`V1__init.sql`, `V2__add_column.sql`) tracked in `xapi_schema_history`.

## ⚡ Improvements
- **Menu Anti-Dupe & Click Debounce**: Added client click debouncing (`Menu#isClickDebounceEnabled()`, `Menu#getClickDebounceMillis()`) in `MenuListener` with automatic per-player cooldowns to prevent rapid packet flooding and item duplication exploits.
- **Load-Order Resilient Hooks & `softdepend`**: Declared `softdepend: [Vault, LuckPerms, PlaceholderAPI, MiniPlaceholders, DiscordSRV]` in `plugin.yml` and prevented hooks (`LuckPermsHook`, `VaultChatHook`, `DiscordSRVHook`, `EconomyUtil`, `HookManager`) from permanently caching `false` before target plugins finish enabling.
- **`BossBarUtil` Quit Cleanup**: Automatically cleans up active BossBars and timed tasks on `PlayerQuitEvent`.
- **`/xapi info` Diagnostics**: Expanded runtime status reporting to show hook connectivity for LuckPerms, DiscordSRV, Vault Chat, Vault Economy, PlaceholderAPI, and MiniPlaceholders.

---

🚀 X-API v1.7 - Changelog

## ✨ New Features
- **`LocationUtil` (`com.fabian.xapi.utils.LocationUtil`)**: Added cross-version `Location` serialization (`serialize`, `serializeBlock`, `deserialize`, `save`/`load` YAML helpers), horizontal centering (`center`), block comparison (`isSameBlock`), safe distance checking, and hazard-aware safe-teleport search (`isSafeLocation`, `findSafeLocation`).
- **`CooldownUtil` (`com.fabian.xapi.utils.CooldownUtil`)**: Added thread-safe per-player cooldown management (`XAPI.createCooldownManager()` / `CooldownUtil.create()` / global shortcuts), bypass permission checks, expired cleanup, and human-readable duration formatting (`formatDuration`).
- **`EconomyUtil` (`com.fabian.xapi.utils.EconomyUtil`)**: Added optional reflection-based Vault Economy integration (`isAvailable`, `getBalance`, `has`, `withdraw`, `deposit`, `format`, `getCurrencyName`) with zero hard dependencies.
- **`BossBarUtil` (`com.fabian.xapi.utils.BossBarUtil`)**: Added multi-version BossBar helper (1.9–26.3+ `Bukkit.createBossBar`) with `showTimed(...)` via `SchedulerUtil`, automatic cleanup on plugin disable, and ActionBar fallback on 1.8.8.

## ⚡ Improvements
- **`PlayerUtil.sendTitle`**: Added native Adventure `Audience#showTitle` support via reflection (preserving MiniMessage gradients/RGB on Paper) while keeping legacy & 1.8.8 NMS fallbacks.
- **`SchedulerUtil`**: Guarded all scheduling methods with `!plugin.isEnabled()` checks and caught `IllegalPluginAccessException` during server shutdown/reloads.
- **`Menu` & `MenuListener`**: Added `Menu#allowBottomInventoryClicks()` so read-only menus can optionally allow bottom player-inventory interactions while still blocking shift-clicks and item collections into the menu.
- **`ChatInputManager`**: Added `prompt(...)` overloads accepting a `Predicate<String>` validator and retry `invalidMessage` while preserving remaining timeout tracking.
- **`XAPICommand` (`/xapi`)**: Added `/xapi info` runtime/hook diagnostics and `/xapi debug [on|off]` runtime toggling.

## 🐛 Bug Fixes
- **`CommandUtil`**: Prioritized reading the mutable `knownCommands` field in `getKnownCommands(CommandMap)` before falling back to `getKnownCommands()`, and updated `unregisterCommand(Plugin, String)` to collect matching keys before calling `known.remove(key)` safely (avoiding `UnsupportedOperationException` and `ConcurrentModificationException` on newer Paper/Bukkit builds).

---

🚀 X-API v1.6 - Changelog

## ✨ Improvements
- **Configurable `prefix` & Auto-Updated Config (`config.yml`, `XAPIPlugin`, `XAPICommand`)**: Added `prefix: "&8[&bX-API&8] "` to `config.yml`, merged missing config keys cleanly on startup via `ConfigUpdater`, and updated `/xapi` (`XAPICommand`), join update notifications, and `UpdateChecker` to read the configured `prefix` dynamically.
- **Thread-Safe `UpdateChecker` & Adventure Support**: Moved config/message resolution onto the recipient's main/entity thread (`SchedulerUtil`), added `plugin.isEnabled()` guards before opening the HTTP check, and routed delivery through `TextUtil.sendMessage(...)` to preserve MiniMessage tags on Paper.

## 🐛 Bug Fixes (from v1.5)
- **`ItemBuilder`**: Fixed `durability(short)` losing damage values on MC 1.13+ by syncing `ItemMeta` before/after `setDurability`; restricted `hideAttributes()` to `ItemFlag.HIDE_ATTRIBUTES` (added `hideAllFlags()` for hiding all flags); renamed static `skullOwner(String[, boolean])` to `playerSkull(...)`; and made `glow(false)` revert the fallback glow enchantment and `HIDE_ENCHANTS` flag on `< 1.20.5`.
- **`PaginatedMenu` & `Menu`**: Fixed 1-row (9-slot) layout overlap so slots `1..7` hold content while `0` / `8` host previous/next buttons; eliminated duplicate `getEntries()` invocation on `nextPage()` / `setPage(int)`; passed 1-based `currentPage` to `createPreviousButton` / `createNextButton`; and suppressed spurious `handleClose()` callbacks when `reopenOnPageChange()` reopens the inventory.
- **`FileUtil`**: Guarded `resolveCaseInsensitiveFile(dir, expectedFileName)` against `dir == null` (returning `null` instead of resolving against the server working directory).
- **`InventoryUtil`**: Normalized `createItem(materialSpec, ...)` to uppercase before stripping leading `MINECRAFT:` prefixes so mixed-case namespaces like `Minecraft:` are stripped cleanly.
- **`LanguageManager`**: Added null-line protection in `getMessageList(String)` and moved `TextUtil.applyPapi(...)` before placeholder/`args` substitution on `CommandSender` overloads so player-supplied arguments cannot trigger PlaceholderAPI expansion.

---

🚀 X-API v1.5 - Changelog

## ✨ New Features
- **`FileUtil` (`com.fabian.xapi.utils.FileUtil`)**: Added `sanitizeYamlFileName(String)` and `sanitizeFileName(String)` (blocking `..`, `/`, `\`, `:`, and control characters), `isSafeFileName(String)`, `resolveCaseInsensitiveFile(File, String)`, and `deleteOtherCaseVariants(File, String)`.
- **`LanguageManager`**:
  - Integrated `FileUtil` to eliminate duplicate case-insensitive file lookup and cleanup logic on Linux.
  - Added named placeholder overloads accepting `Map<String, ?>` across `getMessage`, `getColoredMessage`, `getMessageWithPrefix`, `getColoredMessageWithPrefix`, `getMessageList`, and `getColoredMessageList` (supporting `"key"`, `"%key%"`, and `"{key}"` tokens in a single regex pass), plus varargs `get*Named(...)` helpers and `LanguageManager.placeholders(...)` without conflicting with positional `{0}`, `{1}` arguments.
  - Added optional `CommandSender` / `Player` overloads across message and list getters with automatic `TextUtil.applyPapi(...)` resolution when the sender is a `Player`.
  - Updated `forceNew()` and `forceKeep()` to return `int` (updated file count), and `forceNew(String)` / `forceKeep(String)` to return `boolean`.
- **`InventoryUtil` & `ItemBuilder` (1.8.8–26.3+)**: Added cross-version material and `:data` resolution (`matchMaterial`, `createItem(String[, int])`, bidirectional legacy ↔ modern mapping), multi-version Base64/URL/hash and player skull helpers with optional caching (`createTexturedHead`, `createPlayerHead`, `applySkullTexture`, `applySkullOwner`, `clearSkullCache`), reflection-safe `setCustomModelData`, and the fluent `ItemBuilder` (`InventoryUtil.builder(...)`).
- **`CommandUtil`**: Added dynamic command registration and unregistration (`registerCommand(Plugin, name, executor, tabCompleter[, description, usage, permission], aliases...)`, `unregisterCommand(Plugin, name)`, and `getCommandMap()`) with automatic 1.13+ `syncCommands()` updates.
- **`PaginatedMenu` (`com.fabian.xapi.menu.PaginatedMenu`)**: Added paginated GUI base class extending `Menu` with automatic or custom content slots, previous/next page buttons, `nextPage()`, `previousPage()`, `setPage(int)`, and per-slot callbacks via `setItem(int slot, ItemStack item, Consumer<InventoryClickEvent> action)`.
```

---

# SpigotMC Changelog (BBCode)

```bbcode
[SIZE=6][B][COLOR=#00AAFF]🚀 X-API v1.8 - Changelog[/COLOR][/B][/SIZE]

[SIZE=5][B][COLOR=#55FF55]✨ New Features[/COLOR][/B][/SIZE]
[LIST]
[*][B]Unified Integrations (HookManager):[/B] Added reflection-based hooks for [ICODE]LuckPerms[/ICODE] (prefix, suffix, primary group, group weights), [ICODE]Vault Chat[/ICODE] (fallback prefixes and groups), [ICODE]DiscordSRV[/ICODE] (global chat and alert dispatch), and [ICODE]MiniPlaceholders[/ICODE] tag integration without compile-time dependencies.
[*][B]Internal EventBus (XEventBus):[/B] Added a thread-safe, lightweight internal event bus with execution priorities ([ICODE]EventPriority[/ICODE]), cancellation support ([ICODE]XCancellable[/ICODE]), and synchronous/asynchronous dispatches for seamless inter-plugin communication across X-Projects.
[*][B]Database & Migration Engine (DatabaseManager & SchemaMigrator):[/B] Added connection pooling powered by HikariCP (supporting SQLite, MySQL, and MariaDB) with runtime driver downloads via Libby ([ICODE]XAPI.loadDatabaseLibraries[/ICODE]) and automated transactional schema migrations ([ICODE]V1__init.sql[/ICODE]) tracked in [ICODE]xapi_schema_history[/ICODE].
[/LIST]

[SIZE=5][B][COLOR=#FFAA00]⚡ Improvements[/COLOR][/B][/SIZE]
[LIST]
[*][B]Menu Anti-Dupe & Click Debounce:[/B] Added client click debouncing ([ICODE]Menu#isClickDebounceEnabled()[/ICODE], [ICODE]Menu#getClickDebounceMillis()[/ICODE]) in [ICODE]MenuListener[/ICODE] with per-player cooldowns to prevent rapid packet flooding and item duplication exploits.
[*][B]/xapi info Diagnostics:[/B] Expanded runtime status reporting to show hook connectivity for LuckPerms, DiscordSRV, Vault Chat, Vault Economy, PlaceholderAPI, and MiniPlaceholders.
[/LIST]

[SIZE=6][B][COLOR=#00AAFF]🚀 X-API v1.7 - Changelog[/COLOR][/B][/SIZE]

[SIZE=5][B][COLOR=#55FF55]✨ New Features[/COLOR][/B][/SIZE]
[LIST]
[*][B]LocationUtil:[/B] Added cross-version [ICODE]Location[/ICODE] serialization ([ICODE]serialize[/ICODE], [ICODE]deserialize[/ICODE], YAML [ICODE]save[/ICODE]/[ICODE]load[/ICODE]), [ICODE]center[/ICODE], [ICODE]isSameBlock[/ICODE], and safe-teleport search ([ICODE]isSafeLocation[/ICODE], [ICODE]findSafeLocation[/ICODE]).
[*][B]CooldownUtil:[/B] Added thread-safe per-player cooldown tracking ([ICODE]XAPI.createCooldownManager()[/ICODE]), bypass permission support, and human-readable duration formatting ([ICODE]formatDuration[/ICODE]).
[*][B]EconomyUtil:[/B] Added optional reflection-based Vault Economy bridge with zero hard dependencies.
[*][B]BossBarUtil:[/B] Added multi-version BossBar helper (1.9–26.3+) with [ICODE]showTimed(...)[/ICODE], disable cleanup, and 1.8.8 ActionBar fallback.
[/LIST]

[SIZE=5][B][COLOR=#FFAA00]⚡ Improvements[/COLOR][/B][/SIZE]
[LIST]
[*][B]PlayerUtil:[/B] Added native Adventure [ICODE]showTitle[/ICODE] support via reflection for MiniMessage/RGB titles while keeping 1.8.8–26.3+ fallbacks.
[*][B]SchedulerUtil:[/B] Guarded task scheduling with [ICODE]!plugin.isEnabled()[/ICODE] and [ICODE]IllegalPluginAccessException[/ICODE] protection.
[*][B]Menu & MenuListener:[/B] Added [ICODE]allowBottomInventoryClicks()[/ICODE] option for read-only GUIs.
[*][B]ChatInputManager:[/B] Added [ICODE]Predicate<String>[/ICODE] validation with automatic retry and [ICODE]invalidMessage[/ICODE].
[*][B]/xapi Command:[/B] Added [ICODE]/xapi info[/ICODE] diagnostics and [ICODE]/xapi debug [on|off][/ICODE] runtime toggling.
[/LIST]

[SIZE=5][B][COLOR=#FF5555]🐛 Bug Fixes[/COLOR][/B][/SIZE]
[LIST]
[*][B]CommandUtil:[/B] Prioritized reading the mutable [ICODE]knownCommands[/ICODE] field in [ICODE]getKnownCommands(CommandMap)[/ICODE] before falling back to [ICODE]getKnownCommands()[/ICODE], and updated [ICODE]unregisterCommand(Plugin, String)[/ICODE] to collect matching keys first and remove them safely via [ICODE]known.remove(key)[/ICODE].
[/LIST]

[SIZE=6][B][COLOR=#00AAFF]🚀 X-API v1.6 - Changelog[/COLOR][/B][/SIZE]

[SIZE=5][B][COLOR=#FFAA00]✨ Improvements[/COLOR][/B][/SIZE]
[LIST]
[*][B]Configurable [ICODE]prefix[/ICODE] & Auto-Updated Config ([ICODE]config.yml[/ICODE], [ICODE]XAPIPlugin[/ICODE], [ICODE]XAPICommand[/ICODE]):[/B] Added [ICODE]prefix: "&8[&bX-API&8] "[/ICODE] to [ICODE]config.yml[/ICODE], merged missing keys on startup via [ICODE]ConfigUpdater[/ICODE], and updated [ICODE]/xapi[/ICODE], join update notices, and [ICODE]UpdateChecker[/ICODE] to use the configured prefix.
[*][B]Thread-Safe [ICODE]UpdateChecker[/ICODE] & Adventure Support:[/B] Moved config/message resolution onto the recipient's main/entity thread, guarded [ICODE]checkForUpdates[/ICODE] with [ICODE]plugin.isEnabled()[/ICODE], and routed output through [ICODE]TextUtil.sendMessage(...)[/ICODE] so MiniMessage tags render cleanly on Paper.
[/LIST]

[SIZE=5][B][COLOR=#FF5555]🐛 Bug Fixes (from v1.5)[/COLOR][/B][/SIZE]
[LIST]
[*][B]ItemBuilder:[/B] Fixed [ICODE]durability(short)[/ICODE] losing damage values on MC 1.13+ by syncing [ICODE]ItemMeta[/ICODE] before/after [ICODE]setDurability[/ICODE]; restricted [ICODE]hideAttributes()[/ICODE] to [ICODE]ItemFlag.HIDE_ATTRIBUTES[/ICODE] (added [ICODE]hideAllFlags()[/ICODE] for all flags); renamed static [ICODE]skullOwner(String[, boolean])[/ICODE] to [ICODE]playerSkull(...)[/ICODE]; and made [ICODE]glow(false)[/ICODE] revert the fallback glow enchantment and [ICODE]HIDE_ENCHANTS[/ICODE] flag on [ICODE]< 1.20.5[/ICODE].
[*][B]PaginatedMenu & Menu:[/B] Fixed 1-row (9-slot) layout overlap so slots [ICODE]1..7[/ICODE] hold content while [ICODE]0[/ICODE] / [ICODE]8[/ICODE] host previous/next buttons; eliminated duplicate [ICODE]getEntries()[/ICODE] calls on [ICODE]nextPage()[/ICODE] / [ICODE]setPage(int)[/ICODE]; passed 1-based [ICODE]currentPage[/ICODE] to [ICODE]createPreviousButton[/ICODE] / [ICODE]createNextButton[/ICODE]; and suppressed spurious [ICODE]handleClose()[/ICODE] callbacks when [ICODE]reopenOnPageChange()[/ICODE] reopens the inventory.
[*][B]FileUtil:[/B] Guarded [ICODE]resolveCaseInsensitiveFile(dir, expectedFileName)[/ICODE] against [ICODE]dir == null[/ICODE] instead of resolving against the server working directory.
[*][B]InventoryUtil:[/B] Normalized [ICODE]createItem(materialSpec, ...)[/ICODE] to uppercase before stripping leading [ICODE]MINECRAFT:[/ICODE] prefixes so mixed-case prefixes like [ICODE]Minecraft:[/ICODE] are stripped cleanly.
[*][B]LanguageManager:[/B] Added null-line protection in [ICODE]getMessageList(String)[/ICODE] and moved [ICODE]TextUtil.applyPapi(...)[/ICODE] before placeholder/[ICODE]args[/ICODE] substitution on [ICODE]CommandSender[/ICODE] overloads so player-supplied arguments cannot evaluate PlaceholderAPI placeholders.
[/LIST]

[SIZE=6][B][COLOR=#00AAFF]🚀 X-API v1.5 - Changelog[/COLOR][/B][/SIZE]

[SIZE=5][B][COLOR=#55FF55]✨ New Features[/COLOR][/B][/SIZE]
[LIST]
[*][B]FileUtil ([ICODE]com.fabian.xapi.utils.FileUtil[/ICODE]):[/B] Added [ICODE]sanitizeYamlFileName(String)[/ICODE] and [ICODE]sanitizeFileName(String)[/ICODE] (blocking [ICODE]..[/ICODE], [ICODE]/[/ICODE], [ICODE]\[/ICODE], [ICODE]:[/ICODE], and control characters), [ICODE]isSafeFileName(String)[/ICODE], [ICODE]resolveCaseInsensitiveFile(File, String)[/ICODE], and [ICODE]deleteOtherCaseVariants(File, String)[/ICODE].
[*][B]LanguageManager:[/B] Integrated [ICODE]FileUtil[/ICODE] for Linux case-insensitive file lookup/cleanup; added named placeholder overloads ([ICODE]Map<String, ?>[/ICODE], [ICODE]get*Named(...)[/ICODE], and [ICODE]LanguageManager.placeholders(...)[/ICODE]) across [ICODE]getMessage[/ICODE], [ICODE]getColoredMessage[/ICODE], [ICODE]getMessageWithPrefix[/ICODE], [ICODE]getColoredMessageWithPrefix[/ICODE], [ICODE]getMessageList[/ICODE], and [ICODE]getColoredMessageList[/ICODE] without conflicting with [ICODE]{0}[/ICODE]/[ICODE]{1}[/ICODE]; added [ICODE]CommandSender[/ICODE]/[ICODE]Player[/ICODE] overloads with automatic [ICODE]TextUtil.applyPapi(...)[/ICODE]; and updated [ICODE]forceNew()[/ICODE] / [ICODE]forceKeep()[/ICODE] to return [ICODE]int[/ICODE] and [ICODE]forceNew(String)[/ICODE] / [ICODE]forceKeep(String)[/ICODE] to return [ICODE]boolean[/ICODE].
[*][B]InventoryUtil & ItemBuilder (1.8.8–26.3+):[/B] Added cross-version material and [ICODE]:data[/ICODE] resolution ([ICODE]matchMaterial[/ICODE], [ICODE]createItem(String[, int])[/ICODE], bidirectional legacy ↔ modern mapping), multi-version Base64/URL/hash and player skull helpers with optional caching ([ICODE]createTexturedHead[/ICODE], [ICODE]createPlayerHead[/ICODE], [ICODE]applySkullTexture[/ICODE], [ICODE]applySkullOwner[/ICODE], [ICODE]clearSkullCache[/ICODE]), reflection-safe [ICODE]setCustomModelData[/ICODE], and fluent [ICODE]ItemBuilder[/ICODE] ([ICODE]InventoryUtil.builder(...)[/ICODE]).
[*][B]CommandUtil:[/B] Added dynamic command registration and unregistration ([ICODE]registerCommand(Plugin, name, executor, tabCompleter[, description, usage, permission], aliases...)[/ICODE], [ICODE]unregisterCommand(Plugin, name)[/ICODE], and [ICODE]getCommandMap()[/ICODE]) with automatic 1.13+ [ICODE]syncCommands()[/ICODE] updates.
[*][B]PaginatedMenu ([ICODE]com.fabian.xapi.menu.PaginatedMenu[/ICODE]):[/B] Added paginated GUI base class extending [ICODE]Menu[/ICODE] with automatic or custom content slots, previous/next page buttons, [ICODE]nextPage()[/ICODE], [ICODE]previousPage()[/ICODE], [ICODE]setPage(int)[/ICODE], and per-slot callbacks via [ICODE]setItem(int slot, ItemStack item, Consumer<InventoryClickEvent> action)[/ICODE].
[/LIST]
```
