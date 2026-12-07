package com.fabian.xapi.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * X-Proyects Unified Config Updater (canonical implementation).
 * <p>
 * Identical across every X-Proyects plugin — only the package changes.
 * <p>
 * Updates a local YAML file by adding missing keys from a bundled resource
 * while PRESERVING existing values and comments.
 * <p>
 * FIX vs. legacy versions: missing nested keys are now inserted INSIDE their
 * parent section (at the correct indentation point), instead of being blindly
 * appended to the end of the file — which used to attach them to whatever
 * section happened to be last, corrupting the YAML structure.
 */
public final class ConfigUpdater {

    private ConfigUpdater() {
        // Static utility class — no instances
    }

    /**
     * Updates a local YAML file by adding missing keys from a resource file.
     * Existing keys keep their on-disk values; comments are preserved.
     */
    public static void update(Plugin plugin, String resourcePath, String fileName) {
        update(plugin, resourcePath, new File(plugin.getDataFolder(), fileName));
    }

    public static void update(Plugin plugin, String resourcePath, File diskFile) {
        if (!diskFile.exists())
            return;

        try {
            YamlConfiguration resConfig = null;
            try (InputStream resourceStream = plugin.getResource(resourcePath)) {
                if (resourceStream == null)
                    return;

                try (InputStreamReader resReader = new InputStreamReader(resourceStream, StandardCharsets.UTF_8)) {
                    resConfig = new YamlConfiguration();
                    resConfig.load(resReader);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to update " + diskFile.getName() + ": " + e.getMessage());
                return;
            }

            if (resConfig == null) return;

            YamlConfiguration diskConfig = new YamlConfiguration();
            try (InputStreamReader reader = new InputStreamReader(new FileInputStream(diskFile),
                    StandardCharsets.UTF_8)) {
                diskConfig.load(reader);
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to read disk config " + diskFile.getName() + ": " + e.getMessage()
                        + " — Skipping update to prevent data loss.");
                return;
            }

            updateHierarchicalFile(diskFile, diskConfig, resConfig);

        } catch (Exception e) {
            plugin.getLogger().warning("Failed to update " + diskFile.getName() + ": " + e.getMessage());
        }
    }

    /**
     * Inserts each missing key inside its parent section (or appends top-level missing keys)
     * while preserving all existing disk keys (including custom admin keys), values, and comments.
     */
    private static void updateHierarchicalFile(File diskFile,
                                               YamlConfiguration diskConfig, YamlConfiguration resConfig) throws IOException {

        // Collect missing keys (skip non-empty ConfigurationSections; children create their parent headers)
        Map<String, Object> missing = new LinkedHashMap<>();
        for (String key : resConfig.getKeys(true)) {
            if (!diskConfig.contains(key)) {
                Object val = resConfig.get(key);
                if (val instanceof ConfigurationSection && !((ConfigurationSection) val).getKeys(false).isEmpty()) {
                    continue;
                }
                missing.put(key, val);
            }
        }

        if (missing.isEmpty())
            return;

        // Read the on-disk lines
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(diskFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }

        int indentStep = detectIndentStep(lines);

        // Map: dotted section path -> index of the first line of its block
        Map<String, Integer> sectionLineIndex = new LinkedHashMap<>();
        List<int[]> indentStack = new ArrayList<>();
        List<String> pathStack = new ArrayList<>();
        int blockScalarIndent = -1;

        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) continue;

            int indent = countLeadingSpaces(raw);

            if (blockScalarIndent != -1) {
                if (indent > blockScalarIndent) {
                    continue;
                }
                blockScalarIndent = -1;
            }

            if (trimmed.startsWith("#")) continue;

            // Strip unquoted inline comment before inspecting structure
            String effective = stripInlineComment(trimmed);
            int colonIndex = findKeyColonIndex(effective);
            if (colonIndex == -1) continue;

            String rawNode = effective.substring(0, colonIndex).trim();
            if (rawNode.startsWith("-")) continue;
            String node = unquoteKey(rawNode);

            while (!indentStack.isEmpty() && indent <= indentStack.get(indentStack.size() - 1)[0]) {
                indentStack.remove(indentStack.size() - 1);
                pathStack.remove(pathStack.size() - 1);
            }

            String dotted = pathStack.isEmpty() ? node : pathStack.get(pathStack.size() - 1) + "." + node;
            String afterColon = effective.substring(colonIndex + 1).trim();

