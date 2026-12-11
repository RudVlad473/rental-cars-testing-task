package com.example.carrental.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * The half-open interval {@code [start, end)}: a car returned at {@code end} can be picked up
 * again at that same instant.
 */
public record RentalPeriod(Instant start, Instant end) {

	public RentalPeriod {
		if (start == null || end == null) {
			throw new IllegalArgumentException("A rental period needs a start and an end");
		}
		if (!end.isAfter(start)) {
			throw new IllegalArgumentException("A rental period must end after it starts");
		}
	}

	/** A rental day is exactly 24 hours. */
	public static RentalPeriod ofDays(Instant start, int days) {
		return new RentalPeriod(start, start.plus(Duration.ofDays(days)));
	}

	public boolean overlaps(RentalPeriod other) {
		return start.isBefore(other.end) && other.start.isBefore(end);
	}

	public int days() {
		return Math.toIntExact(Duration.between(start, end).toDays());
	}
}
