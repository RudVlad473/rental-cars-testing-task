package com.example.carrental.domain;

import java.time.Duration;
import java.time.Instant;

/** The start times a reservation made at a given moment may ask for, both bounds included. */
public record BookingWindow(Instant earliest, Instant latest) {

	static final Duration GRACE = Duration.ofMinutes(5);
	static final Duration HORIZON = Duration.ofDays(365);

	public static BookingWindow around(Instant now) {
		return new BookingWindow(now, now);
	}

	public boolean admits(Instant start) {
		return true;
	}

	public void requireAdmits(Instant start) {
	}
}