            if (isBlockScalarIndicator(afterColon)) {
                blockScalarIndent = indent;
            } else if (afterColon.isEmpty() || "{}".equals(afterColon)) {
                sectionLineIndex.put(dotted, i);
                indentStack.add(new int[]{indent});
                pathStack.add(dotted);
            }
        }

        // Group insertions by insertion line index, then by existing anchor path (ordered deepest-first)
        Map<Integer, Map<String, AnchorGroup>> insertionsByLine = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : missing.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            String parentPath = key.contains(".") ? key.substring(0, key.lastIndexOf('.')) : "";

            // Walk upward to find the nearest existing ancestor section on disk
            String existingAncestor = "";
            String walk = parentPath;
            int baseIndex = lines.size();
            int ancestorLineIdx = -1;
            int startIndent = 0;

            while (!walk.isEmpty()) {
                Integer existingIdx = sectionLineIndex.get(walk);
                if (existingIdx != null) {
                    existingAncestor = walk;
                    ancestorLineIdx = existingIdx;
                    baseIndex = endOfBlock(lines, existingIdx);
                    startIndent = countLeadingSpaces(lines.get(existingIdx)) + indentStep;
                    break;
                }
                walk = walk.contains(".") ? walk.substring(0, walk.lastIndexOf('.')) : "";
            }

            String relativePath = existingAncestor.isEmpty()
                    ? key
                    : key.substring(existingAncestor.length() + 1);
            String[] segments = relativePath.split("\\.");

            Map<String, AnchorGroup> groupsAtLine = insertionsByLine.computeIfAbsent(baseIndex, k -> new LinkedHashMap<>());
            final int finalAncestorLineIdx = ancestorLineIdx;
            AnchorGroup group = groupsAtLine.computeIfAbsent(existingAncestor, k -> new AnchorGroup(finalAncestorLineIdx));

            Map<String, PendingNode> currentChildren = group.roots;
            int currentIndent = startIndent;
            for (int i = 0; i < segments.length; i++) {
                String seg = segments[i];
                boolean isLast = (i == segments.length - 1);
                if (!isLast) {
                    final int nodeIndent = currentIndent;
                    PendingNode sectionNode = currentChildren.computeIfAbsent(
                            seg, s -> new PendingNode(s, nodeIndent, true, null));
                    currentChildren = sectionNode.children;
                    currentIndent += indentStep;
                } else {
                    boolean leafIsSection = (value instanceof ConfigurationSection);
                    PendingNode existingLeaf = currentChildren.get(seg);
                    if (existingLeaf == null) {
                        currentChildren.put(seg, new PendingNode(seg, currentIndent, leafIsSection, value));
                    }
                }
            }
        }

        // Apply insertions from the last index to the first (stable line indices)
        List<Integer> indices = new ArrayList<>(insertionsByLine.keySet());
        indices.sort((a, b) -> Integer.compare(b, a));
        for (Integer idx : indices) {
            int at = Math.min(idx, lines.size());
            List<AnchorGroup> groups = new ArrayList<>(insertionsByLine.get(idx).values());
            // Deepest existing ancestor (highest line index) must be emitted first when sharing an end-of-block index
            groups.sort((a, b) -> Integer.compare(b.ancestorLineIdx, a.ancestorLineIdx));

            List<String> linesToInsert = new ArrayList<>();
            for (AnchorGroup group : groups) {
                if (group.ancestorLineIdx >= 0 && group.ancestorLineIdx < lines.size()) {
                    lines.set(group.ancestorLineIdx, stripEmptyFlowMap(lines.get(group.ancestorLineIdx)));
                }
                writePendingNodes(group.roots, linesToInsert);
            }
            for (String newLine : linesToInsert) {
                lines.add(at, newLine);
                at++;
            }
        }

        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(diskFile), StandardCharsets.UTF_8))) {
            for (String line : lines) {
                writer.write(line);
                writer.newLine();
            }
        }
    }

    private static void writePendingNodes(Map<String, PendingNode> nodes, List<String> out) {
        for (PendingNode node : nodes.values()) {
            String formattedKey = formatKey(node.name);
            if (!node.children.isEmpty()) {
                out.add(spaces(node.indent) + formattedKey + ":");
                writePendingNodes(node.children, out);
            } else if (node.isSection) {
                out.add(spaces(node.indent) + formattedKey + ": {}");
            } else {
                out.add(spaces(node.indent) + formattedKey + ": " + formatValue(node.value));
            }
        }
    }

    private static String stripEmptyFlowMap(String line) {
        int colonIdx = findKeyColonIndex(line);
        if (colonIdx == -1) return line;
        String before = line.substring(0, colonIdx + 1);
        String after = line.substring(colonIdx + 1);
        String trimmedAfter = after.trim();
        if (trimmedAfter.equals("{}")) {
            return before;
        }
        if (trimmedAfter.startsWith("{}")) {
            int bracePos = after.indexOf("{}");
            return before + after.substring(0, bracePos) + after.substring(bracePos + 2);
        }
        return line;
    }

    private static String formatKey(String key) {
        if (key == null || key.isEmpty()) return "''";
        if (key.contains(":") || key.contains("#") || key.contains(",")
                || key.contains("[") || key.contains("]") || key.contains("{") || key.contains("}")
                || key.startsWith(" ") || key.endsWith(" ") || key.startsWith("-")) {
            return "\"" + key.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        return key;
    }

    private static int detectIndentStep(List<String> lines) {
        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("-")) continue;
            int spaces = countLeadingSpaces(raw);
            if (spaces > 0) {
                return spaces;
            }
        }
        return 2;
    }

    private static int countLeadingSpaces(String raw) {
        int count = 0;
        while (count < raw.length() && raw.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    private static int findKeyColonIndex(String line) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle && (i == 0 || line.charAt(i - 1) != '\\')) {
                inDouble = !inDouble;
            } else if (c == ':' && !inSingle && !inDouble) {
                if (i + 1 == line.length() || Character.isWhitespace(line.charAt(i + 1))) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String unquoteKey(String key) {
        if (key.length() >= 2) {
            char first = key.charAt(0);
            char last = key.charAt(key.length() - 1);
            if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
                return key.substring(1, key.length() - 1);
            }
        }
        return key;
    }

    private static boolean isBlockScalarIndicator(String val) {
        return val.matches("[|>]([+-]?[0-9]*|[0-9]*[+-]?)");
    }

    private static boolean isYamlListItem(String trimmed) {
        return trimmed.equals("-") || trimmed.startsWith("- ");
    }

    private static String stripInlineComment(String trimmed) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle && (i == 0 || trimmed.charAt(i - 1) != '\\')) {
                inDouble = !inDouble;
            } else if (c == '#' && !inSingle && !inDouble) {
                if (i == 0 || Character.isWhitespace(trimmed.charAt(i - 1))) {
                    return trimmed.substring(0, i).trim();
                }
            }
        }
        return trimmed;
    }

    /**
     * Finds the last line of the block that starts at sectionIdx (inclusive of nested children and same-indent list items).
     */
    private static int endOfBlock(List<String> lines, int sectionIdx) {
        int sectionIndent = countLeadingSpaces(lines.get(sectionIdx));

        int end = sectionIdx;
        for (int i = sectionIdx + 1; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int indent = countLeadingSpaces(raw);
            if (indent > sectionIndent || (indent == sectionIndent && isYamlListItem(trimmed))) {
                end = i;
            } else {
                break;
            }
        }
        return end + 1;
    }

    private static String spaces(int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append(' ');
        }
        return sb.toString();
    }

    /**
     * Formats a YAML value for writing.
     */
    private static String formatValue(Object value) {
        if (value == null)
            return "''";
        if (value instanceof String) {
            String s = (String) value;
            return "\"" + s.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t") + "\"";
        }
        if (value instanceof List) {
            List<?> list = (List<?>) value;
            if (list.isEmpty()) return "[]";
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                sb.append(formatValue(list.get(i)));
                if (i < list.size() - 1)
                    sb.append(", ");
            }
            sb.append("]");
            return sb.toString();
        }
        if (value instanceof ConfigurationSection) {
            return formatMap(((ConfigurationSection) value).getValues(false));
        }
        if (value instanceof Map) {
            return formatMap((Map<?, ?>) value);
        }
        return value.toString();
    }

    private static String formatMap(Map<?, ?> map) {
        if (map == null || map.isEmpty()) return "{}";
        StringBuilder sb = new StringBuilder("{");
        int i = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String keyStr = entry.getKey() == null ? "''" : formatKey(String.valueOf(entry.getKey()));
            sb.append(keyStr).append(": ").append(formatValue(entry.getValue()));
            if (i < map.size() - 1) {
                sb.append(", ");
            }
            i++;
        }
        sb.append("}");
        return sb.toString();
    }

    private static final class AnchorGroup {
        final int ancestorLineIdx;
        final Map<String, PendingNode> roots = new LinkedHashMap<>();

        AnchorGroup(int ancestorLineIdx) {
            this.ancestorLineIdx = ancestorLineIdx;
        }
    }

    private static final class PendingNode {
        final String name;
        final int indent;
        final boolean isSection;
        final Object value;
        final Map<String, PendingNode> children = new LinkedHashMap<>();

        PendingNode(String name, int indent, boolean isSection, Object value) {
            this.name = name;
            this.indent = indent;
            this.isSection = isSection;
            this.value = value;
        }
    }
}

