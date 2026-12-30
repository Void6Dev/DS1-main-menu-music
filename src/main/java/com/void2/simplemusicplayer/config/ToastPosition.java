package com.void2.simplemusicplayer.config;

/** Corner of the screen for notifications and the quick controls. */
public enum ToastPosition {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT;

    public int x(int screenWidth, int width, int margin) {
        return this == TOP_LEFT || this == BOTTOM_LEFT ? margin : screenWidth - width - margin;
    }

    public int y(int screenHeight, int height, int margin) {
        return this == TOP_LEFT || this == TOP_RIGHT ? margin : screenHeight - height - margin;
    }
}
