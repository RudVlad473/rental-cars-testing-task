package com.example.carrental.persistence.reservation;

import java.time.Instant;
import java.util.UUID;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.RentalPeriodModel;
import com.example.carrental.domain.reservation.ReservationModel;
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
	private CarTypeEnum carType;

	private String customerEmail;

	private Instant startAt;

	private Instant endAt;

	protected ReservationEntity() {
	}

	public ReservationEntity(CarTypeEnum carType, String customerEmail, RentalPeriodModel period) {
		this.carType = carType;
		this.customerEmail = customerEmail;
		this.startAt = period.start();
		this.endAt = period.end();
	}

	public ReservationModel toDomain() {
		return new ReservationModel(id, carType, customerEmail, new RentalPeriodModel(startAt, endAt));
	}
}
