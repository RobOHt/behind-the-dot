package dev.robinzhong.dot.engine;

import dev.robinzhong.dot.engine.Pool.Stay;
import java.util.List;
import java.util.SplittableRandom;

/**
 * What a week looks like before all its patients have left the ICU. Nothing changes in these replays, so the
 * finished weeks are the truth and every difference comes from looking too early.
 */
public final class Delay {

    static final int WEEK_HOURS = 168;

    /** How to treat a patient whose outcome is not known yet. The alert rate counts them either way. */
    public enum Unfinished { COUNT_AS_HEALTHY, LEAVE_OUT }

    /**
     * @param seen       what the charts show that early
     * @param alertRate  share of all patients who had been flagged by then
     * @param open       share of patients whose outcome was not known
     * @param septicOpen the same among those with sepsis
     * @param end        what the charts show in the end
     */
    public record View(Tally seen, double alertRate, double open, double septicOpen, Tally end) {}

    private Delay() {}

    /** Looks at every patient so many days after the end of the week they came in, at a random moment of it. */
    public static View look(List<Stay> stays, double days, Unfinished how, SplittableRandom random) {
        double[] hours = stays.stream().mapToDouble(s -> WEEK_HOURS * random.nextDouble() + days * 24).toArray();
        return look(stays, hours, how);
    }

    /** @param hoursSeen for each patient, how many hours after admission the look is taken */
    static View look(List<Stay> stays, double[] hoursSeen, Unfinished how) {
        int patients = 0, flagged = 0, septic = 0, caught = 0, open = 0, septicOpen = 0, flaggedOfAll = 0;
        for (int i = 0; i < hoursSeen.length; i++) {
            Stay s = stays.get(i);
            boolean flag = s.firstFlag() > 0 && s.firstFlag() <= hoursSeen[i];
            boolean known = (s.septic() ? s.onset() : s.hours()) <= hoursSeen[i];
            if (flag) flaggedOfAll++;
            if (!known) {
                open++;
                if (s.septic()) septicOpen++;
                if (how == Unfinished.LEAVE_OUT) continue;
            }
            patients++;
            if (flag) flagged++;
            if (known && s.septic()) {
                septic++;
                if (flag) caught++;
            }
        }
        Tally end = Pool.tally(stays, Pool.Feed.NORMAL);
        return new View(new Tally(patients, flagged, septic, caught, Double.NaN), (double) flaggedOfAll / stays.size(),
                (double) open / stays.size(), (double) septicOpen / end.septic(), end);
    }
}
