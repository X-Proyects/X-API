# Modrinth Changelog

```markdown
🚀 X-API v1.4-beta - Changelog (from v1.3-beta)

## ✨ New Features
- **Full Cross-Version Compatibility (1.8.8–26.3+)**:
  - `Menu` & `MenuListener`: Reflective `InventoryView#getTopInventory()` and `InventoryClickEvent#getClickedInventory()` fallback (preventing `IncompatibleClassChangeError` on 1.21+ and `NoSuchMethodError` on early 1.8 builds), `AIR`/`CAVE_AIR`/`VOID_AIR` item detection, and automatic 32-character chest title clamping on 1.8.8.
  - `SoundUtil`: Cross-version `1.8.8 ↔ 1.9–1.12 ↔ 1.13–26.3+` alias groups, isolated `Registry`/`NamespacedKey` lookup + lazy normalized `Registry` index (resolving compound keys like `BLOCK_NOTE_BLOCK_PLING` automatically), static `Sound` field resolution without `Sound.valueOf(...)` (preventing `IncompatibleClassChangeError` on 1.21.3+), and string-based `playSound` fallback for custom/resource-pack sounds.
  - `ParticleUtil`: 1.8.8 `Player.Spigot#playEffect` / `Effect` fallback, isolated 1.9+ `Particle` and 1.14+ `Registry` lookup, bidirectional `1.16.5 <-> 1.20.5+` particle rename map, and reflective default particle data (`DustOptions`, `DustTransition`, `BlockData`, 1.9–1.12.2 `MaterialData`, `ItemStack`, `Color`).
  - `PlayerUtil` & `TextUtil`: 1.8.8–1.10.2 NMS fallbacks (`PacketPlayOutTitle` / `PacketPlayOutChat`), Spigot `BungeeActionBarSupport`, and Paper `Audience` reflection.
  - `CommandFilterListener`: Isolated 1.13+ `PlayerCommandSendEvent` registration in `CommandSend113Listener` while preserving `PlayerCommandPreprocessEvent` filtering on 1.8.8–1.12.2.
- **Semi-Editable Menu Slot Protection (`Menu` & `MenuListener`)**: Added `Menu#isProtectedSlot(int rawSlot)` for menus with `cancelAllClicks() == false`, automatically blocking clicks, drags, shift-clicks into protected slots, and `COLLECT_TO_CURSOR` pickups.
- **Dynamic Command Filtering & Chat Input Hardening**: Added `Supplier<String>` blocked-message constructors + `unregister()` in `CommandFilterListener` for live `/reload` language changes, plus `unregister()`, offline-player `prompt()` guards, null checks, and cleanup in `ChatInputManager`.
- **Expanded Config, Language & Library APIs**:
  - `ConfigManager`: Added configurable `versionKey` (`ConfigManager(Plugin, String)` / `XAPI.createConfigManager(Plugin, String)`) and `setValuePreservingComments(path, value)`.
  - `LanguageManager`: Added `flatFileNames` (`messages/<lang>.yml`), `setPrefix(String)`, `reload(language, prefix)`, `forceNew()` / `forceNew(lang)`, `forceKeep()` / `forceKeep(lang)`, `getMessageRaw()`, `getMessageWithPrefix()`, key-by-key JAR `en` fallback, and language-code path-traversal validation.
  - `XAPI`: Added `XAPI.addRepository(String)`, `adventure-text-serializer-gson` (`provided`), and runtime Libby loading for `adventure-text-serializer-gson` (`4.17.0`), `adventure-text-serializer-json` (`4.17.0`), and `option` (`1.0.0`).

