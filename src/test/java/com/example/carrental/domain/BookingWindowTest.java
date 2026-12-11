package com.example.carrental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class BookingWindowTest {

	// Not a whole minute, to show the window follows the exact current instant.
	private static final Instant NOW = Instant.parse("2030-01-01T12:00:30Z");
	private static final Instant EARLIEST = Instant.parse("2030-01-01T11:55:30Z");
	private static final Instant LATEST = Instant.parse("2031-01-01T12:00:30Z");

	private final BookingWindow window = BookingWindow.around(NOW);

	@Test
	void reachesFrom5MinutesAgoTo365DaysAhead() {
		assertThat(window.earliest()).isEqualTo(EARLIEST);
		assertThat(window.latest()).isEqualTo(LATEST);
	}

	@Test
	void admitsNow() {
		assertThat(window.admits(NOW)).isTrue();
	}

	@Test
	void includesItsEarliestInstantAndNothingBefore() {
		assertThat(window.admits(EARLIEST)).isTrue();
		assertThat(window.admits(EARLIEST.minusNanos(1))).isFalse();
	}

	@Test
	void includesItsLatestInstantAndNothingAfter() {
		assertThat(window.admits(LATEST)).isTrue();
		assertThat(window.admits(LATEST.plusNanos(1))).isFalse();
	}

	@Test
	void namesBothBoundsWhenItRefusesAStart() {
		assertThatExceptionOfType(InvalidReservationException.class)
				.isThrownBy(() -> window.requireAdmits(LATEST.plusNanos(1)))
				.withMessageContaining(EARLIEST.toString())
				.withMessageContaining(LATEST.toString());
	}
}
