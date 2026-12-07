# Modrinth Changelog

```markdown
🚀 X-API v1.4-beta - Changelog

## ✨ New Features
- **Shared GUI Menu Framework (`Menu` & `MenuListener`)**: Added the base `Menu` (`InventoryHolder`) and shared `MenuListener` with border/filler helpers, `open(Player)` Folia/off-thread support, and `isProtectedSlot(int rawSlot)` for semi-editable GUIs (automatically protecting clicks, drags, shift-clicks, and collect-to-cursor).
- **Chat Input & Dynamic Command Filtering**: Added `ChatInputManager` (cancel keywords, `PlayerQuitEvent` cleanup, `unregister()`, offline guards, and Folia entity-thread callbacks) and `CommandFilterListener` (supporting `Supplier<String>` blocked messages for live `/reload` language changes).
- **Shared Suite Utilities & Platform Detection**: Added `PlayerUtil` (`sendActionBar`, `sendComponent`, `sendTitle`, `playSound`), `CommandUtil`, `PermissionUtil` (`getMinIntSuffix` / `getMaxIntSuffix`), `LogUtil`, and `ServerSupport` (`Bukkit`, `Spigot`, `Paper`, `Purpur`, `Folia`).
- **Adventure Gson & JSON Runtime Loading**: Added `adventure-text-serializer-gson` (`provided`) and runtime Libby loading for `adventure-text-serializer-gson` and `adventure-text-serializer-json` (`4.17.0`).
- **Expanded Manager APIs**: Added configurable `versionKey` in `ConfigManager`, `setValuePreservingComments(path, value)`, `LanguageManager` `flatFileNames` (`messages/<lang>.yml`) + `forceNew()` / `forceKeep()`, and matching `XAPI` factory methods.

## ⚡ Improvements
- **Full Cross-Version Compatibility (1.8.8–26.3+)**:
  - Updated `MenuListener` to access `InventoryView#getTopInventory()` and `InventoryClickEvent#getClickedInventory()` safely via reflection (preventing `IncompatibleClassChangeError` on 1.21+ and `NoSuchMethodError` on early 1.8 builds), and clamped chest titles > 32 chars in `Menu` for 1.8.8.
  - Updated `SoundUtil` to support `1.8.8 ↔ 1.9–1.12 ↔ 1.13–26.3+` sound aliases, isolate `Registry`/`NamespacedKey` lookup on 1.14+, and resolve static `Sound` fields without `Sound.valueOf(...)` (`IncompatibleClassChangeError` on 1.21.3+).
  - Updated `ParticleUtil` to isolate 1.9+ `Particle`/`Registry`/`BlockData` APIs with a bidirectional `1.16.5 <-> 1.20.5+` rename map + automatic default particle data, while falling back to `Player.Spigot#playEffect` / `Effect` on 1.8.8.
  - Updated `PlayerUtil#sendTitle` and `TextUtil#sendActionBar` with 1.8.8 NMS packet fallbacks (`PacketPlayOutTitle` / `PacketPlayOutChat`), `CommandFilterListener` with optional 1.13+ `PlayerCommandSendEvent` registration, and `ConfigManager` / `ConfigUpdater` / `LanguageManager` to use `YamlConfiguration#load(Reader)` (avoiding `NoSuchMethodError` on 1.8.8).
- **Full Folia & Scheduler Hardening (`SchedulerUtil`)**: Added `GlobalRegionScheduler` routing when `location == null`, `EntityScheduler.runDelayed` for delayed entity tasks, `AsyncScheduler.runNow`, clamped positive Folia ticks/delays (`>= 1`), public scheduler interface resolution, and null guards for `plugin`, `task`, `player`, and `location`.
- **Per-Plugin Isolated Debug Contexts (`DebugLogger`)**: Added `DebugLogger.forPlugin(Plugin, String)` and `unregister(Plugin)` so plugins sharing X-API never overwrite each other's debug state, with Folia-safe player debug dispatch via `SchedulerUtil.runEntity`.
- **Text & Color Pipeline (`TextUtil`)**: Added lazy Adventure and PlaceholderAPI detection, cached `Audience` reflection (`sendComponent`, `sendActionBar`), case-insensitive legacy codes (`&a`–`&r`, `&k`), short HTML tag support (`<b>`, `<i>`, `<u>`, `<s>`), hex-to-nearest-legacy downsampling on `< 1.16` (1.8.8–1.15.2), hex-preserving `LegacyComponentSerializer` on `1.16+`, and `Matcher.quoteReplacement(...)`.
- **Language Extraction & Fallback (`LanguageManager`)**: Automatically extracts missing bundled languages, recovers from empty/corrupted YAML files, provides key-by-key fallback to the JAR's bundled `en` file, and validates language codes against path traversal.

