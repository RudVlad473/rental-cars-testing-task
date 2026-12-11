package com.example.carrental.web;

import java.time.Instant;

import com.example.carrental.domain.CarType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateReservationRequest(
		@NotNull CarType carType,
		@NotBlank String customerEmail,
		@NotNull Instant startAt,
		@NotNull Integer days) {
}
