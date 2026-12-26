package kr.toxicity.hud.api.manager;

import kr.toxicity.hud.api.BetterHudAPI;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

/**
 * Reads user-editable shader templates without ever overwriting the user's edits.
 */
@ApiStatus.Internal
public final class ShaderTemplates {
    private ShaderTemplates() {
    }

    /**
     * Reads a template from the plugin's shaders folder.
     * A missing file is created from the bundled default. A file the user never edited follows newer defaults.
     * A file the user edited is always kept.
     *
     * @param overlay overlay name
     * @param fileName file name
     * @return lines of the template
     */
    public static synchronized @NotNull List<String> read(@NotNull String overlay, @NotNull String fileName) {
        var bootstrap = BetterHudAPI.inst().bootstrap();
        var root = new File(bootstrap.dataFolder(), "shaders");
        var file = new File(new File(root, overlay), fileName);
        var recordFile = new File(root, ".defaults.properties");
        var key = overlay + "/" + fileName;
        try (var stream = Objects.requireNonNull(bootstrap.resource("shaders/" + key), "Unknown resource: shaders/" + key)) {
            var bundled = stream.readAllBytes();
            Files.createDirectories(file.getParentFile().toPath());
            var record = new Properties();
            if (recordFile.exists()) {
                try (var input = Files.newInputStream(recordFile.toPath())) {
                    record.load(input);
                }
            }
            var bundledHash = hash(bundled);
            var recorded = record.getProperty(key);
            if (!file.exists()) {
                Files.write(file.toPath(), bundled);
            } else {
                var currentHash = hash(Files.readAllBytes(file.toPath()));
                if (!currentHash.equals(bundledHash)) {
                    if (currentHash.equals(recorded)) {
                        Files.write(file.toPath(), bundled);
                        bootstrap.logger().info("Updated unmodified shader template: shaders/" + key);
                    } else if (!bundledHash.equals(recorded)) {
                        bootstrap.logger().warn("Keeping your own shaders/" + key + " (it differs from the bundled one). Delete it if you want the default back.");
                    }
                }
            }
            if (!bundledHash.equals(recorded)) {
                record.setProperty(key, bundledHash);
                try (var output = Files.newOutputStream(recordFile.toPath())) {
                    record.store(output, "Hashes of bundled shader templates. Do not edit.");
                }
            }
            return Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read shader template " + key, e);
        }
    }

    private static String hash(byte[] bytes) {
        try {
            var normalized = new String(bytes, StandardCharsets.UTF_8).replace("\r\n", "\n");
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
