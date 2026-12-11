package com.example.carrental.domain.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RentalPeriodModelTest {

	private static final Instant START = Instant.parse("2030-01-10T10:00:00Z");

	@Nested
	class StartTime {

		@Test
		void acceptsAStartOnAWholeMinute() {
			// Act
			RentalPeriodModel period = RentalPeriodModel.ofDays(START, 1);

			// Assert
			assertThat(period.start()).isEqualTo(START);
		}

		@ParameterizedTest
		@CsvSource({"2030-01-10T10:00:30Z", "2030-01-10T10:00:00.000000001Z"})
		void rejectsAStartWithSecondsOrFractions(Instant start) {
			// Act & Assert
			assertThatExceptionOfType(InvalidReservationException.class)
					.isThrownBy(() -> RentalPeriodModel.ofDays(start, 1))
					.withMessageContaining("whole minute");
		}
	}

	@Nested
	class LengthInDays {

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
			// Act
			RentalPeriodModel period = RentalPeriodModel.ofDays(start, days);

			// Assert
			assertThat(Duration.between(start, period.end())).isEqualTo(Duration.ofHours(24L * days));
		}

		@ParameterizedTest
		@ValueSource(ints = {-1, 0, 366})
		void rejectsARentalOutside1To365Days(int days) {
			// Act & Assert
			assertThatExceptionOfType(InvalidReservationException.class)
					.isThrownBy(() -> RentalPeriodModel.ofDays(START, days))
					.withMessageContaining("days");
		}
	}

	@Nested
	class Overlap {

		@Test
		void doesNotOverlapAPeriodItOnlyTouches() {
			// Arrange
			RentalPeriodModel first = RentalPeriodModel.ofDays(START, 1);
			RentalPeriodModel next = RentalPeriodModel.ofDays(first.end(), 1);

			// Act
			boolean firstOverlapsNext = first.overlaps(next);
			boolean nextOverlapsFirst = next.overlaps(first);

			// Assert
			assertThat(firstOverlapsNext).isFalse();
			assertThat(nextOverlapsFirst).isFalse();
		}

		@Test
		void overlapsAPeriodSharingOneMinute() {
			// Arrange
			RentalPeriodModel first = RentalPeriodModel.ofDays(START, 1);
			RentalPeriodModel next = RentalPeriodModel.ofDays(first.end().minus(Duration.ofMinutes(1)), 1);

			// Act
			boolean firstOverlapsNext = first.overlaps(next);
			boolean nextOverlapsFirst = next.overlaps(first);

			// Assert
			assertThat(firstOverlapsNext).isTrue();
			assertThat(nextOverlapsFirst).isTrue();
		}
	}

	@Nested
	class Construction {

		@Test
		void cannotEndAtTheInstantItStarts() {
			// Act & Assert
			assertThatIllegalArgumentException().isThrownBy(() -> new RentalPeriodModel(START, START));
		}
	}
}