## ⚡ Improvements
- **Adventure Isolation & Legacy Color Pipeline (`TextUtil` & `XAPIPlugin`)**: Isolated all `MiniMessage`, `LegacyComponentSerializer`, `Audience`, and `Component` internals inside `AdventureBridge` for offline Spigot safety; added hex-to-nearest-legacy (`&0`–`&f`) downsampling on `< 1.16` (1.8.8–1.15.2), hex-preserving serialization on `1.16+`, case-insensitive legacy codes (`&a`–`&r`, `&k`), short HTML tags (`<b>`, `<i>`, `<u>`, `<s>`), and `Matcher.quoteReplacement(...)`. Wrapped `XAPI.loadAdventureLibraries()` in `try/catch` in `XAPIPlugin.onLoad()`.
- **Tree-Based YAML Updating (`ConfigUpdater`)**: Rewrote `ConfigUpdater` with a hierarchical `PendingNode` / `AnchorGroup` insertion tree, empty-section (`{}`) emission and expansion, recursive `Map` / `ConfigurationSection` YAML flow formatting, multiline block scalar (`|`/`>`) tracking, same-indent list support, quoted key parsing, and `\n`/`\r`/`\t` escaping.
- **Folia & Scheduler Hardening (`SchedulerUtil`)**: Clamped Folia delays/periods (`>= 1`), cached `asyncRunNowMethod`, resolved public Folia scheduler interfaces (`resolveClass`), routed `location == null` safely to `GlobalRegionScheduler`, and added null guards across scheduler methods.
- **1.8.8-Safe YAML Loading & Lifecycle Cleanup**: Switched YAML validation/fallback loading in `ConfigManager`, `ConfigUpdater`, and `LanguageManager` to `YamlConfiguration#load(Reader)`, added `Metrics#shutdown()` and `DebugLogger.unregister(this)` in `XAPIPlugin.onDisable()`, and removed residual non-Java template files from the repository.

