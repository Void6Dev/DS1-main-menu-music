package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.download.DownloadException.Reason;
import com.void2.simplemusicplayer.download.ToolManager.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class ToolsTest {
    private static final MediaLink LINK = MediaLink.parse("https://example.com/watch").orElseThrow();
    private static final String JAVA = ProcessHandle.current().info().command().orElse("java");

    @TempDir
    Path folder;

    @Test
    void picksAssetsForThePlatform() throws DownloadException {
        assertEquals("yt-dlp.exe", ToolManager.ytDlpAsset(Platform.of("Windows 11", "amd64")));
        assertEquals("yt-dlp_linux_aarch64", ToolManager.ytDlpAsset(Platform.of("Linux", "aarch64")));
        assertEquals("ffmpeg-darwin-arm64.gz", ToolManager.ffmpegAsset(Platform.of("Mac OS X", "aarch64")));
        for (Platform unknown : List.of(Platform.of("FreeBSD", "amd64"), Platform.of("Linux", "riscv64"))) {
            assertEquals(Reason.TOOL_UNAVAILABLE,
                    assertThrows(DownloadException.class, () -> ToolManager.ytDlpAsset(unknown)).reason());
        }
    }

    @Test
    void checksDownloadedPrograms() throws Exception {
        Path file = Files.writeString(folder.resolve("tool"), "abc");
        String list = "0000  tool.exe\nba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad  tool\n";
        ToolManager.verify(file, ToolManager.checksumFor("tool", list));
        assertEquals(Reason.CHECKSUM, assertThrows(DownloadException.class,
                () -> ToolManager.verify(file, ToolManager.checksumFor("tool.exe", list))).reason());
        assertThrows(DownloadException.class, () -> ToolManager.checksumFor("other", list));
    }

    @Test
    void usesConfiguredPathOnlyIfItIsAProgram() throws IOException {
        Path program = Files.createFile(folder.resolve("my-yt-dlp"));
        assertTrue(program.toFile().setExecutable(true));
        assertEquals(program, manager(program.toString()).find(ExternalTool.YT_DLP).orElseThrow());
        assertNotEquals(folder, manager(folder.toString()).find(ExternalTool.YT_DLP).orElse(null));
    }

    private ToolManager manager(String configured) {
        return new ToolManager(folder.resolve("tools"), tool -> configured);
    }

    @Test
    void addressIsNeverAnOption() {
        YtDlp ytDlp = new YtDlp(Path.of("yt-dlp"), Path.of("ffmpeg"));
        List<String> command = ytDlp.downloadCommand(LINK, 1000, options(false, CoverStyle.NONE));
        assertEquals(List.of("--", "https://example.com/watch"), command.subList(command.size() - 2, command.size()));
        assertTrue(command.contains("--ignore-config"));
        List<String> search = ytDlp.searchCommand("--exec=calc");
        assertEquals(List.of("--", "ytsearch8:--exec=calc"), search.subList(search.size() - 2, search.size()));
    }

    private static ImportOptions options(boolean normalize, CoverStyle covers) {
        return new ImportOptions(AudioQuality.ECONOMY, normalize, covers, true, true);
    }

    @Test
    void optionsReachYtDlp() {
        YtDlp ytDlp = new YtDlp(Path.of("yt-dlp"), Path.of("ffmpeg"));
        List<String> plain = ytDlp.downloadCommand(LINK, 1000, options(false, CoverStyle.NONE));
        assertEquals("8", plain.get(plain.indexOf("--audio-quality") + 1));
        assertFalse(plain.contains("--write-thumbnail"));
        assertTrue(plain.stream().noneMatch(argument -> argument.contains("loudnorm")));
        List<String> full = ytDlp.downloadCommand(LINK, 1000, options(true, CoverStyle.SHARP));
        assertTrue(full.contains("--write-thumbnail"));
        assertTrue(full.stream().anyMatch(argument -> argument.contains("loudnorm")));
    }

    @Test
    void parsesToolOutput() {
        List<Double> progress = new CopyOnWriteArrayList<>();
        YtDlp.OutputParser parser = new YtDlp.OutputParser(entry -> { }, progress::add);
        parser.accept("smp-info {\"title\": \"\\u041f\\u0435\\u0441\\u043d\\u044f\", \"url\": null}");
        parser.accept("smp-info {\"title\": \"b\", \"url\": \"https://a.b/c\", \"duration\": 5, \"artists\": [\"x\", \"y\"]}");
        parser.accept("smp-info {broken");
        parser.accept("smp-progress  42.5%");
        parser.accept("smp-progress N/A");
        parser.accept("ERROR: [generic] first");
        parser.accept("ERROR: second");
        assertEquals(List.of(new YtDlp.Entry("Песня", null, null, null, null),
                new YtDlp.Entry("b", "https://a.b/c", 5.0, null, List.of("x", "y"))), parser.entries);
        assertEquals("x, y", parser.entries.get(parser.entries.size() - 1).artist());
        assertEquals(List.of(new RemoteTrack("b", "", 5, MediaLink.parse("https://a.b/c").orElseThrow())), parser.tracks());
        assertEquals(List.of(0.425, DownloadStatus.UNKNOWN), progress);
        assertEquals("[generic] first", parser.error);
    }

    @Test
    void collectsOutputAndExitCode() throws Exception {
        List<String> lines = new CopyOnWriteArrayList<>();
        assertEquals(0, ProcessRunner.run(List.of(JAVA, "-version"), folder, Duration.ofSeconds(30), lines::add));
        assertTrue(lines.get(0).contains("version"));
        assertEquals(Reason.TOOL_FAILED, assertThrows(DownloadException.class, () -> ProcessRunner.run(
                List.of(folder.resolve("missing").toString()), folder, Duration.ofSeconds(1), lines::add)).reason());
    }

    @Test
    void killsProgramOnTimeout() throws IOException {
        Path source = Files.writeString(folder.resolve("Sleeper.java"),
                "class Sleeper { public static void main(String[] a) throws Exception { Thread.sleep(60000); } }");
        assertEquals(Reason.TIMEOUT, assertThrows(DownloadException.class, () -> ProcessRunner.run(
                List.of(JAVA, source.toString()), folder, Duration.ofMillis(300), line -> { })).reason());
        Await.until("the program is gone", () -> ProcessHandle.current().descendants().noneMatch(ProcessHandle::isAlive));
    }
}
