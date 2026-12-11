package com.example.carrental.web;

import java.time.Instant;

import com.example.carrental.domain.CarType;
import com.example.carrental.domain.RentalPeriod;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record CreateReservationRequest(
		@NotNull CarType carType,
		// Matches the width of the column.
		@NotBlank @Email @Size(max = 254) String customerEmail,
		@NotNull @JsonDeserialize(using = OffsetRequiredInstantDeserializer.class) Instant startAt,
		@NotNull @Min(RentalPeriod.MIN_DAYS) @Max(RentalPeriod.MAX_DAYS) Integer days) {
}
