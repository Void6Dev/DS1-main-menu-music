package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.download.DownloadStatus;
import com.void2.simplemusicplayer.download.DownloadStatus.Batch;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/** Explains to the user what a download or a conversion is doing. */
public final class StatusText {
    private StatusText() {}

    /** What is going on, for example "Downloading... 42%". */
    public static Component of(DownloadStatus status) {
        Batch batch = status.batch();
        if (status.phase() == Phase.FAILED) {
            return Theme.translate("download.error." + lowerName(status.failure().reason()), status.failure().getMessage());
        }
        if (status.phase() == Phase.DONE && batch != null) {
            return Theme.translate("download.playlist_done", batch.name(), batch.saved(), batch.total());
        }
        if (status.phase() == Phase.CANCELLED && batch != null) {
            return Theme.translate("download.playlist_cancelled", batch.saved());
        }
        MutableComponent text = Theme.translate("download.phase." + lowerName(status.phase()));
        if (status.phase().isRunning() && status.fraction() >= 0) {
            text.append(" " + Math.round(Math.min(1, status.fraction()) * 100) + "%");
        }
        return text;
    }

    /** The track in work and its number, for example "3 / 20 · Title", or the playlist that was found; may be empty. */
    public static String subject(DownloadStatus status) {
        Batch batch = status.batch();
        if (status.phase() == Phase.CHOOSING) return batch.name();
        if (batch == null || !status.phase().isRunning()) return status.title();
        String number = batch.finished() + 1 + " / " + batch.total();
        return status.title().isEmpty() ? number : number + " · " + status.title();
    }

    public static int color(DownloadStatus status) {
        return switch (status.phase()) {
            case FAILED -> Theme.DANGER;
            case DONE -> Theme.SUCCESS;
            case IDLE, CANCELLED -> Theme.textMuted();
            default -> Theme.accent();
        };
    }

    private static String lowerName(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }
}
