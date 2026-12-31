package com.proxai.usage;

import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/** A time range for the dashboard, split into equal bars: the last 60 minutes, 24 hours or 7 days. */
public enum Period {

    HOUR(60, ChronoUnit.MINUTES),
    DAY(24, ChronoUnit.HOURS),
    WEEK(7, ChronoUnit.DAYS);

    private final int bars;
    private final ChronoUnit unit;

    Period(int bars, ChronoUnit unit) {
        this.bars = bars;
        this.unit = unit;
    }

    /** The start of the first bar. The last bar is the current minute, hour or day. */
    public ZonedDateTime start(ZonedDateTime now) {
        return now.truncatedTo(unit).minus(bars - 1, unit);
    }

    /** The width of one bar, written the way PostgreSQL expects it. */
    public String barWidth() {
        return "1 " + unit;
    }
}
