package com.example.carrental.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.example.carrental.domain.CarType;
import com.example.carrental.domain.RentalPeriod;
import com.example.carrental.domain.Reservation;
import com.example.carrental.persistence.CarTypeEntity;
import com.example.carrental.persistence.CarTypeRepository;
import com.example.carrental.persistence.ReservationEntity;
import com.example.carrental.persistence.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
		service = new ReservationService(carTypes, reservations);
	}

	@Test
	void savesTheReservationWhenACarIsFree() {
		givenSedanFleetOf(1);
		givenOverlappingReservations(List.of());
		when(reservations.save(any(ReservationEntity.class))).then(returnsFirstArg());

		Reservation reservation = service.reserve(CarType.SEDAN, EMAIL, START, 3);

		ArgumentCaptor<ReservationEntity> saved = ArgumentCaptor.forClass(ReservationEntity.class);
		verify(reservations).save(saved.capture());
		Reservation stored = saved.getValue().toDomain();
		assertThat(stored.carType()).isEqualTo(CarType.SEDAN);
		assertThat(stored.customerEmail()).isEqualTo(EMAIL);
		assertThat(stored.period()).isEqualTo(new RentalPeriod(START, THREE_DAYS_LATER));
		assertThat(reservation).isEqualTo(stored);
	}

	@Test
	void locksTheCarTypeBeforeReadingItsReservations() {
		givenSedanFleetOf(1);
		givenOverlappingReservations(List.of());
		when(reservations.save(any(ReservationEntity.class))).then(returnsFirstArg());

		service.reserve(CarType.SEDAN, EMAIL, START, 3);

		InOrder order = inOrder(carTypes, reservations);
		order.verify(carTypes).findByCodeForUpdate("SEDAN");
		order.verify(reservations).findOverlapping(CarType.SEDAN, START, THREE_DAYS_LATER);
	}

	@Test
	void rejectsWithoutSavingWhenEveryCarIsTaken() {
		givenSedanFleetOf(1);
		givenOverlappingReservations(List.of(
				new ReservationEntity(CarType.SEDAN, "john@example.com", RentalPeriod.ofDays(START, 1))));

		assertThatExceptionOfType(NoCarAvailableException.class)
				.isThrownBy(() -> service.reserve(CarType.SEDAN, EMAIL, START, 3));

		verify(reservations, never()).save(any());
	}

	private void givenSedanFleetOf(int fleetSize) {
		when(carTypes.findByCodeForUpdate("SEDAN")).thenReturn(Optional.of(new CarTypeEntity("SEDAN", fleetSize)));
	}

	private void givenOverlappingReservations(List<ReservationEntity> overlapping) {
		when(reservations.findOverlapping(CarType.SEDAN, START, THREE_DAYS_LATER)).thenReturn(overlapping);
	}
}
