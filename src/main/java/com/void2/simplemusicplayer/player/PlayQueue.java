package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.library.Track;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.random.RandomGenerator;

/**
 * Decides which track comes next. In shuffle mode every track plays once before any repeats, and "previous" walks
 * back through what was actually played. Tracks the user puts in line play once, before the queue goes on.
 */
public final class PlayQueue {
    /**
     * A place in the {@link #lineup}.
     *
     * @param extra true for a track the user has put in line
     */
    public record Entry(int index, Track track, boolean extra) {}

    private final RandomGenerator random;
    private List<Track> tracks = List.of();
    /** Playback order; a permutation of {@link #tracks}. */
    private final List<Track> order = new ArrayList<>();
    private int position = -1;
    /** Put in line by the user. */
    private final List<Track> extras = new ArrayList<>();
    /** Has left {@link #extras} and is the current track now; null if the current track is the one at {@link #position}. */
    private Track currentExtra;
    private boolean shuffle;
    private RepeatMode repeat = RepeatMode.OFF;
    /** Null after a change. */
    private List<Entry> lineup;

    public PlayQueue(RandomGenerator random) {
        this.random = random;
    }

    // ---- state ----

    public Optional<Track> current() {
        if (currentExtra != null) return Optional.of(currentExtra);
        return position < 0 ? Optional.empty() : Optional.of(order.get(position));
    }

