package com.example.carrental.domain.reservation;

import java.time.Duration;
import java.time.Instant;

/** The start times a reservation made at a given moment may ask for, both bounds included. */
public record BookingWindowPolicy(Instant earliest, Instant latest) {

	/** Lets a "right now" request survive the trip to the server. */
	static final Duration GRACE = Duration.ofMinutes(5);
	static final Duration HORIZON = Duration.ofDays(365);

	public static BookingWindowPolicy around(Instant now) {
		return new BookingWindowPolicy(now.minus(GRACE), now.plus(HORIZON));
	}

	public boolean admits(Instant start) {
		return !start.isBefore(earliest) && !start.isAfter(latest);
	}

	/** @throws InvalidReservationException if the window does not admit the start */
	public void requireAdmits(Instant start) {
		if (!admits(start)) {
			throw new InvalidReservationException("startAt must be between %s and %s".formatted(earliest, latest));
		}
	}
}
