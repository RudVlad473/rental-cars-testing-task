package com.example.carrental.web.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Stream;

import com.example.carrental.domain.cartype.CarTypeEnum;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

class CreateReservationRequestTest {

	private static final String EMAIL = "jane@example.com";
	private static final Instant START = Instant.parse("2030-01-10T10:00:00Z");

	@Nested
	class FieldConstraints {

		private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

		@Test
		void acceptsAnEmailAsLongAsTheColumn() {
			// Arrange
			String longestEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
			assertThat(longestEmail).hasSize(254);

			// Act
			Set<ConstraintViolation<CreateReservationRequest>> violations =
					VALIDATOR.validate(request(CarTypeEnum.SEDAN, longestEmail, 1));

			// Assert
			assertThat(violations).isEmpty();
		}

		@ParameterizedTest(name = "{0}: {1}")
		@MethodSource("badFields")
		void rejectsABadFieldAndNamesIt(String field, String problem, CreateReservationRequest request) {
			// Act
			Set<ConstraintViolation<CreateReservationRequest>> violations = VALIDATOR.validate(request);

			// Assert
			assertThat(violations)
					.extracting(violation -> violation.getPropertyPath().toString())
					.containsOnly(field);
		}

		/** The rejected field, what is wrong with it, and a request that is otherwise valid. */
		private static Stream<Arguments> badFields() {
			// Well-formed, and one character longer than the column holds.
			String longEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62);
			return Stream.of(
					arguments("days", "0", request(CarTypeEnum.SEDAN, EMAIL, 0)),
					arguments("days", "366", request(CarTypeEnum.SEDAN, EMAIL, 366)),
					arguments("days", "missing", request(CarTypeEnum.SEDAN, EMAIL, null)),
					arguments("customerEmail", "malformed", request(CarTypeEnum.SEDAN, "not-an-email", 1)),
					arguments("customerEmail", "blank", request(CarTypeEnum.SEDAN, "  ", 1)),
					arguments("customerEmail", "missing", request(CarTypeEnum.SEDAN, null, 1)),
					arguments("customerEmail", "255 characters", request(CarTypeEnum.SEDAN, longEmail, 1)),
					arguments("customerEmail", "unpaired surrogate", request(CarTypeEnum.SEDAN, "a\ud800@b.com", 1)),
					arguments("customerEmail", "right-to-left override", request(CarTypeEnum.SEDAN, "a‮@b.com", 1)),
					arguments("customerEmail", "zero-width space", request(CarTypeEnum.SEDAN, "a​@b.com", 1)),
					arguments("carType", "missing", request(null, EMAIL, 1)));
		}
	}

	/** Uses the mapper as the application configures it, because the rule lives in application.properties. */
	@Nested
	@JsonTest
	class CarTypeInJson {

		@Autowired
		private JsonMapper mapper;

		/** Jackson would otherwise read a number as the position of an enum constant: 2 books a van. */
		@ParameterizedTest
		@ValueSource(strings = {"2", "\"2\""})
		void rejectsACarTypeGivenAsANumber(String carTypeJson) {
			// Arrange
			String json = """
					{"carType": %s, "customerEmail": "%s", "startAt": "%s", "days": 1}
					""".formatted(carTypeJson, EMAIL, START);

			// Act & Assert
			assertThatExceptionOfType(MismatchedInputException.class)
					.isThrownBy(() -> mapper.readValue(json, CreateReservationRequest.class))
					.satisfies(exception -> assertThat(exception.getPath())
							.extracting(JacksonException.Reference::getPropertyName)
							.containsExactly("carType"));
		}
	}

	private static CreateReservationRequest request(CarTypeEnum carType, String customerEmail, Integer days) {
		return new CreateReservationRequest(carType, customerEmail, START, days);
	}
}
