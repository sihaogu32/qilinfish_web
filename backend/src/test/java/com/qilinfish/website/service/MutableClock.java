package com.qilinfish.website.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock the test moves by hand. */
public class MutableClock extends Clock {

    private volatile Instant now = Instant.parse("2026-12-17T00:00:00Z");

    public void advance(Duration __d) { now = now.plus(__d); }
    public void reset() { now = Instant.parse("2026-12-17T00:00:00Z"); }
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId __zone) { return this; }
    @Override public Instant instant() { return now; }
}
