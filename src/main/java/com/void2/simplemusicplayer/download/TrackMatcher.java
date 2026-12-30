package com.void2.simplemusicplayer.download;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the recording of a known song among search results. A wrong song is worse than none, so when in doubt the answer
 * is empty.
 */
final class TrackMatcher {
    private static final double MIN_TITLE_MATCH = 0.6;
    private static final double MIN_SCORE = 4.2;
    /** Music videos are often a little longer than the song. */
    private static final double MAX_DIFFERENCE_SECONDS = 30;
    private static final double TITLE_WEIGHT = 3;
    private static final double AUTHOR_WEIGHT = 1.5;
    private static final double LENGTH_WEIGHT = 2;
    private static final double LENGTH_TOLERANCE_SECONDS = 10;
    private static final double OTHER_VERSION_PENALTY = 2.5;
    /** Among equally good results the more relevant one wins. */
    private static final double PLACE_PENALTY = 0.05;

    private static final Pattern GUESTS = Pattern.compile("[(\\[]?\\b(feat|ft)\\b\\.?[^)\\]]*[)\\]]?", Pattern.CASE_INSENSITIVE);
    private static final Pattern REMASTER = Pattern.compile("\\b\\d{4}\\s+remaster(ed)?\\b|\\bremaster(ed)?(\\s+\\d{4})?\\b", Pattern.CASE_INSENSITIVE);
    /** Words that make it another recording when only one of the two titles has them. */
    private static final Set<String> VERSIONS = Set.of("live", "cover", "remix", "karaoke", "instrumental", "acoustic", "slowed",
            "reverb", "sped", "speed", "nightcore", "8d", "reaction", "tutorial", "lesson", "loop", "hour", "hours", "demo",
            "piano", "mashup", "концерт", "кавер", "ремикс", "караоке", "минус", "акустика", "замедленная", "ускоренная");

    private TrackMatcher() {}

    static String query(RemoteTrack wanted) {
        return (firstAuthor(wanted) + " - " + mainTitle(wanted.title())).replaceAll("\\s+", " ").strip();
    }

    static Optional<RemoteTrack> best(RemoteTrack wanted, List<RemoteTrack> found) {
        RemoteTrack best = null;
        double bestScore = MIN_SCORE;
        for (int i = 0; i < found.size(); i++) {
            double score = score(wanted, found.get(i)) - i * PLACE_PENALTY;
            if (score < bestScore) continue;
            best = found.get(i);
            bestScore = score;
        }
        return Optional.ofNullable(best);
    }

    private static double score(RemoteTrack wanted, RemoteTrack candidate) {
        double difference = Math.abs(wanted.seconds() - candidate.seconds());
        if (difference > MAX_DIFFERENCE_SECONDS) return 0;
        Set<String> title = words(mainTitle(wanted.title()));
        Set<String> candidateTitle = words(candidate.title());
        Set<String> candidateWords = words(candidate.title() + " " + candidate.author());
        double titleMatch = share(title, candidateTitle);
        if (titleMatch < MIN_TITLE_MATCH) return 0;

        Set<String> wantedWords = words(wanted.title() + " " + wanted.author());
        long otherVersion = VERSIONS.stream().filter(word -> wantedWords.contains(word) != candidateTitle.contains(word)).count();
        return TITLE_WEIGHT * titleMatch
                + AUTHOR_WEIGHT * share(words(firstAuthor(wanted)), candidateWords)
                + LENGTH_WEIGHT * Math.max(0, 1 - difference / LENGTH_TOLERANCE_SECONDS)
                - OTHER_VERSION_PENALTY * otherVersion;
    }

    /** Which part of {@code wanted} is in {@code candidate}. */
    private static double share(Set<String> wanted, Set<String> candidate) {
        if (wanted.isEmpty()) return 0;
        return (double) wanted.stream().filter(candidate::contains).count() / wanted.size();
    }

    private static String firstAuthor(RemoteTrack track) {
        return track.author().split(",")[0].strip();
    }

    /** The title without what only Spotify writes into it. A title that consists of nothing else stays as it is. */
    private static String mainTitle(String title) {
        String main = REMASTER.matcher(GUESTS.matcher(title).replaceAll(" ")).replaceAll(" ");
        // What was removed may leave empty brackets or a dash behind.
        return words(main).isEmpty() ? title : main.replaceAll("[(\\[]\\s*[)\\]]", " ").replaceAll("[\\s\\-–]+$", "");
    }

    /** Lower-case words without accents and punctuation. */
    private static Set<String> words(String text) {
        String plain = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replaceAll("['’`]", "");
        return Arrays.stream(plain.split("[^\\p{L}\\p{N}]+")).filter(word -> !word.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
