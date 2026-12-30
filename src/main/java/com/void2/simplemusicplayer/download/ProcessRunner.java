package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.download.DownloadException.Reason;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Runs a program to completion and never leaves it behind: a timeout or an interrupt kills the whole process tree. */
final class ProcessRunner {
    private ProcessRunner() {}

    /**
     * @param onLine receives stdout and stderr line by line on another thread
     * @return the exit code
     */
    static int run(List<String> command, Path workingFolder, Duration timeout, Consumer<String> onLine)
            throws DownloadException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command).directory(workingFolder.toFile()).redirectErrorStream(true);
        builder.environment().put("PYTHONIOENCODING", "utf-8");
        Process process;
        try {
            process = builder.start();
            process.getOutputStream().close();
        } catch (IOException e) {
            throw new DownloadException(Reason.TOOL_FAILED, e.toString(), e);
        }

        Thread reader = new Thread(() -> readLines(process, onLine), "music-tool-output");
        reader.setDaemon(true);
        reader.start();
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new DownloadException(Reason.TIMEOUT, "No result after " + timeout.toMinutes() + " min");
            }
            reader.join(TimeUnit.SECONDS.toMillis(5));
            return process.exitValue();
        } finally {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }

    private static void readLines(Process process, Consumer<String> onLine) {
        try (BufferedReader output = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            output.lines().forEach(onLine);
        } catch (IOException | java.io.UncheckedIOException ignored) {
            // The pipe breaks when the process is killed.
        }
    }
}
