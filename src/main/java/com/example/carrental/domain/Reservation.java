package com.example.carrental.domain;

import java.util.UUID;

public record Reservation(UUID id, CarType carType, String customerEmail, RentalPeriod period) {
}
