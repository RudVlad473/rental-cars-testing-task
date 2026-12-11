package com.example.carrental.service.reservation;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.BookingWindowPolicy;
import com.example.carrental.domain.reservation.FleetAvailabilityPolicy;
import com.example.carrental.domain.reservation.NoCarAvailableException;
import com.example.carrental.domain.reservation.RentalPeriodModel;
import com.example.carrental.domain.reservation.ReservationModel;
import com.example.carrental.persistence.cartype.CarTypeEntity;
import com.example.carrental.persistence.cartype.CarTypeRepository;
import com.example.carrental.persistence.reservation.ReservationEntity;
import com.example.carrental.persistence.reservation.ReservationRepository;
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
	public ReservationModel reserve(CarTypeEnum carType, String customerEmail, Instant startAt, int days) {
		RentalPeriodModel period = RentalPeriodModel.ofDays(startAt, days);
		BookingWindowPolicy.around(clock.instant()).requireAdmits(period.start());

		CarTypeEntity lockedType = carTypes.findByCodeWithLock(carType.name())
				.orElseThrow(() -> new IllegalStateException("Car type is not seeded: " + carType));

		List<RentalPeriodModel> booked = reservations.findOverlapping(carType, period.start(), period.end())
				.stream()
				.map(reservation -> reservation.toDomain().period())
				.toList();
		if (!new FleetAvailabilityPolicy(lockedType.getFleetSize(), booked).hasFreeCarFor(period)) {
			throw new NoCarAvailableException(carType, period);
		}

		return reservations.save(new ReservationEntity(carType, customerEmail, period)).toDomain();
	}

	@Transactional(readOnly = true)
	public Optional<ReservationModel> find(UUID id) {
		return reservations.findById(id).map(ReservationEntity::toDomain);
	}
}
