package com.example.carrental.domain.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FleetAvailabilityPolicyTest {

	private static final Instant DAY_ZERO = Instant.parse("2030-01-10T10:00:00Z");

	private static final RentalPeriodModel REQUEST = days(10, 20);

	@Nested
	class Availability {

		@Test
		void hasAFreeCarWhenNothingIsBooked() {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(1, List.of());

			// Act
			int peak = policy.peakOccupancy(REQUEST);
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isZero();
			assertThat(hasFreeCar).isTrue();
		}

		@Test
		void hasNoFreeCarWhenTheFleetHoldsNone() {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(0, List.of());

			// Act
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(hasFreeCar).isFalse();
		}

		@Test
		void hasNoFreeCarWhenTheOnlyCarIsBookedForPartOfThePeriod() {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(1, List.of(days(18, 25)));

			// Act
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(hasFreeCar).isFalse();
		}

		@ParameterizedTest(name = "booking from day {0} to day {1}")
		@CsvSource({
				"5, 10", // ends as the request starts
				"20, 25"}) // starts as the request ends
		void hasAFreeCarWhenABookingOnlyTouchesTheRequest(int from, int to) {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(1, List.of(days(from, to)));

			// Act
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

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
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(2, List.of(days(10, 12), days(17, 19)));

			// Act
			int peak = policy.peakOccupancy(REQUEST);
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(1);
			assertThat(hasFreeCar).isTrue();
		}

		@Test
		void countsBookingsThatOverlapEachOtherAsTwoCarsInUse() {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(2, List.of(days(11, 15), days(14, 18)));

			// Act
			int peak = policy.peakOccupancy(REQUEST);
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(2);
			assertThat(hasFreeCar).isFalse();
		}

		@Test
		void countsBackToBackBookingsAsOneCarInUse() {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(2, List.of(days(11, 14), days(14, 17)));

			// Act
			int peak = policy.peakOccupancy(REQUEST);

			// Assert
			assertThat(peak).isEqualTo(1);
		}

		@Test
		void ignoresBookingsOutsideTheRequestedPeriod() {
			// Arrange
			FleetAvailabilityPolicy policy = new FleetAvailabilityPolicy(1, List.of(days(1, 3), days(30, 33)));

			// Act
			int peak = policy.peakOccupancy(REQUEST);

			// Assert
			assertThat(peak).isZero();
		}

		@Test
		void countsEveryNestedBooking() {
			// Arrange
			FleetAvailabilityPolicy policy =
					new FleetAvailabilityPolicy(3, List.of(days(11, 19), days(12, 18), days(13, 17)));

			// Act
			int peak = policy.peakOccupancy(REQUEST);
			boolean hasFreeCar = policy.hasFreeCarFor(REQUEST);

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
			assertThatIllegalArgumentException().isThrownBy(() -> new FleetAvailabilityPolicy(-1, List.of()));
		}
	}

	private static RentalPeriodModel days(int from, int to) {
		return new RentalPeriodModel(DAY_ZERO.plus(Duration.ofDays(from)), DAY_ZERO.plus(Duration.ofDays(to)));
	}
}
