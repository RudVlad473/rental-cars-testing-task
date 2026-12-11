package com.example.carrental.web.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
class ReservationApiIntegrationTest {

	private static final String EMAIL = "jane@example.com";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@AfterEach
	void deleteReservations() {
		jdbc.update("DELETE FROM reservation");
	}

	@Nested
	class CreatingAndReadingBack {

		@Test
		void reservesACarAndReadsItBack() throws Exception {
			// Arrange
			Instant start = daysFromNow(10);

			// Act
			MvcTestResult created = reserve("SEDAN", start, 3);

			// Assert
			assertThat(created).hasStatus(HttpStatus.CREATED);
			String id = read(created, "$.id");
			String location = created.getResponse().getHeader(HttpHeaders.LOCATION);
			assertThat(location).startsWith("http://").endsWith("/api/reservations/" + id);
			assertThat(created).bodyJson().extractingPath("$.carType").isEqualTo("SEDAN");
			assertThat(created).bodyJson().extractingPath("$.customerEmail").isEqualTo(EMAIL);
			assertThat(Instant.parse(read(created, "$.startAt"))).isEqualTo(start);
			assertThat(Instant.parse(read(created, "$.endAt"))).isEqualTo(start.plus(Duration.ofHours(72)));
			assertThat(created).bodyJson().extractingPath("$.days").isEqualTo(3);

			// Act: read it back
			MvcTestResult fetched = mvc.get().uri(URI.create(location)).exchange();

			// Assert: read it back
			assertThat(fetched).hasStatusOk().bodyJson().extractingPath("$.id").isEqualTo(id);
			assertThat(Instant.parse(read(fetched, "$.startAt"))).isEqualTo(start);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reservation", Integer.class)).isEqualTo(1);
		}
	}

	@Nested
	class FleetLimit {

		@Test
		void rejectsTheFourthSedanForTheSamePeriod() {
			// Arrange
			Instant start = daysFromNow(20);
			for (int sedan = 1; sedan <= 3; sedan++) {
				assertThat(reserve("SEDAN", start, 2)).hasStatus(HttpStatus.CREATED);
			}

			// Act
			MvcTestResult rejected = reserve("SEDAN", start, 2);

			// Assert
			assertNoCarAvailable(rejected);
			assertThat(rejected).bodyText().doesNotContain(EMAIL);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reservation", Integer.class)).isEqualTo(3);
		}

		@Test
		void rejectsASecondVanForTheSamePeriod() {
			// Arrange
			Instant start = daysFromNow(30);
			assertThat(reserve("VAN", start, 2)).hasStatus(HttpStatus.CREATED);

			// Act
			MvcTestResult rejected = reserve("VAN", start, 2);

			// Assert
			assertNoCarAvailable(rejected);
		}

		@Test
		void acceptsAPickupAtTheInstantTheCarIsReturned() {
			// Arrange
			Instant start = daysFromNow(40);
			assertThat(reserve("VAN", start, 1)).hasStatus(HttpStatus.CREATED);

			// Act
			MvcTestResult next = reserve("VAN", start.plus(Duration.ofDays(1)), 1);

			// Assert
			assertThat(next).hasStatus(HttpStatus.CREATED);
		}

		@Test
		void judgesAvailabilityByPeakUseNotByTheNumberOfOverlappingReservations() {
			// Arrange
			Instant start = daysFromNow(50);
			assertThat(reserve("SUV", start, 1)).hasStatus(HttpStatus.CREATED);
			assertThat(reserve("SUV", start.plus(Duration.ofDays(2)), 1)).hasStatus(HttpStatus.CREATED);

			// Act
			// Overlaps both bookings above, but they never overlap each other: one of the two SUVs is free.
			MvcTestResult spanningBoth = reserve("SUV", start, 3);

			// Assert
			assertThat(spanningBoth).hasStatus(HttpStatus.CREATED);

			// Act: once the fleet is full
			// Now both SUVs are taken on the first day.
			MvcTestResult onTheFirstDay = reserve("SUV", start, 1);

			// Assert: once the fleet is full
			assertNoCarAvailable(onTheFirstDay);
		}
	}

	@Nested
	class StartTimeFormat {

