package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import java.util.List;
import java.util.Random;

/**
 * Zufallsquelle des Datengenerators mit festem Seed.
 * <p>
 * Umsetzung FA-06 / Determinismus: Jeder Teil des Generators erhält über {@link #derived} einen eigenen Strom, dessen
 * Seed aus dem Seed des Datensatzes, dem {@link RandomStream} und ggf. der Projektnummer abgeleitet ist. Innerhalb
 * eines Stroms werden die Zahlen in fester Reihenfolge gezogen. Gleicher Seed und gleiche Einstellungen ergeben daher
 * byte-gleiche Dateien, und Änderungen an einem Teil verschieben die übrigen Teile nicht.
 */
final class RandomSource {

    private final Random random;

    RandomSource(long seed) {
        this.random = new Random(seed);
    }

    /**
     * Eigener Strom für einen Teil des Generators. Die Bestandteile werden mit der SplitMix64-Mischfunktion
     * verknüpft, weil {@link Random} bei benachbarten Seeds anfangs ähnliche Zahlen liefert.
     *
     * @param datasetSeed Seed des Datensatzes
     * @param stream      Teil des Generators
     * @param index       Projektnummer bei projektbezogenen Strömen, sonst 0
     */
    static RandomSource derived(long datasetSeed, RandomStream stream, long index) {
        return new RandomSource(mix(mix(mix(datasetSeed) ^ stream.id()) ^ index));
    }

    /** SplitMix64-Finalisierer (Steele, Lea, Flood 2014). */
    static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Gleichverteilt in [min, max). */
    double uniform(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    /** Gleichverteilte ganze Zahl in [min, max] (beide Grenzen eingeschlossen). */
    int uniformInt(int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    /** Normalverteilt mit Mittelwert und Standardabweichung. */
    double gaussian(double mean, double standardDeviation) {
        return mean + random.nextGaussian() * standardDeviation;
    }

    /** {@code true} mit der angegebenen Wahrscheinlichkeit. */
    boolean chance(double probability) {
        return random.nextDouble() < probability;
    }

    /** Poisson-verteilte Anzahl (Verfahren nach Knuth; für die hier verwendeten kleinen Raten ausreichend). */
    int poisson(double rate) {
        if (rate <= 0) {
            return 0;
        }
        double limit = Math.exp(-rate);
        double product = random.nextDouble();
        int count = 0;
        while (product > limit) {
            product *= random.nextDouble();
            count++;
        }
        return count;
    }

    <T> T pick(List<T> values) {
        return values.get(random.nextInt(values.size()));
    }
}
