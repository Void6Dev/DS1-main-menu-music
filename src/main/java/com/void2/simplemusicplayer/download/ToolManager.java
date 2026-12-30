package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.download.DownloadException.Reason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

/**
 * Finds yt-dlp and ffmpeg, or installs them into the mod's own folder.
 *
 * <p>Search order: path from the config, {@code PATH}, own folder. Installed files are always checked against a
 * SHA-256 before they become executable.
 */
public final class ToolManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(ToolManager.class);
    private static final long MAX_TOOL_BYTES = 200L << 20;
    /** Sites change often enough to break an old yt-dlp. */
    private static final Duration YT_DLP_MAX_AGE = Duration.ofDays(14);

    private static final String YT_DLP_RELEASE = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/";
    private static final String FFMPEG_RELEASE = "https://github.com/eugeneware/ffmpeg-static/releases/download/b6.1.1/";
    /** Checksums of the gzipped builds in {@link #FFMPEG_RELEASE}; replace them together with the version. */
    private static final Map<String, String> FFMPEG_SHA256 = Map.of(
            "ffmpeg-win32-x64.gz", "8883a3dffbd0a16cf4ef95206ea05283f78908dbfb118f73c83f4951dcc06d77",
            "ffmpeg-linux-x64.gz", "bfe8a8fc511530457b528c48d77b5737527b504a3797a9bc4866aeca69c2dffa",
            "ffmpeg-linux-arm64.gz", "754a678672298bc68156adff58aa7385a592c2b30b1d0ae8750c45c915c4bac0",
            "ffmpeg-darwin-x64.gz", "929b375c1182d956c51f7ac25e0b2b0411fb01f6f407aa15c9758efeb4242106",
            "ffmpeg-darwin-arm64.gz", "8923876afa8db5585022d7860ec7e589af192f441c56793971276d450ed3bbfa");

    private final Path folder;
    private final Function<ExternalTool, String> configuredPath;
    private final HttpFetcher http;
    private final Platform platform;

    /** @param configuredPath user-configured location of a tool, blank if there is none */
    public ToolManager(Path folder, Function<ExternalTool, String> configuredPath) {
        this(folder, configuredPath, new HttpFetcher(), Platform.current());
    }

    ToolManager(Path folder, Function<ExternalTool, String> configuredPath, HttpFetcher http, Platform platform) {
        this.folder = folder;
        this.configuredPath = configuredPath;
        this.http = http;
        this.platform = platform;
    }

    Set<ExternalTool> missing(Set<ExternalTool> needed) {
        Set<ExternalTool> missing = EnumSet.copyOf(needed);
        missing.removeIf(tool -> find(tool).isPresent());
        return missing;
    }

    Optional<Path> find(ExternalTool tool) {
        return configured(tool)
                .or(() -> onSystemPath(tool))
                .or(() -> Optional.of(ownFile(tool)).filter(Files::isExecutable));
    }

    /** Returns the tool, installing it if it is missing and refreshing an outdated own copy of yt-dlp. */
    synchronized Path findOrInstall(ExternalTool tool, DoubleConsumer progress) throws DownloadException, InterruptedException {
        Optional<Path> found = find(tool);
        if (found.isPresent() && !isOutdated(tool, found.get())) return found.get();
        try {
            return install(tool, progress);
        } catch (DownloadException e) {
            if (found.isEmpty()) throw e;
            LOGGER.warn("Unable to update {}, using the installed copy: {}", tool.executable(), e.getMessage());
            return found.get();
        }
    }

    private Optional<Path> configured(ExternalTool tool) {
        String text = configuredPath.apply(tool).strip();
        if (text.isEmpty()) return Optional.empty();
        try {
            return Optional.of(Path.of(text)).filter(Path::isAbsolute).filter(ToolManager::isProgram);
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    private Optional<Path> onSystemPath(ExternalTool tool) {
        String path = System.getenv("PATH");
        if (path == null) return Optional.empty();
        for (String entry : path.split(File.pathSeparator)) {
            try {
                // Relative entries would let a file in the game folder pose as the tool.
                Path candidate = Path.of(entry).resolve(fileName(tool));
                if (candidate.isAbsolute() && isProgram(candidate)) return Optional.of(candidate);
            } catch (InvalidPathException ignored) {
                // Broken PATH entries are common on Windows.
            }
        }
        return Optional.empty();
    }

    private static boolean isProgram(Path file) {
        return Files.isRegularFile(file) && Files.isExecutable(file);
    }

    private Path ownFile(ExternalTool tool) {
        return folder.resolve(fileName(tool));
    }

    private String fileName(ExternalTool tool) {
        return platform.os() == Platform.Os.WINDOWS ? tool.executable() + ".exe" : tool.executable();
    }

    private boolean isOutdated(ExternalTool tool, Path file) {
        if (tool != ExternalTool.YT_DLP || !file.equals(ownFile(tool))) return false;
        try {
            return Files.getLastModifiedTime(file).toInstant().isBefore(Instant.now().minus(YT_DLP_MAX_AGE));
        } catch (IOException e) {
            return false;
        }
    }

    private Path install(ExternalTool tool, DoubleConsumer progress) throws DownloadException, InterruptedException {
        Path target = ownFile(tool);
        Path download = folder.resolve(fileName(tool) + ".download");
        Path unpacked = folder.resolve(fileName(tool) + ".new");
        try {
            Files.createDirectories(folder);
            switch (tool) {
                case YT_DLP -> {
                    String asset = ytDlpAsset(platform);
                    String expected = checksumFor(asset, http.downloadText(URI.create(YT_DLP_RELEASE + "SHA2-256SUMS"), 1 << 20));
                    http.downloadFile(URI.create(YT_DLP_RELEASE + asset), download, MAX_TOOL_BYTES, progress);
                    verify(download, expected);
                    Files.move(download, unpacked, StandardCopyOption.REPLACE_EXISTING);
                }
                case FFMPEG -> {
                    String asset = ffmpegAsset(platform);
                    http.downloadFile(URI.create(FFMPEG_RELEASE + asset), download, MAX_TOOL_BYTES, progress);
                    verify(download, FFMPEG_SHA256.get(asset));
                    try (InputStream gzip = new GZIPInputStream(Files.newInputStream(download))) {
                        Files.copy(gzip, unpacked, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            if (!unpacked.toFile().setExecutable(true)) throw new IOException("Unable to make " + target + " executable");
            Files.move(unpacked, target, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.info("Installed {} into {}", tool.executable(), target);
            return target;
        } catch (IOException e) {
            throw new DownloadException(Reason.DISK, e.toString(), e);
        } finally {
            deleteQuietly(download);
            deleteQuietly(unpacked);
        }
    }

    static String ytDlpAsset(Platform platform) throws DownloadException {
        return switch (platform.os()) {
            case WINDOWS -> platform.arm() ? "yt-dlp_arm64.exe" : "yt-dlp.exe";
            case MAC -> "yt-dlp_macos";
            case LINUX -> platform.arm() ? "yt-dlp_linux_aarch64" : "yt-dlp_linux";
            case OTHER -> throw unavailable(ExternalTool.YT_DLP);
        };
    }

    static String ffmpegAsset(Platform platform) throws DownloadException {
        String arch = platform.arm() ? "arm64" : "x64";
        return switch (platform.os()) {
            case WINDOWS -> "ffmpeg-win32-x64.gz"; // Windows on ARM runs x64 programs.
            case MAC -> "ffmpeg-darwin-" + arch + ".gz";
            case LINUX -> "ffmpeg-linux-" + arch + ".gz";
            case OTHER -> throw unavailable(ExternalTool.FFMPEG);
        };
    }

    private static DownloadException unavailable(ExternalTool tool) {
        return new DownloadException(Reason.TOOL_UNAVAILABLE, tool.executable());
    }

    static String checksumFor(String asset, String checksumList) throws DownloadException {
        return checksumList.lines()
                .map(line -> line.strip().split("\\s+\\*?", 2))
                .filter(parts -> parts.length == 2 && parts[1].equals(asset))
                .map(parts -> parts[0])
                .findFirst()
                .orElseThrow(() -> new DownloadException(Reason.CHECKSUM, "No checksum published for " + asset));
    }

    static void verify(Path file, String expectedSha256) throws DownloadException, IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime has SHA-256", e);
        }
        try (InputStream in = new DigestInputStream(Files.newInputStream(file), digest)) {
            in.transferTo(java.io.OutputStream.nullOutputStream());
        }
        if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expectedSha256)) {
            throw new DownloadException(Reason.CHECKSUM, file.getFileName().toString());
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOGGER.warn("Unable to delete {}", file, e);
        }
    }

    record Platform(Os os, boolean arm) {
        enum Os { WINDOWS, MAC, LINUX, OTHER }

        static Platform current() {
            return of(System.getProperty("os.name"), System.getProperty("os.arch"));
        }

        static Platform of(String osName, String architecture) {
            String name = osName.toLowerCase(Locale.ROOT);
            boolean arm = architecture.equals("aarch64");
            boolean supported = arm || architecture.equals("amd64") || architecture.equals("x86_64");
            Os os = !supported ? Os.OTHER
                    : name.startsWith("windows") ? Os.WINDOWS
                    : name.startsWith("mac") ? Os.MAC
                    : name.startsWith("linux") ? Os.LINUX
                    : Os.OTHER;
            return new Platform(os, arm);
        }
    }
}