		@Test
		void rejectsAStartTimeWithoutAnOffset() {
			// Arrange
			String withoutOffset = daysFromNow(10).toString().substring(0, 16);

			// Act
			MvcTestResult result = reserveStartingAt("\"" + withoutOffset + "\"");

			// Assert
			assertBadRequest(result);
		}

		@Test
		void rejectsAStartTimeGivenAsANumber() {
			// Act
			MvcTestResult result = reserveStartingAt(Long.toString(daysFromNow(10).getEpochSecond()));

			// Assert
			assertBadRequest(result);
		}

		@Test
		void rejectsAStartTimeGivenAsANumericString() {
			// Act
			MvcTestResult result = reserveStartingAt("\"" + daysFromNow(10).getEpochSecond() + "\"");

			// Assert
			assertBadRequest(result);
		}

		@Test
		void rejectsAStartTimeWithSeconds() {
			// Act
			MvcTestResult result = reserveStartingAt("\"" + daysFromNow(10).plusSeconds(30) + "\"");

			// Assert
			assertBadRequest(result);
			assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Invalid reservation request");
			assertThat(result).bodyJson().extractingPath("$.detail").asString().contains("whole minute");
		}

		@Test
		void rejectsAStartTimeWithAFractionOfASecond() {
			// Act
			MvcTestResult result = reserveStartingAt("\"" + daysFromNow(10).plusMillis(500) + "\"");

			// Assert
			assertBadRequest(result);
		}

		@Test
		void storesAStartTimeWithAnOffsetAsTheSameInstantInUtc() throws Exception {
			// Arrange
			Instant start = daysFromNow(10);

			// Act
			MvcTestResult created = reserveStartingAt("\"" + start.atOffset(ZoneOffset.ofHours(2)) + "\"");

			// Assert
			assertThat(created).hasStatus(HttpStatus.CREATED);
			assertThat(read(created, "$.startAt")).isEqualTo(start.toString());

			// Act: read it back
			String location = created.getResponse().getHeader(HttpHeaders.LOCATION);
			MvcTestResult fetched = mvc.get().uri(URI.create(location)).exchange();

			// Assert: read it back
			assertThat(read(fetched, "$.startAt")).isEqualTo(start.toString());
		}

		@Test
		void acceptsAStartTimeWrittenWithoutSeconds() {
			// Arrange
			String toTheMinute = daysFromNow(10).toString().substring(0, 16) + "Z";

			// Act
			MvcTestResult result = reserveStartingAt("\"" + toTheMinute + "\"");

			// Assert
			assertThat(result).hasStatus(HttpStatus.CREATED);
		}
	}

	@Nested
	class BookingWindow {

		@Test
		void rejectsAStartInThePast() {
			// Act
			MvcTestResult result = reserve("SEDAN", daysFromNow(-1), 1);

			// Assert
			assertBadRequest(result);
		}

		@Test
		void acceptsAStartAFewMinutesAgo() {
			// Arrange
			Instant twoMinutesAgo = daysFromNow(0).minus(Duration.ofMinutes(2));

			// Act
			MvcTestResult result = reserve("SEDAN", twoMinutesAgo, 1);

			// Assert
			assertThat(result).hasStatus(HttpStatus.CREATED);
		}

		@Test
		void rejectsAStartMoreThanAYearAhead() {
			// Act
			MvcTestResult result = reserve("SEDAN", daysFromNow(400), 1);

			// Assert
			assertBadRequest(result);
		}
	}

	@Nested
	class RentalLength {

		@Test
		void acceptsARentalOfOneDay() {
			// Act
			MvcTestResult result = reserve("SEDAN", daysFromNow(10), 1);

			// Assert
			assertThat(result).hasStatus(HttpStatus.CREATED);
		}

		@Test
		void acceptsARentalOf365Days() throws Exception {
			// Arrange
			Instant start = daysFromNow(10);

			// Act
			MvcTestResult created = reserve("SEDAN", start, 365);

			// Assert
			assertThat(created).hasStatus(HttpStatus.CREATED);
			assertThat(Instant.parse(read(created, "$.endAt"))).isEqualTo(start.plus(Duration.ofHours(8760)));
		}