## 🐛 Bug Fixes
- **Comment-Preserving Config Migration & Tree Merging**: Replaced `ConfigManager.mergeConfig()` (`YamlConfiguration.save`) with `ConfigUpdater.update(...)` + `setValuePreservingComments(...)` to keep `config.yml` comments intact on version bumps, and rewrote `ConfigUpdater` using a hierarchical `PendingNode` tree, multiline block scalar (`|`/`>`) tracking, same-indent list support, quoted key handling, and `\n`/`\r`/`\t` escaping.
- **Adventure-Absent Crash Guard (`TextUtil` & `XAPIPlugin`)**: Checked `ensureAdventure()` before referencing `Component` in `component()`, `format()`, and `toLegacyString()` to avoid `NoClassDefFoundError` when Adventure is missing, and wrapped `XAPI.loadAdventureLibraries()` in `try/catch` inside `XAPIPlugin.onLoad()`.
- **Sound Key & Resource Fixes**: Fixed compound sound keys like `BLOCK_NOTE_BLOCK_PLING` (`block.note_block.pling`), explicitly closed `InputStreamReader` in `LanguageManager.loadFromJarFallback()`, guarded `UpdateChecker` notifications with `plugin.isEnabled()` + main/global-thread dispatch + `-beta` semantic version comparison, and removed UTF-8 mojibake characters.
```

---

# SpigotMC Changelog (BBCode)

```bbcode
[SIZE=6][B][COLOR=#00AAFF]🚀 X-API v1.4-beta - Changelog[/COLOR][/B][/SIZE]

[SIZE=5][B][COLOR=#55FF55]✨ New Features[/COLOR][/B][/SIZE]
[LIST]
[*][B]Shared GUI Menu Framework ([ICODE]Menu[/ICODE] & [ICODE]MenuListener[/ICODE]):[/B] Added the base [ICODE]Menu[/ICODE] ([ICODE]InventoryHolder[/ICODE]) and shared [ICODE]MenuListener[/ICODE] with border/filler helpers, Folia/off-thread [ICODE]open(Player)[/ICODE] support, and [ICODE]isProtectedSlot(int rawSlot)[/ICODE] for semi-editable GUIs (automatically protecting clicks, drags, shift-clicks, and collect-to-cursor).
[*][B]Chat Input & Dynamic Command Filtering:[/B] Added [ICODE]ChatInputManager[/ICODE] (cancel keywords, [ICODE]PlayerQuitEvent[/ICODE] cleanup, [ICODE]unregister()[/ICODE], offline guards, and Folia entity-thread callbacks) and [ICODE]CommandFilterListener[/ICODE] (supporting [ICODE]Supplier<String>[/ICODE] blocked messages for live [ICODE]/reload[/ICODE] language updates).
[*][B]Shared Suite Utilities & Platform Detection:[/B] Added [ICODE]PlayerUtil[/ICODE] ([ICODE]sendActionBar[/ICODE], [ICODE]sendComponent[/ICODE], [ICODE]sendTitle[/ICODE], [ICODE]playSound[/ICODE]), [ICODE]CommandUtil[/ICODE], [ICODE]PermissionUtil[/ICODE] ([ICODE]getMinIntSuffix[/ICODE] / [ICODE]getMaxIntSuffix[/ICODE]), [ICODE]LogUtil[/ICODE], and [ICODE]ServerSupport[/ICODE] ([ICODE]Bukkit[/ICODE], [ICODE]Spigot[/ICODE], [ICODE]Paper[/ICODE], [ICODE]Purpur[/ICODE], [ICODE]Folia[/ICODE]).
[*][B]Adventure Gson & JSON Runtime Loading:[/B] Added [ICODE]adventure-text-serializer-gson[/ICODE] ([ICODE]provided[/ICODE]) and runtime Libby loading for [ICODE]adventure-text-serializer-gson[/ICODE] and [ICODE]adventure-text-serializer-json[/ICODE] ([ICODE]4.17.0[/ICODE]).
[*][B]Expanded Manager APIs:[/B] Added configurable [ICODE]versionKey[/ICODE] in [ICODE]ConfigManager[/ICODE], [ICODE]setValuePreservingComments(path, value)[/ICODE], [ICODE]LanguageManager[/ICODE] [ICODE]flatFileNames[/ICODE] ([ICODE]messages/<lang>.yml[/ICODE]) + [ICODE]forceNew()[/ICODE] / [ICODE]forceKeep()[/ICODE], and matching [ICODE]XAPI[/ICODE] factory methods.
[/LIST]

[SIZE=5][B][COLOR=#FFAA00]⚡ Improvements[/COLOR][/B][/SIZE]
[LIST]
[*][B]Full Cross-Version Compatibility (1.8.8–26.3+):[/B] Updated [ICODE]MenuListener[/ICODE] to access [ICODE]InventoryView#getTopInventory()[/ICODE] and [ICODE]getClickedInventory()[/ICODE] via reflection (avoiding [ICODE]IncompatibleClassChangeError[/ICODE] on 1.21+ and [ICODE]NoSuchMethodError[/ICODE] on 1.8), clamped long menu titles on 1.8.8, added [ICODE]1.8.8 ↔ 1.9–1.12 ↔ 1.13–26.3+[/ICODE] support in [ICODE]SoundUtil[/ICODE] and [ICODE]ParticleUtil[/ICODE] (with 1.8.8 [ICODE]Effect[/ICODE] fallback + 1.20.5+ default data), added 1.8.8 NMS title/actionbar fallbacks in [ICODE]PlayerUtil[/ICODE] / [ICODE]TextUtil[/ICODE], isolated 1.13+ [ICODE]PlayerCommandSendEvent[/ICODE] in [ICODE]CommandFilterListener[/ICODE], and switched YAML loading to [ICODE]YamlConfiguration#load(Reader)[/ICODE] for 1.8.8 safety.
[*][B]Full Folia & Scheduler Hardening ([ICODE]SchedulerUtil[/ICODE]):[/B] Added [ICODE]GlobalRegionScheduler[/ICODE] routing when [ICODE]location == null[/ICODE], [ICODE]EntityScheduler.runDelayed[/ICODE] for delayed entity tasks, [ICODE]AsyncScheduler.runNow[/ICODE], clamped positive Folia ticks/delays ([ICODE]>= 1[/ICODE]), public scheduler interface resolution, and null guards for [ICODE]plugin[/ICODE], [ICODE]task[/ICODE], [ICODE]player[/ICODE], and [ICODE]location[/ICODE].
[*][B]Per-Plugin Isolated Debug Contexts ([ICODE]DebugLogger[/ICODE]):[/B] Added [ICODE]DebugLogger.forPlugin(Plugin, String)[/ICODE] and [ICODE]unregister(Plugin)[/ICODE] so plugins sharing X-API never overwrite each other's debug state, with Folia-safe player debug dispatch via [ICODE]SchedulerUtil.runEntity[/ICODE].
[*][B]Text & Color Pipeline ([ICODE]TextUtil[/ICODE]):[/B] Added lazy Adventure and PlaceholderAPI detection, cached [ICODE]Audience[/ICODE] reflection ([ICODE]sendComponent[/ICODE], [ICODE]sendActionBar[/ICODE]), case-insensitive legacy codes ([ICODE]&a[/ICODE]–[ICODE]&r[/ICODE], [ICODE]&k[/ICODE]), short HTML tag support ([ICODE]<b>[/ICODE], [ICODE]<i>[/ICODE], [ICODE]<u>[/ICODE], [ICODE]<s>[/ICODE]), hex-to-nearest-legacy downsampling on [ICODE]< 1.16[/ICODE] (1.8.8–1.15.2), hex-preserving [ICODE]LegacyComponentSerializer[/ICODE] on [ICODE]1.16+[/ICODE], and [ICODE]Matcher.quoteReplacement(...)[/ICODE].
[*][B]Language Extraction & Fallback ([ICODE]LanguageManager[/ICODE]):[/B] Automatically extracts missing bundled languages, recovers from empty/corrupted YAML files, provides key-by-key fallback to the JAR's bundled [ICODE]en[/ICODE] file, and validates language codes against path traversal.
[/LIST]

[SIZE=5][B][COLOR=#FF5555]🐛 Bug Fixes[/COLOR][/B][/SIZE]
[LIST]
[*][B]Comment-Preserving Config Migration & Tree Merging:[/B] Replaced [ICODE]ConfigManager.mergeConfig()[/ICODE] ([ICODE]YamlConfiguration.save[/ICODE]) with [ICODE]ConfigUpdater.update(...)[/ICODE] + [ICODE]setValuePreservingComments(...)[/ICODE] to keep [ICODE]config.yml[/ICODE] comments intact on version bumps, and rewrote [ICODE]ConfigUpdater[/ICODE] using a hierarchical [ICODE]PendingNode[/ICODE] tree, multiline block scalar ([ICODE]|[/ICODE]/[ICODE]>[/ICODE]) tracking, same-indent list support, quoted key handling, and [ICODE]\n[/ICODE]/[ICODE]\r[/ICODE]/[ICODE]\t[/ICODE] escaping.
[*][B]Adventure-Absent Crash Guard ([ICODE]TextUtil[/ICODE] & [ICODE]XAPIPlugin[/ICODE]):[/B] Checked [ICODE]ensureAdventure()[/ICODE] before referencing [ICODE]Component[/ICODE] in [ICODE]component()[/ICODE], [ICODE]format()[/ICODE], and [ICODE]toLegacyString()[/ICODE] to avoid [ICODE]NoClassDefFoundError[/ICODE] when Adventure is missing, and wrapped [ICODE]XAPI.loadAdventureLibraries()[/ICODE] in [ICODE]try/catch[/ICODE] inside [ICODE]XAPIPlugin.onLoad()[/ICODE].
[*][B]Sound Key & Resource Fixes:[/B] Fixed compound sound keys like [ICODE]BLOCK_NOTE_BLOCK_PLING[/ICODE] ([ICODE]block.note_block.pling[/ICODE]), explicitly closed [ICODE]InputStreamReader[/ICODE] in [ICODE]LanguageManager.loadFromJarFallback()[/ICODE], guarded [ICODE]UpdateChecker[/ICODE] notifications with [ICODE]plugin.isEnabled()[/ICODE] + main/global-thread dispatch + [ICODE]-beta[/ICODE] semantic version comparison, and removed UTF-8 mojibake characters.
[/LIST]
```
