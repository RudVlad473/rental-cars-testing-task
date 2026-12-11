package com.example.carrental.web.reservation;

import java.time.Instant;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.RentalPeriodModel;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record CreateReservationRequest(
		@NotNull CarTypeEnum carType,
		// Matches the width of the column.
		@NotBlank @Email @Size(max = 254)
		// @Email lets through control, invisible and text-reversing characters, and broken surrogates.
		@Pattern(regexp = "[^\\p{Cc}\\p{Cf}\\p{Cs}]*", message = "must not contain control or invisible characters")
		String customerEmail,
		@NotNull @JsonDeserialize(using = OffsetRequiredInstantDeserializer.class) Instant startAt,
		@NotNull @Min(RentalPeriodModel.MIN_DAYS) @Max(RentalPeriodModel.MAX_DAYS) Integer days) {
}
