package com.example.carrental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FleetScheduleTest {

	private static final Instant DAY_ZERO = Instant.parse("2030-01-10T10:00:00Z");

	private static final RentalPeriod REQUEST = days(10, 20);

	@Test
	void hasAFreeCarWhenNothingIsBooked() {
		FleetSchedule schedule = new FleetSchedule(1, List.of());

		assertThat(schedule.peakOccupancy(REQUEST)).isZero();
		assertThat(schedule.hasFreeCarFor(REQUEST)).isTrue();
	}

	@Test
	void hasNoFreeCarWhenTheFleetHoldsNone() {
		assertThat(new FleetSchedule(0, List.of()).hasFreeCarFor(REQUEST)).isFalse();
	}

	@Test
	void hasNoFreeCarWhenTheOnlyCarIsBookedForPartOfThePeriod() {
		FleetSchedule schedule = new FleetSchedule(1, List.of(days(18, 25)));

		assertThat(schedule.hasFreeCarFor(REQUEST)).isFalse();
	}

	@ParameterizedTest(name = "booking from day {0} to day {1}")
	@CsvSource({
			"5, 10", // ends as the request starts
			"20, 25"}) // starts as the request ends
	void hasAFreeCarWhenABookingOnlyTouchesTheRequest(int from, int to) {
		FleetSchedule schedule = new FleetSchedule(1, List.of(days(from, to)));

		assertThat(schedule.hasFreeCarFor(REQUEST)).isTrue();
	}

	// A and B both touch the request but never each other, so one car serves both:
	//   A        |==|
	//   B                  |==|
	//   request  |=============|
	@Test
	void countsBookingsThatNeverOverlapEachOtherAsOneCarInUse() {
		FleetSchedule schedule = new FleetSchedule(2, List.of(days(10, 12), days(17, 19)));

		assertThat(schedule.peakOccupancy(REQUEST)).isEqualTo(1);
		assertThat(schedule.hasFreeCarFor(REQUEST)).isTrue();
	}

	@Test
	void countsBookingsThatOverlapEachOtherAsTwoCarsInUse() {
		FleetSchedule schedule = new FleetSchedule(2, List.of(days(11, 15), days(14, 18)));

		assertThat(schedule.peakOccupancy(REQUEST)).isEqualTo(2);
		assertThat(schedule.hasFreeCarFor(REQUEST)).isFalse();
	}

	@Test
	void countsBackToBackBookingsAsOneCarInUse() {
		FleetSchedule schedule = new FleetSchedule(2, List.of(days(11, 14), days(14, 17)));

		assertThat(schedule.peakOccupancy(REQUEST)).isEqualTo(1);
	}

	@Test
	void ignoresBookingsOutsideTheRequestedPeriod() {
		FleetSchedule schedule = new FleetSchedule(1, List.of(days(1, 3), days(30, 33)));

		assertThat(schedule.peakOccupancy(REQUEST)).isZero();
	}

	@Test
	void countsEveryNestedBooking() {
		FleetSchedule schedule = new FleetSchedule(3, List.of(days(11, 19), days(12, 18), days(13, 17)));

		assertThat(schedule.peakOccupancy(REQUEST)).isEqualTo(3);
		assertThat(schedule.hasFreeCarFor(REQUEST)).isFalse();
	}

	@Test
	void rejectsANegativeFleetSize() {
		assertThatIllegalArgumentException().isThrownBy(() -> new FleetSchedule(-1, List.of()));
	}

	private static RentalPeriod days(int from, int to) {
		return new RentalPeriod(DAY_ZERO.plus(Duration.ofDays(from)), DAY_ZERO.plus(Duration.ofDays(to)));
	}
}
