package com.fabian.xapi.utils;

import java.io.File;
import java.util.Locale;

/**
 * Shared file validation, sanitization, and Linux case-insensitive lookup utilities
 * for X-Projects plugins.
 */
public final class FileUtil {

    private static final String YAML_EXTENSION = ".yml";

    private FileUtil() {
    }

    /**
     * Validates and sanitizes a plain file name (without path separators or traversal).
     * Rejects null, empty, {@code .}, {@code ..}, {@code /}, {@code \}, {@code :},
     * NUL bytes, and ASCII control characters.
     *
     * @param name raw file name candidate
     * @return sanitized trimmed file name, or {@code null} if invalid/unsafe
     */
    public static String sanitizeFileName(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty() || ".".equals(trimmed)) {
            return null;
        }
        if (trimmed.contains("..")
                || trimmed.indexOf('/') >= 0
                || trimmed.indexOf('\\') >= 0
                || trimmed.indexOf(':') >= 0) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return null;
            }
        }
        return trimmed;
    }

    /**
     * Validates and sanitizes a YAML file name (such as a warp, home, or language file name).
     * Blocks path traversal ({@code ..}), separators ({@code /}, {@code \}), and control characters,
     * and ensures a single {@code .yml} suffix with a non-empty stem.
     *
     * @param name raw identifier or file name (with or without {@code .yml})
     * @return safe {@code <stem>.yml} file name, or {@code null} if invalid/unsafe
     */
    public static String sanitizeYamlFileName(String name) {
        String safe = sanitizeFileName(name);
        if (safe == null) {
            return null;
        }
        String lower = safe.toLowerCase(Locale.ROOT);
        String stem;
        if (lower.endsWith(YAML_EXTENSION)) {
            stem = safe.substring(0, safe.length() - YAML_EXTENSION.length());
        } else if (lower.endsWith(".yaml")) {
            stem = safe.substring(0, safe.length() - 5);
        } else {
            stem = safe;
        }
        if (stem.isEmpty() || ".".equals(stem) || stem.endsWith(".")) {
            return null;
        }
        return stem + YAML_EXTENSION;
    }

    /**
     * Checks whether a candidate file name or identifier contains no path traversal or unsafe characters.
     */
    public static boolean isSafeFileName(String name) {
        return sanitizeFileName(name) != null;
    }

    /**
     * Resolves a file inside {@code dir} matching {@code expectedFileName} exact-first,
     * falling back to a case-insensitive scan (helpful on Linux case-sensitive filesystems).
     *
     * @param dir              parent directory
     * @param expectedFileName expected file name inside {@code dir}
     * @return existing exact or case-variant {@link File}, {@code new File(dir, expectedFileName)} if absent,
     *         or {@code null} if {@code dir} is {@code null}
     */
    public static File resolveCaseInsensitiveFile(File dir, String expectedFileName) {
        if (dir == null) {
            return null;
        }
        if (expectedFileName == null || expectedFileName.isEmpty()) {
            return dir;
        }
        File exact = new File(dir, expectedFileName);
        if (exact.exists() && exact.isFile()) {
            return exact;
        }
        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().equalsIgnoreCase(expectedFileName)) {
                        return f;
                    }
                }
            }
        }
        return exact;
    }

    /**
     * Deletes any existing files in {@code dir} whose name differs only by letter case from
     * {@code expectedFileName}, preventing duplicate case-variant files on Linux when overwriting.
     *
     * @param dir              directory to scan
     * @param expectedFileName canonical file name to keep
     * @return number of mismatched-case files deleted
     */
    public static int deleteOtherCaseVariants(File dir, String expectedFileName) {
        if (dir == null || expectedFileName == null || expectedFileName.isEmpty()) {
            return 0;
        }
        if (!dir.exists() || !dir.isDirectory()) {
            return 0;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        int deleted = 0;
        for (File f : files) {
            if (f.isFile()
                    && f.getName().equalsIgnoreCase(expectedFileName)
                    && !f.getName().equals(expectedFileName)
                    && f.delete()) {
                deleted++;
            }
        }
        return deleted;
    }
}
