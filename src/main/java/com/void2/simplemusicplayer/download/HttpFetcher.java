package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.download.DownloadException.Reason;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.DoubleConsumer;

/** Size-limited HTTP downloads that stop when the calling thread is interrupted. */
final class HttpFetcher {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(30);

    private static final ExecutorService READERS =
            Executors.newCachedThreadPool(Java17.daemons("music-http-reader", Thread.NORM_PRIORITY));

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    void downloadFile(URI uri, Path target, long maxBytes, DoubleConsumer progress)
            throws DownloadException, InterruptedException {
        try (OutputStream file = Files.newOutputStream(target)) {
            fetch(uri, file, maxBytes, progress);
        } catch (IOException e) {
            throw new DownloadException(Reason.DISK, e.toString(), e);
        }
    }

    String downloadText(URI uri, long maxBytes) throws DownloadException, InterruptedException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        fetch(uri, bytes, maxBytes, fraction -> { });
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private void fetch(URI uri, OutputStream target, long maxBytes, DoubleConsumer progress)
            throws DownloadException, InterruptedException {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(RESPONSE_TIMEOUT).build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    throw new DownloadException(Reason.NETWORK, "HTTP " + response.statusCode());
                }
                long expected = response.headers().firstValueAsLong("Content-Length").orElse(-1);
                waitFor(READERS.submit(() -> {
                    copy(body, target, expected, maxBytes, progress);
                    return null;
                }));
            }
        } catch (IOException e) {
            throw new DownloadException(Reason.NETWORK, e.toString(), e);
        }
    }

    /**
     * Java 17 forgets about an interrupt while it waits for the next bytes of a response, so that is left to another
     * thread. It ends with an exception when the caller closes the response.
     */
    private static void waitFor(Future<?> reading) throws IOException, DownloadException, InterruptedException {
        try {
            reading.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof DownloadException failure) throw failure;
            if (e.getCause() instanceof IOException failure) throw failure;
            throw new IllegalStateException(e.getCause());
        }
    }

    private static void copy(InputStream body, OutputStream target, long expected, long maxBytes, DoubleConsumer progress)
            throws IOException, DownloadException {
        byte[] buffer = new byte[1 << 16];
        long total = 0;
        for (int read = body.read(buffer); read >= 0; read = body.read(buffer)) {
            total += read;
            if (total > maxBytes || expected > maxBytes) {
                throw new DownloadException(Reason.TOO_LARGE, "More than " + (maxBytes >> 20) + " MB");
            }
            target.write(buffer, 0, read);
            progress.accept(expected > 0 ? (double) total / expected : DownloadStatus.UNKNOWN);
        }
    }
}
