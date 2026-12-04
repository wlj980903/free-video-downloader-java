package com.saveany;

import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;

/**
 * Align console log bytes with the Windows terminal code page (usually GBK),
 * so Chinese messages are not mojibake when Logback would otherwise emit UTF-8.
 */
public final class ConsoleEncoding {

    private ConsoleEncoding() {
    }

    public static void applyIfNeeded() {
        String explicit = firstNonBlank(
                System.getenv("LOGGING_CONSOLE_CHARSET"),
                System.getProperty("logging.charset.console"),
                System.getProperty("CONSOLE_LOG_CHARSET"));
        String charsetName = explicit != null ? explicit : detectConsoleCharset();
        if (charsetName == null || charsetName.trim().isEmpty()) {
            return;
        }
        charsetName = charsetName.trim();
        System.setProperty("CONSOLE_LOG_CHARSET", charsetName);
        System.setProperty("logging.charset.console", charsetName);
        rebindStandardStreams(charsetName);
    }

    private static String detectConsoleCharset() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (!os.contains("win")) {
            return "UTF-8";
        }
        // Prefer real console / native encodings. IDEA often forces file.encoding=UTF-8
        // while the Windows terminal code page stays GBK/CP936.
        String stdout = firstNonBlank(
                System.getProperty("sun.stdout.encoding"),
                System.getProperty("native.encoding"),
                System.getProperty("sun.jnu.encoding"));
        if (stdout != null && !"UTF-8".equalsIgnoreCase(stdout) && !"UTF8".equalsIgnoreCase(stdout)) {
            return stdout;
        }
        return "GBK";
    }

    private static void rebindStandardStreams(String charsetName) {
        try {
            Charset charset = Charset.forName(charsetName);
            // Keep error stream encoding in sync with console logs on JDK 8 / Windows.
            System.setOut(new PrintStream(System.out, true, charset.name()));
            System.setErr(new PrintStream(System.err, true, charset.name()));
        } catch (UnsupportedEncodingException | IllegalArgumentException ignored) {
            // leave streams unchanged
        }
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return null;
    }
}
