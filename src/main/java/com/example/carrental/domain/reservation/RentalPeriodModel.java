package com.example.carrental.domain.reservation;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * The half-open interval [start, end): a car returned at end can be picked up
 * again at that same instant.
 */
public record RentalPeriodModel(Instant start, Instant end) {

	public static final int MIN_DAYS = 1;
	public static final int MAX_DAYS = 365;

	public RentalPeriodModel {
		if (start == null || end == null) {
			throw new IllegalArgumentException("A rental period needs a start and an end");
		}
		if (!end.isAfter(start)) {
			throw new IllegalArgumentException("A rental period must end after it starts");
		}
	}

	/**
	 * The period a client asks for. A rental day is exactly 24 hours.
	 *
	 * @throws InvalidReservationException if the start is not a whole minute, or the days are outside
	 *     {@value #MIN_DAYS} to {@value #MAX_DAYS}
	 */
	public static RentalPeriodModel ofDays(Instant start, int days) {
		if (days < MIN_DAYS || days > MAX_DAYS) {
			throw new InvalidReservationException("days must be between %d and %d".formatted(MIN_DAYS, MAX_DAYS));
		}
		if (!start.truncatedTo(ChronoUnit.MINUTES).equals(start)) {
			throw new InvalidReservationException("startAt must be a whole minute (no seconds or fractions)");
		}
		return new RentalPeriodModel(start, start.plus(Duration.ofDays(days)));
	}

	public boolean overlaps(RentalPeriodModel other) {
		return start.isBefore(other.end) && other.start.isBefore(end);
	}

	public int days() {
		return Math.toIntExact(Duration.between(start, end).toDays());
	}
}
