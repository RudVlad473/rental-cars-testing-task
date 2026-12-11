package com.example.carrental.domain.reservation;

import java.util.UUID;

import com.example.carrental.domain.cartype.CarTypeEnum;

public record ReservationModel(UUID id, CarTypeEnum carType, String customerEmail, RentalPeriodModel period) {
}
