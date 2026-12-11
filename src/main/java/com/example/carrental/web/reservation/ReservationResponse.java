package com.example.carrental.web.reservation;

import java.time.Instant;
import java.util.UUID;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.ReservationModel;

public record ReservationResponse(
		UUID id,
		CarTypeEnum carType,
		String customerEmail,
		Instant startAt,
		Instant endAt,
		int days) {

	static ReservationResponse from(ReservationModel reservation) {
		return new ReservationResponse(
				reservation.id(),
				reservation.carType(),
				reservation.customerEmail(),
				reservation.period().start(),
				reservation.period().end(),
				reservation.period().days());
	}
}
