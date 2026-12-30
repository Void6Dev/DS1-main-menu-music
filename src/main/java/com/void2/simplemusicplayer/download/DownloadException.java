package com.void2.simplemusicplayer.download;

/** A download failure that can be explained to the user. */
public final class DownloadException extends Exception {
    public enum Reason {
        NETWORK,
        TOO_LARGE,
        NOT_AUDIO,
        TOOL_UNAVAILABLE,
        TOOL_FAILED,
        CHECKSUM,
        TIMEOUT,
        DISK,
        /** The page does not exist or is private. */
        NOT_FOUND,
        /** A page of a kind that holds no songs. */
        UNSUPPORTED,
        /** YouTube has no recording that is surely the wanted song. */
        NO_MATCH
    }

    private final Reason reason;

    public DownloadException(Reason reason, String detail) {
        this(reason, detail, null);
    }

    public DownloadException(Reason reason, String detail, Throwable cause) {
        super(detail, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