		@Test
		void rejectsAFractionalNumberOfDays() {
			// Act
			MvcTestResult result = reserveWith("days", "1.5");

			// Assert
			assertBadRequest(result);
		}
	}

	@Nested
	class RequestFieldValidation {

		@Test
		void acceptsAnEmailAsLongAsTheColumn() {
			// Arrange
			String longestEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
			assertThat(longestEmail).hasSize(254);

			// Act
			MvcTestResult result = reserveWith("customerEmail", "\"" + longestEmail + "\"");

			// Assert
			assertThat(result).hasStatus(HttpStatus.CREATED);
		}

		/** Jackson would otherwise read a number as the position of an enum constant: 2 books a van. */
		@ParameterizedTest
		@ValueSource(strings = {"2", "\"2\""})
		void rejectsACarTypeGivenAsANumber(String carTypeJson) {
			// Act
			MvcTestResult result = reserveWith("carType", carTypeJson);

			// Assert
			assertBadRequest(result);
		}

		@ParameterizedTest(name = "{0} = {1}")
		@MethodSource("badFields")
		void rejectsABadFieldAndNamesIt(String field, String json) {
			// Act
			MvcTestResult result = reserveWith(field, json);

			// Assert
			assertBadRequest(result);
			assertThat(result).bodyJson().hasPath("$.errors." + field);
		}

		/** A field and the raw JSON to send for it; null leaves the field out. */
		private static Stream<Arguments> badFields() {
			// Well-formed, and one character longer than the column holds.
			String longEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62);
			return Stream.of(
					arguments("days", "0"),
					arguments("days", "366"),
					arguments("days", null),
					arguments("customerEmail", "\"not-an-email\""),
					arguments("customerEmail", "\"  \""),
					arguments("customerEmail", null),
					arguments("customerEmail", "\"" + longEmail + "\""),
					arguments("carType", null));
		}
	}

	@Nested
	class LookingUp {

		@Test
		void answersAnUnknownReservationIdWithProblemDetails() {
			// Act
			MvcTestResult result = mvc.get().uri("/api/reservations/{id}", UUID.randomUUID()).exchange();

			// Assert
			assertThat(result)
					.hasStatus(HttpStatus.NOT_FOUND)
					.hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
		}
	}

	private static void assertBadRequest(MvcTestResult result) {
		assertThat(result)
				.hasStatus(HttpStatus.BAD_REQUEST)
				.hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
	}

	private static void assertNoCarAvailable(MvcTestResult result) {
		assertThat(result)
				.hasStatus(HttpStatus.CONFLICT)
				.hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(409);
		assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("No car available");
	}

	private MvcTestResult reserve(String carType, Instant start, int days) {
		return post("""
				{"carType": "%s", "customerEmail": "%s", "startAt": "%s", "days": %d}
				""".formatted(carType, EMAIL, start, days));
	}

	/** Takes startAt as raw JSON, so a test can send a number or a malformed string. */
	private MvcTestResult reserveStartingAt(String startAtJson) {
		return reserveWith("startAt", startAtJson);
	}

	/** Sends a valid request with one field replaced by raw JSON, or left out when that is null. */
	private MvcTestResult reserveWith(String field, String json) {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("carType", "\"SEDAN\"");
		fields.put("customerEmail", "\"" + EMAIL + "\"");
		fields.put("startAt", "\"" + daysFromNow(10) + "\"");
		fields.put("days", "1");
		if (json == null) {
			fields.remove(field);
		}
		else {
			fields.put(field, json);
		}
		return post(fields.entrySet().stream()
				.map(entry -> "\"%s\": %s".formatted(entry.getKey(), entry.getValue()))
				.collect(Collectors.joining(", ", "{", "}")));
	}

	private MvcTestResult post(String body) {
		return mvc.post().uri("/api/reservations")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body)
				.exchange();
	}

	/** Relative to the real clock, on a whole minute, so the start is always a bookable one. */
	private static Instant daysFromNow(int days) {
		return Instant.now().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofDays(days));
	}

	private static String read(MvcTestResult result, String path) throws UnsupportedEncodingException {
		return JsonPath.read(result.getResponse().getContentAsString(), path);
	}
}
