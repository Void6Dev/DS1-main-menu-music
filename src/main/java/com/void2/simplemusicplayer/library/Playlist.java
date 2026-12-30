package com.void2.simplemusicplayer.library;

import java.util.ArrayList;
import java.util.List;

/**
 * A playlist of the user.
 *
 * @param id     name of its file
 * @param color  six hexadecimal digits or empty for the default color
 * @param icon   file in the icon folder or empty for the default icon
 * @param tracks keys of the tracks in playing order; some may be missing from the library
 */
public record Playlist(String id, String name, String color, String icon, List<String> tracks) {
    public Playlist {
        tracks = List.copyOf(tracks);
    }

    public Playlist withName(String name) {
        return new Playlist(id, name, color, icon, tracks);
    }

    public Playlist withLook(String color, String icon) {
        return new Playlist(id, name, color, icon, tracks);
    }

    public Playlist with(List<String> added) {
        List<String> changed = new ArrayList<>(tracks);
        for (String key : added) if (!changed.contains(key)) changed.add(key);
        return new Playlist(id, name, color, icon, changed);
    }

    public Playlist without(String key) {
        return new Playlist(id, name, color, icon, tracks.stream().filter(other -> !other.equals(key)).toList());
    }

    /** @param before the track that will follow the moved one, null to move it to the end */
    public Playlist withMoved(String key, String before) {
        if (!tracks.contains(key) || key.equals(before)) return this;
        List<String> changed = new ArrayList<>(tracks);
        changed.remove(key);
        int target = before == null ? -1 : changed.indexOf(before);
        changed.add(target < 0 ? changed.size() : target, key);
        return new Playlist(id, name, color, icon, changed);
    }
}
