package com.saveany;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Minimal .env loader so local Windows runs match the Python dotenv workflow.
 * Does not override existing environment variables.
 *
 * <p>Resolves the file from the given path, then common fallbacks when IDEA/cwd
 * is the repo root instead of {@code backend-java/}.
 */
public final class DotEnvLoader {

    private static final String MODULE_DIR = "backend-java";

    private DotEnvLoader() {
    }

    public static void loadOptional(String path) {
        File file = resolveEnvFile(path);
        if (file == null) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'"))) {
                    value = value.substring(1, value.length() - 1);
                }
                if (System.getenv(key) == null && System.getProperty(key) == null) {
                    System.setProperty(key, value);
                }
            }
        } catch (Exception ignored) {
            // optional file
        }
    }

    static File resolveEnvFile(String path) {
        if (path == null || path.trim().isEmpty()) {
            return null;
        }
        for (File candidate : candidateFiles(path.trim())) {
            if (candidate.isFile()) {
                return candidate;
            }
        }
        return null;
    }

    private static Set<File> candidateFiles(String path) {
        Set<File> candidates = new LinkedHashSet<File>();
        File given = new File(path);
        candidates.add(given);
        if (!given.isAbsolute()) {
            candidates.add(new File(MODULE_DIR, path));
            File dir = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();
            for (int depth = 0; depth < 6 && dir != null; depth++) {
                candidates.add(new File(dir, path));
                candidates.add(new File(new File(dir, MODULE_DIR), path));
                dir = dir.getParentFile();
            }
        }
        return candidates;
    }
}