    /** What was played, plays and will play, in this order. The same list is returned until something changes. */
    public List<Entry> lineup() {
        if (lineup != null) return lineup;
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i <= position; i++) entries.add(new Entry(entries.size(), order.get(i), false));
        if (currentExtra != null) entries.add(new Entry(entries.size(), currentExtra, true));
        for (Track track : extras) entries.add(new Entry(entries.size(), track, true));
        for (int i = position + 1; i < order.size(); i++) entries.add(new Entry(entries.size(), order.get(i), false));
        lineup = List.copyOf(entries);
        return lineup;
    }

    /** Place of the current track in the {@link #lineup}, -1 if there is none. */
    public int currentIndex() {
        return currentExtra == null ? position : position + 1;
    }

    public int size() {
        return lineup().size();
    }

    public boolean hasExtras() {
        return !extras.isEmpty();
    }

    /** The track that {@link #advance} would give, empty if it is not decided yet or would be the same one. */
    public Optional<Track> upcoming() {
        if (repeat == RepeatMode.ONE) return Optional.empty();
        if (!extras.isEmpty()) return Optional.of(extras.getFirst());
        if (position + 1 < order.size()) return Optional.of(order.get(position + 1));
        boolean another = order.size() > 1 || currentExtra != null && !order.isEmpty();
        return repeat == RepeatMode.ALL && !shuffle && another ? Optional.of(order.getFirst()) : Optional.empty();
    }

    // ---- contents ----

    /** Starts anew with other tracks. The current track stays current if it is among them. */
    public void setTracks(List<Track> newTracks) {
        // Do not shuffle anew if nothing has changed.
        if (newTracks.equals(tracks)) return;
        String selected = selectedKey();
        tracks = List.copyOf(newTracks);
        rebuild(selected);
    }

    /** Takes over changes of the same list. In shuffle mode what was played stays played, and new tracks are mixed in. */
    public void updateTracks(List<Track> newTracks) {
        if (!shuffle || order.isEmpty()) {
            setTracks(newTracks);
            return;
        }
        if (newTracks.equals(tracks)) return;
        tracks = List.copyOf(newTracks);
        Map<String, Track> added = new HashMap<>();
        for (Track track : tracks) added.put(track.key(), track);
        List<Track> kept = new ArrayList<>();
        int played = 0;
        for (int i = 0; i < order.size(); i++) {
            Track newest = added.remove(order.get(i).key());
            if (newest == null) continue;
            kept.add(newest);
            if (i <= position) played++;
        }
        order.clear();
        order.addAll(kept);
        position = played - 1;
        for (Track track : tracks) {
            if (added.containsKey(track.key())) order.add(random.nextInt(played, order.size() + 1), track);
        }
        lineup = null;
    }

    /** Puts a track in line right after the current one. */
    public void addNext(Track track) {
        extras.addFirst(track);
        lineup = null;
    }

    /** Puts a track in line after the ones that are there already. */
    public void addLast(Track track) {
        extras.addLast(track);
        lineup = null;
    }

    /** Takes a track out of the line. Only works for the ones the user has put there and that have not started yet. */
    public void remove(Entry entry) {
        int index = extraIndex(entry);
        if (index < 0) return;
        extras.remove(index);
        lineup = null;
    }

    /** Takes over new versions of the tracks in line and drops the ones that no longer exist. */
    public void refreshExtras(Function<Track, Optional<Track>> newest) {
        List<Track> refreshed = extras.stream().map(newest).flatMap(Optional::stream).toList();
        if (refreshed.equals(extras)) return;
        extras.clear();
        extras.addAll(refreshed);
        lineup = null;
    }

    // ---- modes ----

    public void setShuffle(boolean shuffle) {
        if (this.shuffle == shuffle) return;
        this.shuffle = shuffle;
        rebuild(selectedKey());
    }

    public void setRepeat(RepeatMode repeat) {
        this.repeat = repeat;
    }

    // ---- moving on ----

    /**
     * Makes {@code track} current; it must be among the tracks of the queue. In shuffle mode no other track is skipped:
     * the chosen one only comes before the rest, and once everything has been played it begins a new round.
     */
    public void select(Track track) {
        int index = indexOf(track.key());
        if (index < 0) throw new IllegalArgumentException("Not in the queue: " + track.key());
        currentExtra = null;
        lineup = null;
        if (!shuffle) {
            position = index;
        } else if (position + 1 >= order.size()) {
            shuffleOrder();
            Collections.swap(order, 0, indexOf(track.key()));
            position = 0;
        } else if (index != position) {
            Track chosen = order.remove(index);
            if (index > position) position++;
            order.add(position, chosen);
        }
    }

    /** Makes a place of the lineup current. Returns false if the lineup has changed in the meantime. */
    public boolean select(Entry entry) {
        if (entry.index() >= size() || !lineup().get(entry.index()).equals(entry)) return false;
        if (!entry.extra()) {
            select(entry.track());
        } else if (extraIndex(entry) >= 0) {
            currentExtra = extras.remove(extraIndex(entry));
            lineup = null;
        }
        return true;
    }

    /** Track to play once the current one has ended by itself. */
    public Optional<Track> advance() {
        if (repeat == RepeatMode.ONE && current().isPresent()) return current();
        return step(repeat == RepeatMode.ALL);
    }

    /** Track to play when the user asks for the next one; unlike {@link #advance} it always moves on. */
    public Optional<Track> next() {
        return step(true);
    }

    public Optional<Track> previous() {
        boolean leavesExtra = currentExtra != null && position >= 0;
        currentExtra = null;
        lineup = null;
        if (order.isEmpty()) return Optional.empty();
        if (leavesExtra) return current();
        if (position > 0) position--;
        else position = repeat == RepeatMode.ALL ? order.size() - 1 : 0;
        return current();
    }

    private Optional<Track> step(boolean wrap) {
        if (!extras.isEmpty()) {
            currentExtra = extras.removeFirst();
            lineup = null;
            return current();
        }
        if (position + 1 < order.size()) {
            position++;
        } else if (wrap && !order.isEmpty()) {
            if (shuffle) reshuffleAfter(order.getLast());
            position = 0;
        } else {
            return Optional.empty();
        }
        currentExtra = null;
        lineup = null;
        return current();
    }

    // ---- order ----

    /** Key of the track at {@link #position}, null if there is none. */
    private String selectedKey() {
        return position < 0 ? null : order.get(position).key();
    }

    private void rebuild(String selected) {
        order.clear();
        order.addAll(tracks);
        if (shuffle) shuffleOrder();
        position = selected == null ? -1 : indexOf(selected);
        if (shuffle && position > 0) {
            Collections.swap(order, 0, position);
            position = 0;
        }
        lineup = null;
    }

    private void reshuffleAfter(Track lastPlayed) {
        shuffleOrder();
        if (order.size() > 1 && order.getFirst().equals(lastPlayed)) Collections.swap(order, 0, order.size() - 1);
    }

    private void shuffleOrder() {
        for (int i = order.size() - 1; i > 0; i--) Collections.swap(order, i, random.nextInt(i + 1));
    }

    private int indexOf(String key) {
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).key().equals(key)) return i;
        }
        return -1;
    }

    /** Index in {@link #extras}, negative if the entry is not in line (any more). */
    private int extraIndex(Entry entry) {
        int index = entry.index() - currentIndex() - 1;
        return entry.extra() && index < extras.size() && index >= 0 && extras.get(index).equals(entry.track()) ? index : -1;
    }
}
