package com.void2.simplemusicplayer.config;

/** One entry of the config file. */
public interface Option<T> {
    T get();

    /** Changes the value in memory; {@link MusicConfig#set} also makes sure that it gets saved. */
    void set(T value);

    T initial();
}
