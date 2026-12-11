package com.example.carrental.service.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.InvalidReservationException;
import com.example.carrental.domain.reservation.NoCarAvailableException;
import com.example.carrental.domain.reservation.RentalPeriodModel;
import com.example.carrental.domain.reservation.ReservationModel;
import com.example.carrental.persistence.cartype.CarTypeEntity;
import com.example.carrental.persistence.cartype.CarTypeRepository;
import com.example.carrental.persistence.reservation.ReservationEntity;
import com.example.carrental.persistence.reservation.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

	private static final String EMAIL = "jane@example.com";
	private static final Instant START = Instant.parse("2030-01-10T10:00:00Z");
	private static final Instant THREE_DAYS_LATER = Instant.parse("2030-01-13T10:00:00Z");

	@Mock
	private CarTypeRepository carTypes;

	@Mock
	private ReservationRepository reservations;

	private ReservationService service;

	@BeforeEach
	void createService() {
		Clock clock = Clock.fixed(Instant.parse("2030-01-01T12:00:00Z"), ZoneOffset.UTC);
		service = new ReservationService(carTypes, reservations, clock);
	}

	@Nested
	class WhenACarIsFree {

		@Test
		void savesTheReservationWhenACarIsFree() {
			// Arrange
			givenSedanFleetOf(1);
			givenOverlappingReservations(List.of());
			when(reservations.save(any(ReservationEntity.class))).then(returnsFirstArg());

			// Act
			ReservationModel reservation = service.reserve(CarTypeEnum.SEDAN, EMAIL, START, 3);

			// Assert
			ArgumentCaptor<ReservationEntity> saved = ArgumentCaptor.forClass(ReservationEntity.class);
			verify(reservations).save(saved.capture());
			ReservationModel stored = saved.getValue().toDomain();
			assertThat(stored.carType()).isEqualTo(CarTypeEnum.SEDAN);
			assertThat(stored.customerEmail()).isEqualTo(EMAIL);
			assertThat(stored.period()).isEqualTo(new RentalPeriodModel(START, THREE_DAYS_LATER));
			assertThat(reservation).isEqualTo(stored);
		}

		@Test
		void locksTheCarTypeBeforeReadingItsReservations() {
			// Arrange
			givenSedanFleetOf(1);
			givenOverlappingReservations(List.of());
			when(reservations.save(any(ReservationEntity.class))).then(returnsFirstArg());

			// Act
			service.reserve(CarTypeEnum.SEDAN, EMAIL, START, 3);

			// Assert
			InOrder order = inOrder(carTypes, reservations);
			order.verify(carTypes).findByCodeWithLock("SEDAN");
			order.verify(reservations).findOverlapping(CarTypeEnum.SEDAN, START, THREE_DAYS_LATER);
		}
	}

	@Nested
	class WhenEveryCarIsTaken {

		@Test
		void rejectsWithoutSavingWhenEveryCarIsTaken() {
			// Arrange
			givenSedanFleetOf(1);
			givenOverlappingReservations(List.of(
					new ReservationEntity(CarTypeEnum.SEDAN, "john@example.com", RentalPeriodModel.ofDays(START, 1))));

			// Act & Assert
			assertThatExceptionOfType(NoCarAvailableException.class)
					.isThrownBy(() -> service.reserve(CarTypeEnum.SEDAN, EMAIL, START, 3));

			// Assert
			verify(reservations, never()).save(any());
		}
	}

	@Nested
	class BookingWindow {

		@ParameterizedTest
		@CsvSource({
				"2030-01-01T11:55:00Z", // exactly 5 minutes ago
				"2031-01-01T12:00:00Z"}) // exactly 365 days ahead
		void acceptsAStartOnEitherEdgeOfTheBookingWindow(Instant start) {
			// Arrange
			givenSedanFleetOf(1);
			when(reservations.save(any(ReservationEntity.class))).then(returnsFirstArg());

			// Act
			service.reserve(CarTypeEnum.SEDAN, EMAIL, start, 1);

			// Assert
			verify(reservations).save(any(ReservationEntity.class));
		}

		@ParameterizedTest
		@CsvSource({
				"2030-01-01T11:54:00Z", // 6 minutes ago
				"2031-01-01T12:01:00Z", // 365 days and a minute ahead
				"2030-01-10T10:00:30Z"}) // not a whole minute
		void rejectsABadStartBeforeTouchingTheDatabase(Instant start) {
			// Act & Assert
			assertThatExceptionOfType(InvalidReservationException.class)
					.isThrownBy(() -> service.reserve(CarTypeEnum.SEDAN, EMAIL, start, 1));

			// Assert
			verifyNoInteractions(carTypes, reservations);
		}
	}

	private void givenSedanFleetOf(int fleetSize) {
		when(carTypes.findByCodeWithLock("SEDAN")).thenReturn(Optional.of(new CarTypeEntity("SEDAN", fleetSize)));
	}

	private void givenOverlappingReservations(List<ReservationEntity> overlapping) {
		when(reservations.findOverlapping(CarTypeEnum.SEDAN, START, THREE_DAYS_LATER)).thenReturn(overlapping);
	}
}
