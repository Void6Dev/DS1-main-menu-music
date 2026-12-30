package com.void2.simplemusicplayer.download;

/** Programs needed to download from pages; plain links to audio files work without them. */
public enum ExternalTool {
    YT_DLP("yt-dlp"),
    FFMPEG("ffmpeg");

    private final String executable;

    ExternalTool(String executable) {
        this.executable = executable;
    }

    public String executable() {
        return executable;
    }
}
