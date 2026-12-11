package com.example.carrental.persistence;

import java.time.Instant;
import java.util.UUID;

import com.example.carrental.domain.CarType;
import com.example.carrental.domain.RentalPeriod;
import com.example.carrental.domain.Reservation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reservation")
public class ReservationEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Enumerated(EnumType.STRING)
	@Column(name = "car_type_code")
	private CarType carType;

	private String customerEmail;

	private Instant startAt;

	private Instant endAt;

	protected ReservationEntity() {
	}

	public ReservationEntity(CarType carType, String customerEmail, RentalPeriod period) {
		this.carType = carType;
		this.customerEmail = customerEmail;
		this.startAt = period.start();
		this.endAt = period.end();
	}

	public Reservation toDomain() {
		return new Reservation(id, carType, customerEmail, new RentalPeriod(startAt, endAt));
	}
}
