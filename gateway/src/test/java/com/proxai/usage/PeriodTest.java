package com.proxai.usage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;

class PeriodTest {

    private final ZonedDateTime now = ZonedDateTime.parse("2026-03-10T14:25:40+05:30");

    @Test
    void startsAtTheBeginningOfTheFirstBar() {
        assertEquals(ZonedDateTime.parse("2026-03-10T13:26:00+05:30"), Period.HOUR.start(now));
        assertEquals(ZonedDateTime.parse("2026-03-09T15:00:00+05:30"), Period.DAY.start(now));
        assertEquals(ZonedDateTime.parse("2026-03-04T00:00:00+05:30"), Period.WEEK.start(now));
    }
}