## 🐛 Bug Fixes
- **Comment Wipe on Config Version Bump**: Fixed `ConfigManager.mergeConfig()` calling `YamlConfiguration.save()` and erasing `config.yml` comments; now updates via `ConfigUpdater.update(...)` + `setValuePreservingComments(versionKey, newCode)`.
- **Sibling Subsection Ordering & YAML Corruption**: Fixed `ConfigUpdater` placing newly added sibling keys under the wrong parent section and mishandling `|`/`>` block scalars, lists, inline comments, and nested maps.
- **Adventure-Absent `NoClassDefFoundError` (`TextUtil`)**: Fixed `component()`, `format()`, `toLegacyString()`, `translateColors()`, `sendMessage()`, and `sendActionBar()` referencing Adventure classes directly before validating availability on offline Spigot servers.
- **MC 1.9–1.12.2 Particle & 1.21+ Compatibility Crashes**: Fixed `ParticleUtil` crashing with `NoClassDefFoundError` on `BlockData` / `Particle.DustOptions` in 1.9–1.12.2, `MenuListener` crashing with `IncompatibleClassChangeError` on 1.21+ `InventoryView`, and `SoundUtil` crashing on `Sound.valueOf` (1.21.3+) or missing compound sound keys.
- **Folia Inventory Threading (`Menu`)**: Moved `Bukkit.createInventory(...)` and `setMenuItems()` inside `SchedulerUtil.runEntity` in `Menu#open(Player)` so off-thread / Folia calls never build menus outside the entity region.
- **UpdateChecker, Stream Leaks & Mojibake**: Fixed `-beta` pre-release semantic comparison (`1.3-beta` < `1.3`), read update HTTP streams in UTF-8, guarded notifications with `plugin.isEnabled()` and thread routing, explicitly closed `InputStreamReader` in `LanguageManager.loadFromJarFallback()`, and stripped UTF-8 mojibake characters.
```

---

# SpigotMC Changelog (BBCode)

```bbcode
[SIZE=6][B][COLOR=#00AAFF]🚀 X-API v1.4-beta - Changelog (from v1.3-beta)[/COLOR][/B][/SIZE]

[SIZE=5][B][COLOR=#55FF55]✨ New Features[/COLOR][/B][/SIZE]
[LIST]
[*][B]Full Cross-Version Compatibility (1.8.8–26.3+):[/B] Updated [ICODE]MenuListener[/ICODE] & [ICODE]Menu[/ICODE] with reflective [ICODE]InventoryView#getTopInventory()[/ICODE] and [ICODE]getClickedInventory()[/ICODE] fallback (1.8–1.21+ safe), [ICODE]AIR[/ICODE] variants detection, and 1.8.8 32-char title clamping; [ICODE]SoundUtil[/ICODE] with [ICODE]1.8.8 ↔ 1.9–1.12 ↔ 1.13–26.3+[/ICODE] aliases, normalized [ICODE]Registry[/ICODE] index, static field lookup without [ICODE]Sound.valueOf[/ICODE], and string [ICODE]playSound[/ICODE] fallback; [ICODE]ParticleUtil[/ICODE] with 1.8.8 [ICODE]Effect[/ICODE] fallback, bidirectional [ICODE]1.16.5 <-> 1.20.5+[/ICODE] mapping, and reflective default data ([ICODE]DustOptions[/ICODE], [ICODE]DustTransition[/ICODE], [ICODE]BlockData[/ICODE], 1.9–1.12.2 [ICODE]MaterialData[/ICODE]); [ICODE]PlayerUtil[/ICODE]/[ICODE]TextUtil[/ICODE] with 1.8.8 NMS title/actionbar packets; and [ICODE]CommandFilterListener[/ICODE] with isolated 1.13+ [ICODE]PlayerCommandSendEvent[/ICODE].
[*][B]Semi-Editable Menu Slot Protection ([ICODE]Menu[/ICODE] & [ICODE]MenuListener[/ICODE]):[/B] Added [ICODE]Menu#isProtectedSlot(int rawSlot)[/ICODE] for menus with [ICODE]cancelAllClicks() == false[/ICODE], automatically blocking clicks, drags, shift-clicks into protected slots, and [ICODE]COLLECT_TO_CURSOR[/ICODE] pickups.
[*][B]Dynamic Command Filtering & Chat Input Hardening:[/B] Added [ICODE]Supplier<String>[/ICODE] blocked-message constructors + [ICODE]unregister()[/ICODE] in [ICODE]CommandFilterListener[/ICODE] for live [ICODE]/reload[/ICODE] language updates, plus [ICODE]unregister()[/ICODE], offline-player [ICODE]prompt()[/ICODE] guards, null checks, and cleanup in [ICODE]ChatInputManager[/ICODE].
[*][B]Expanded Config, Language & Library APIs:[/B] Added configurable [ICODE]versionKey[/ICODE] and [ICODE]setValuePreservingComments(path, value)[/ICODE] in [ICODE]ConfigManager[/ICODE]; [ICODE]flatFileNames[/ICODE] ([ICODE]messages/<lang>.yml[/ICODE]), [ICODE]setPrefix(String)[/ICODE], [ICODE]reload(language, prefix)[/ICODE], [ICODE]forceNew()[/ICODE] / [ICODE]forceNew(lang)[/ICODE], [ICODE]forceKeep()[/ICODE] / [ICODE]forceKeep(lang)[/ICODE], JAR [ICODE]en[/ICODE] fallback, and path-traversal validation in [ICODE]LanguageManager[/ICODE]; plus [ICODE]XAPI.addRepository(String)[/ICODE], [ICODE]adventure-text-serializer-gson[/ICODE], [ICODE]adventure-text-serializer-json[/ICODE], and [ICODE]option:1.0.0[/ICODE].
[/LIST]

[SIZE=5][B][COLOR=#FFAA00]⚡ Improvements[/COLOR][/B][/SIZE]
[LIST]
[*][B]Adventure Isolation & Legacy Color Pipeline ([ICODE]TextUtil[/ICODE] & [ICODE]XAPIPlugin[/ICODE]):[/B] Isolated all [ICODE]MiniMessage[/ICODE], [ICODE]LegacyComponentSerializer[/ICODE], [ICODE]Audience[/ICODE], and [ICODE]Component[/ICODE] internals inside [ICODE]AdventureBridge[/ICODE] for offline Spigot safety; added hex-to-nearest-legacy ([ICODE]&0[/ICODE]–[ICODE]&f[/ICODE]) downsampling on [ICODE]< 1.16[/ICODE], hex-preserving serialization on [ICODE]1.16+[/ICODE], case-insensitive [ICODE]&[/ICODE] codes, short HTML tags ([ICODE]<b>[/ICODE], [ICODE]<i>[/ICODE], [ICODE]<u>[/ICODE], [ICODE]<s>[/ICODE]), and [ICODE]Matcher.quoteReplacement(...)[/ICODE]; wrapped [ICODE]XAPI.loadAdventureLibraries()[/ICODE] in [ICODE]try/catch[/ICODE].
[*][B]Tree-Based YAML Updating ([ICODE]ConfigUpdater[/ICODE]):[/B] Rewrote [ICODE]ConfigUpdater[/ICODE] with a hierarchical [ICODE]PendingNode[/ICODE] / [ICODE]AnchorGroup[/ICODE] tree, empty-section ([ICODE]{}[/ICODE]) emission and expansion, recursive [ICODE]Map[/ICODE] / [ICODE]ConfigurationSection[/ICODE] YAML flow formatting, block scalar ([ICODE]|[/ICODE]/[ICODE]>[/ICODE]) tracking, same-indent list support, quoted key parsing, and [ICODE]\n[/ICODE]/[ICODE]\r[/ICODE]/[ICODE]\t[/ICODE] escaping.
[*][B]Folia & Scheduler Hardening ([ICODE]SchedulerUtil[/ICODE]):[/B] Clamped Folia delays/periods ([ICODE]>= 1[/ICODE]), cached [ICODE]asyncRunNowMethod[/ICODE], resolved public Folia scheduler interfaces, routed [ICODE]location == null[/ICODE] safely to [ICODE]GlobalRegionScheduler[/ICODE], and added null guards across scheduler methods.
[*][B]1.8.8-Safe YAML Loading & Lifecycle Cleanup:[/B] Switched YAML loading to [ICODE]YamlConfiguration#load(Reader)[/ICODE], added [ICODE]Metrics#shutdown()[/ICODE] and [ICODE]DebugLogger.unregister(this)[/ICODE] in [ICODE]XAPIPlugin.onDisable()[/ICODE], and cleaned up residual non-Java template files.
[/LIST]

[SIZE=5][B][COLOR=#FF5555]🐛 Bug Fixes[/COLOR][/B][/SIZE]
[LIST]
[*][B]Comment Wipe on Config Version Bump:[/B] Fixed [ICODE]ConfigManager.mergeConfig()[/ICODE] erasing [ICODE]config.yml[/ICODE] comments by migrating to [ICODE]ConfigUpdater.update(...)[/ICODE] + [ICODE]setValuePreservingComments(versionKey, newCode)[/ICODE].
[*][B]Sibling Subsection Ordering & YAML Corruption:[/B] Fixed [ICODE]ConfigUpdater[/ICODE] misplacing new sibling sections and mishandling [ICODE]|[/ICODE]/[ICODE]>[/ICODE] block scalars, lists, inline comments, and nested maps.
[*][B]Adventure-Absent [ICODE]NoClassDefFoundError[/ICODE] ([ICODE]TextUtil[/ICODE]):[/B] Fixed [ICODE]component()[/ICODE], [ICODE]format()[/ICODE], [ICODE]toLegacyString()[/ICODE], [ICODE]translateColors()[/ICODE], [ICODE]sendMessage()[/ICODE], and [ICODE]sendActionBar()[/ICODE] failing when Adventure is missing on Spigot.
[*][B]MC 1.9–1.12.2 Particle & 1.21+ Compatibility Crashes:[/B] Fixed [ICODE]ParticleUtil[/ICODE] crashing on [ICODE]BlockData[/ICODE] / [ICODE]Particle.DustOptions[/ICODE] in 1.9–1.12.2, [ICODE]MenuListener[/ICODE] throwing [ICODE]IncompatibleClassChangeError[/ICODE] on 1.21+ [ICODE]InventoryView[/ICODE], and [ICODE]SoundUtil[/ICODE] failing on [ICODE]Sound.valueOf[/ICODE] (1.21.3+) or compound sound keys.
[*][B]Folia Inventory Threading ([ICODE]Menu[/ICODE]):[/B] Moved [ICODE]Bukkit.createInventory(...)[/ICODE] and [ICODE]setMenuItems()[/ICODE] inside [ICODE]SchedulerUtil.runEntity[/ICODE] in [ICODE]Menu#open(Player)[/ICODE].
[*][B]UpdateChecker, Stream Leaks & Mojibake:[/B] Fixed [ICODE]-beta[/ICODE] semantic comparison ([ICODE]1.3-beta[/ICODE] < [ICODE]1.3[/ICODE]), read HTTP responses in UTF-8, guarded notifications with [ICODE]plugin.isEnabled()[/ICODE] and thread dispatch, closed [ICODE]InputStreamReader[/ICODE] in [ICODE]LanguageManager.loadFromJarFallback()[/ICODE], and removed UTF-8 mojibake.
[/LIST]
```
