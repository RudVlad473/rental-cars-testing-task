package com.example.carrental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RentalPeriodTest {

	private static final Instant START = Instant.parse("2030-01-10T10:00:00Z");

	@Test
	void acceptsAStartOnAWholeMinute() {
		assertThat(RentalPeriod.ofDays(START, 1).start()).isEqualTo(START);
	}

	@ParameterizedTest
	@CsvSource({"2030-01-10T10:00:30Z", "2030-01-10T10:00:00.000000001Z"})
	void rejectsAStartWithSecondsOrFractions(Instant start) {
		assertThatExceptionOfType(InvalidReservationException.class)
				.isThrownBy(() -> RentalPeriod.ofDays(start, 1))
				.withMessageContaining("whole minute");
	}

	@ParameterizedTest
	@CsvSource({
			"2030-01-10T10:00:00Z, 1",
			"2030-01-10T10:00:00Z, 2",
			"2030-01-10T10:00:00Z, 30",
			"2030-01-10T10:00:00Z, 365",
			// The eve of a European daylight-saving change: UTC has none.
			"2030-03-30T10:00:00Z, 1",
			"2030-03-30T10:00:00Z, 2",
			"2030-03-30T10:00:00Z, 30"})
	void lastsExactly24HoursPerDay(Instant start, int days) {
		RentalPeriod period = RentalPeriod.ofDays(start, days);

		assertThat(Duration.between(start, period.end())).isEqualTo(Duration.ofHours(24L * days));
	}

	@ParameterizedTest
	@ValueSource(ints = {-1, 0, 366})
	void rejectsARentalOutside1To365Days(int days) {
		assertThatExceptionOfType(InvalidReservationException.class)
				.isThrownBy(() -> RentalPeriod.ofDays(START, days))
				.withMessageContaining("days");
	}

	@Test
	void doesNotOverlapAPeriodItOnlyTouches() {
		RentalPeriod first = RentalPeriod.ofDays(START, 1);
		RentalPeriod next = RentalPeriod.ofDays(first.end(), 1);

		assertThat(first.overlaps(next)).isFalse();
		assertThat(next.overlaps(first)).isFalse();
	}

	@Test
	void overlapsAPeriodSharingOneMinute() {
		RentalPeriod first = RentalPeriod.ofDays(START, 1);
		RentalPeriod next = RentalPeriod.ofDays(first.end().minus(Duration.ofMinutes(1)), 1);

		assertThat(first.overlaps(next)).isTrue();
		assertThat(next.overlaps(first)).isTrue();
	}

	@Test
	void cannotEndAtTheInstantItStarts() {
		assertThatIllegalArgumentException().isThrownBy(() -> new RentalPeriod(START, START));
	}
}
