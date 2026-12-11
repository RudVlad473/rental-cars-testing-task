package com.example.carrental.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.carrental.domain.BookingWindow;
import com.example.carrental.domain.CarType;
import com.example.carrental.domain.FleetSchedule;
import com.example.carrental.domain.RentalPeriod;
import com.example.carrental.domain.Reservation;
import com.example.carrental.persistence.CarTypeEntity;
import com.example.carrental.persistence.CarTypeRepository;
import com.example.carrental.persistence.ReservationEntity;
import com.example.carrental.persistence.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

	private final CarTypeRepository carTypes;
	private final ReservationRepository reservations;

	private final Clock clock;

	public ReservationService(CarTypeRepository carTypes, ReservationRepository reservations, Clock clock) {
		this.carTypes = carTypes;
		this.reservations = reservations;
		this.clock = clock;
	}

	/**
	 * Books a car of the type if one is free for the whole period.
	 *
	 * <p>The car type row is locked before any reservation is read; reading first would let two
	 * transactions both see the last car as free. The isolation must stay READ_COMMITTED so that a
	 * transaction which waited for the lock sees the booking committed while it waited.
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Reservation reserve(CarType carType, String customerEmail, Instant startAt, int days) {
		RentalPeriod period = RentalPeriod.ofDays(startAt, days);
		BookingWindow.around(clock.instant()).requireAdmits(period.start());

		CarTypeEntity lockedType = carTypes.findByCodeForUpdate(carType.name())
				.orElseThrow(() -> new IllegalStateException("Car type is not seeded: " + carType));

		List<RentalPeriod> booked = reservations.findOverlapping(carType, period.start(), period.end())
				.stream()
				.map(reservation -> reservation.toDomain().period())
				.toList();
		if (!new FleetSchedule(lockedType.getFleetSize(), booked).hasFreeCarFor(period)) {
			throw new NoCarAvailableException(carType, period);
		}

		return reservations.save(new ReservationEntity(carType, customerEmail, period)).toDomain();
	}

	@Transactional(readOnly = true)
	public Optional<Reservation> find(UUID id) {
		return reservations.findById(id).map(ReservationEntity::toDomain);
	}
}
