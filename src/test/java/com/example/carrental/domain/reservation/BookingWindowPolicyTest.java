package com.example.carrental.domain.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Instant;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BookingWindowPolicyTest {

	// Not a whole minute, to show the window follows the exact current instant.
	private static final Instant NOW = Instant.parse("2030-01-01T12:00:30Z");
	private static final Instant EARLIEST = Instant.parse("2030-01-01T11:55:30Z");
	private static final Instant LATEST = Instant.parse("2031-01-01T12:00:30Z");

	private final BookingWindowPolicy window = BookingWindowPolicy.around(NOW);

	@Nested
	class Bounds {

		@Test
		void reachesFrom5MinutesAgoTo365DaysAhead() {
			// Act
			Instant earliest = window.earliest();
			Instant latest = window.latest();

			// Assert
			assertThat(earliest).isEqualTo(EARLIEST);
			assertThat(latest).isEqualTo(LATEST);
		}

		@Test
		void admitsNow() {
			// Act
			boolean admitted = window.admits(NOW);

			// Assert
			assertThat(admitted).isTrue();
		}

		@Test
		void includesItsEarliestInstantAndNothingBefore() {
			// Act
			boolean atTheBound = window.admits(EARLIEST);
			boolean justBefore = window.admits(EARLIEST.minusNanos(1));

			// Assert
			assertThat(atTheBound).isTrue();
			assertThat(justBefore).isFalse();
		}

		@Test
		void includesItsLatestInstantAndNothingAfter() {
			// Act
			boolean atTheBound = window.admits(LATEST);
			boolean justAfter = window.admits(LATEST.plusNanos(1));

			// Assert
			assertThat(atTheBound).isTrue();
			assertThat(justAfter).isFalse();
		}
	}

	@Nested
	class Refusal {

		@Test
		void namesBothBoundsWhenItRefusesAStart() {
			// Act & Assert
			assertThatExceptionOfType(InvalidReservationException.class)
					.isThrownBy(() -> window.requireAdmits(LATEST.plusNanos(1)))
					.withMessageContaining(EARLIEST.toString())
					.withMessageContaining(LATEST.toString());
		}
	}
}
