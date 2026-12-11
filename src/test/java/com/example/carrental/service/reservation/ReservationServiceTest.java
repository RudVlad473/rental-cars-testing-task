package com.example.carrental.service.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.InvalidReservationException;
import com.example.carrental.domain.reservation.NoCarAvailableException;
import com.example.carrental.domain.reservation.RentalPeriodModel;
import com.example.carrental.domain.reservation.ReservationModel;
import com.example.carrental.persistence.reservation.ReservationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ReservationServiceTest {

	private static final String EMAIL = "jane@example.com";

	@Autowired
	private ReservationService service;

	@Autowired
	private ReservationRepository reservations;

	@AfterEach
	void deleteReservations() {
		reservations.deleteAll();
	}

	@Nested
	class WhenACarIsFree {

		@Test
		void savesTheReservation() {
			// Arrange
			Instant start = minutesFromNow(Duration.ofDays(10));

			// Act
			ReservationModel reservation = service.reserve(CarTypeEnum.SEDAN, EMAIL, start, 3);

			// Assert
			assertThat(reservation.carType()).isEqualTo(CarTypeEnum.SEDAN);
			assertThat(reservation.customerEmail()).isEqualTo(EMAIL);
			assertThat(reservation.period())
					.isEqualTo(new RentalPeriodModel(start, start.plus(Duration.ofHours(72))));
			assertThat(service.find(reservation.id())).contains(reservation);
		}
	}

	@Nested
	class WhenEveryCarIsTaken {

		@Test
		void rejectsWithoutSaving() {
			// Arrange
			Instant start = minutesFromNow(Duration.ofDays(10));
			service.reserve(CarTypeEnum.VAN, "john@example.com", start, 1);

			// Act & Assert
			assertThatExceptionOfType(NoCarAvailableException.class)
					.isThrownBy(() -> service.reserve(CarTypeEnum.VAN, EMAIL, start, 3));

			// Assert
			assertThat(reservations.count()).isEqualTo(1);
		}
	}

	/** The exact edges are pinned in BookingWindowPolicyTest; here the clock is real, so stay a minute inside. */
	@Nested
	class BookingWindow {

		@ParameterizedTest
		@CsvSource({
				"PT-4M", // just inside the 5 minutes of grace
				"P364D"}) // just inside a year ahead
		void acceptsAStartNearEitherEdge(Duration fromNow) {
			// Arrange
			Instant start = minutesFromNow(fromNow);

			// Act
			service.reserve(CarTypeEnum.SEDAN, EMAIL, start, 1);

			// Assert
			assertThat(reservations.count()).isEqualTo(1);
		}

		@ParameterizedTest
		@CsvSource({
				"PT-7M", // past the grace period
				"P366D", // more than a year ahead
				"P10DT30S"}) // not a whole minute
		void rejectsABadStartAndSavesNothing(Duration fromNow) {
			// Arrange
			Instant start = minutesFromNow(fromNow);

			// Act & Assert
			assertThatExceptionOfType(InvalidReservationException.class)
					.isThrownBy(() -> service.reserve(CarTypeEnum.SEDAN, EMAIL, start, 1));

			// Assert
			assertThat(reservations.count()).isZero();
		}
	}

	/** The current whole minute, shifted by the offset. */
	private static Instant minutesFromNow(Duration offset) {
		return Instant.now().truncatedTo(ChronoUnit.MINUTES).plus(offset);
	}
}
