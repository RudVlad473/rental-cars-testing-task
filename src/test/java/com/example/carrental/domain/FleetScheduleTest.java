package com.example.carrental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FleetScheduleTest {

	private static final Instant DAY_ZERO = Instant.parse("2030-01-10T10:00:00Z");

	private static final RentalPeriod REQUEST = days(10, 20);

	@Nested
	class Availability {

		@Test
		void hasAFreeCarWhenNothingIsBooked() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(1, List.of());

			// Act
			int peak = schedule.peakOccupancy(REQUEST);
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isZero();
			assertThat(hasFreeCar).isTrue();
		}

		@Test
		void hasNoFreeCarWhenTheFleetHoldsNone() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(0, List.of());

			// Act
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(hasFreeCar).isFalse();
		}

		@Test
		void hasNoFreeCarWhenTheOnlyCarIsBookedForPartOfThePeriod() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(1, List.of(days(18, 25)));

			// Act
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(hasFreeCar).isFalse();
		}

		@ParameterizedTest(name = "booking from day {0} to day {1}")
		@CsvSource({
				"5, 10", // ends as the request starts
				"20, 25"}) // starts as the request ends
		void hasAFreeCarWhenABookingOnlyTouchesTheRequest(int from, int to) {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(1, List.of(days(from, to)));

			// Act
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(hasFreeCar).isTrue();
		}
	}

	@Nested
	class PeakOccupancy {

		// A and B both touch the request but never each other, so one car serves both:
		//   A        |==|
		//   B                  |==|
		//   request  |=============|
		@Test
		void countsBookingsThatNeverOverlapEachOtherAsOneCarInUse() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(2, List.of(days(10, 12), days(17, 19)));

			// Act
			int peak = schedule.peakOccupancy(REQUEST);
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(1);
			assertThat(hasFreeCar).isTrue();
		}

		@Test
		void countsBookingsThatOverlapEachOtherAsTwoCarsInUse() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(2, List.of(days(11, 15), days(14, 18)));

			// Act
			int peak = schedule.peakOccupancy(REQUEST);
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(2);
			assertThat(hasFreeCar).isFalse();
		}

		@Test
		void countsBackToBackBookingsAsOneCarInUse() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(2, List.of(days(11, 14), days(14, 17)));

			// Act
			int peak = schedule.peakOccupancy(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(1);
		}

		@Test
		void ignoresBookingsOutsideTheRequestedPeriod() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(1, List.of(days(1, 3), days(30, 33)));

			// Act
			int peak = schedule.peakOccupancy(REQUEST);

			// Assert
			assertThat(peak).isZero();
		}

		@Test
		void countsEveryNestedBooking() {
			// Arrange
			FleetSchedule schedule = new FleetSchedule(3, List.of(days(11, 19), days(12, 18), days(13, 17)));

			// Act
			int peak = schedule.peakOccupancy(REQUEST);
			boolean hasFreeCar = schedule.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(3);
			assertThat(hasFreeCar).isFalse();
		}
	}

	@Nested
	class Construction {

		@Test
		void rejectsANegativeFleetSize() {
			// Act & Assert
			assertThatIllegalArgumentException().isThrownBy(() -> new FleetSchedule(-1, List.of()));
		}
	}

	private static RentalPeriod days(int from, int to) {
		return new RentalPeriod(DAY_ZERO.plus(Duration.ofDays(from)), DAY_ZERO.plus(Duration.ofDays(to)));
	}
}
