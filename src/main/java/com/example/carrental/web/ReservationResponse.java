package com.example.carrental.web;

import java.time.Instant;
import java.util.UUID;

import com.example.carrental.domain.CarType;
import com.example.carrental.domain.Reservation;

public record ReservationResponse(
		UUID id,
		CarType carType,
		String customerEmail,
		Instant startAt,
		Instant endAt,
		int days) {

	static ReservationResponse from(Reservation reservation) {
		return new ReservationResponse(
				reservation.id(),
				reservation.carType(),
				reservation.customerEmail(),
				reservation.period().start(),
				reservation.period().end(),
				reservation.period().days());
	}
}
