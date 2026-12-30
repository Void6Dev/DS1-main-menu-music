package com.void2.simplemusicplayer.download;

import java.util.List;

/**
 * Immutable progress report of a download or a conversion.
 *
 * @param fraction progress of the phase from 0 to 1, or {@link #UNKNOWN}
 * @param title    the track being worked on, empty while unknown
 * @param batch    set when several tracks are processed together
 * @param failure  set only in {@link Phase#FAILED}
 */
public record DownloadStatus(Phase phase, double fraction, String title, Batch batch, DownloadException failure) {
    public enum Phase {
        IDLE, PREPARING, INSTALLING_YT_DLP, INSTALLING_FFMPEG, READING_PLAYLIST,
        /** The playlist is known; it is up to the user which of its tracks to download. */
        CHOOSING,
        SEARCHING, DOWNLOADING, CONVERTING, DONE, CANCELLED, FAILED;

        public boolean isRunning() {
            return this != IDLE && this != CHOOSING && this != DONE && this != CANCELLED && this != FAILED;
        }
    }

    /**
     * @param name     title of the playlist
     * @param finished tracks processed so far, including the failed ones
     * @param failed   titles of the tracks that could not be saved
     */
    public record Batch(String name, int finished, int total, List<String> failed) {
        public Batch {
            failed = List.copyOf(failed);
        }

        /** Number of tracks that are in the library now. */
        public int saved() {
            return finished - failed.size();
        }
    }

    public static final double UNKNOWN = -1;
    public static final DownloadStatus IDLE = of(Phase.IDLE);

    public static DownloadStatus of(Phase phase) {
        return new DownloadStatus(phase, UNKNOWN, "", null, null);
    }

    public DownloadStatus at(Phase phase, double fraction) {
        return new DownloadStatus(phase, fraction, title, batch, null);
    }

    public DownloadStatus at(Phase phase) {
        return at(phase, UNKNOWN);
    }

    public DownloadStatus withTitle(String title) {
        return new DownloadStatus(phase, fraction, title, batch, failure);
    }

    public DownloadStatus withBatch(Batch batch) {
        return new DownloadStatus(phase, fraction, title, batch, failure);
    }

    public DownloadStatus failed(DownloadException failure) {
        return new DownloadStatus(Phase.FAILED, UNKNOWN, title, batch, failure);
    }

    /** Progress of the whole batch, or of the single track. */
    public double totalFraction() {
        if (batch == null || batch.total() == 0) return fraction;
        return (batch.finished() + Math.max(0, phase == Phase.DOWNLOADING ? fraction : 0)) / batch.total();
    }
}
