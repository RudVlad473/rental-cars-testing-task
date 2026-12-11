package com.example.carrental.web;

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

	@Test
	void reservesACarAndReadsItBack() throws Exception {
		Instant start = daysFromNow(10);

		MvcTestResult created = reserve("SEDAN", start, 3);

		assertThat(created).hasStatus(HttpStatus.CREATED);
		String id = read(created, "$.id");
		String location = created.getResponse().getHeader(HttpHeaders.LOCATION);
		assertThat(location).startsWith("http://").endsWith("/api/reservations/" + id);
		assertThat(created).bodyJson().extractingPath("$.carType").isEqualTo("SEDAN");
		assertThat(created).bodyJson().extractingPath("$.customerEmail").isEqualTo(EMAIL);
		assertThat(Instant.parse(read(created, "$.startAt"))).isEqualTo(start);
		assertThat(Instant.parse(read(created, "$.endAt"))).isEqualTo(start.plus(Duration.ofHours(72)));
		assertThat(created).bodyJson().extractingPath("$.days").isEqualTo(3);

		MvcTestResult fetched = mvc.get().uri(URI.create(location)).exchange();

		assertThat(fetched).hasStatusOk().bodyJson().extractingPath("$.id").isEqualTo(id);
		assertThat(Instant.parse(read(fetched, "$.startAt"))).isEqualTo(start);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reservation", Integer.class)).isEqualTo(1);
	}

	@Test
	void rejectsTheFourthSedanForTheSamePeriod() {
		Instant start = daysFromNow(20);
		for (int sedan = 1; sedan <= 3; sedan++) {
			assertThat(reserve("SEDAN", start, 2)).hasStatus(HttpStatus.CREATED);
		}

		MvcTestResult rejected = reserve("SEDAN", start, 2);

		assertNoCarAvailable(rejected);
		assertThat(rejected).bodyText().doesNotContain(EMAIL);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reservation", Integer.class)).isEqualTo(3);
	}

	@Test
	void rejectsASecondVanForTheSamePeriod() {
		Instant start = daysFromNow(30);
		assertThat(reserve("VAN", start, 2)).hasStatus(HttpStatus.CREATED);

		assertNoCarAvailable(reserve("VAN", start, 2));
	}

	@Test
	void acceptsAPickupAtTheInstantTheCarIsReturned() {
		Instant start = daysFromNow(40);

		assertThat(reserve("VAN", start, 1)).hasStatus(HttpStatus.CREATED);
		assertThat(reserve("VAN", start.plus(Duration.ofDays(1)), 1)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void judgesAvailabilityByPeakUseNotByTheNumberOfOverlappingReservations() {
		Instant start = daysFromNow(50);
		assertThat(reserve("SUV", start, 1)).hasStatus(HttpStatus.CREATED);
		assertThat(reserve("SUV", start.plus(Duration.ofDays(2)), 1)).hasStatus(HttpStatus.CREATED);

		// Overlaps both bookings above, but they never overlap each other: one of the two SUVs is free.
		assertThat(reserve("SUV", start, 3)).hasStatus(HttpStatus.CREATED);

		// Now both SUVs are taken on the first day.
		assertNoCarAvailable(reserve("SUV", start, 1));
	}

	@Test
	void answersAnUnknownReservationIdWithProblemDetails() {
		MvcTestResult result = mvc.get().uri("/api/reservations/{id}", UUID.randomUUID()).exchange();

		assertThat(result)
				.hasStatus(HttpStatus.NOT_FOUND)
				.hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void rejectsAStartTimeWithoutAnOffset() {
		String withoutOffset = daysFromNow(10).toString().substring(0, 16);

		assertBadRequest(reserveStartingAt("\"" + withoutOffset + "\""));
	}

	@Test
	void rejectsAStartTimeGivenAsANumber() {
		assertBadRequest(reserveStartingAt(Long.toString(daysFromNow(10).getEpochSecond())));
	}

	@Test
	void rejectsAStartTimeGivenAsANumericString() {
		assertBadRequest(reserveStartingAt("\"" + daysFromNow(10).getEpochSecond() + "\""));
	}

	@Test
	void rejectsAStartTimeWithSeconds() {
		MvcTestResult result = reserveStartingAt("\"" + daysFromNow(10).plusSeconds(30) + "\"");

		assertBadRequest(result);
		assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Invalid reservation request");
		assertThat(result).bodyJson().extractingPath("$.detail").asString().contains("whole minute");
	}

	@Test
	void rejectsAStartTimeWithAFractionOfASecond() {
		assertBadRequest(reserveStartingAt("\"" + daysFromNow(10).plusMillis(500) + "\""));
	}

	@Test
	void storesAStartTimeWithAnOffsetAsTheSameInstantInUtc() throws Exception {
		Instant start = daysFromNow(10);

		MvcTestResult created = reserveStartingAt("\"" + start.atOffset(ZoneOffset.ofHours(2)) + "\"");

		assertThat(created).hasStatus(HttpStatus.CREATED);
		assertThat(read(created, "$.startAt")).isEqualTo(start.toString());
		String location = created.getResponse().getHeader(HttpHeaders.LOCATION);
		MvcTestResult fetched = mvc.get().uri(URI.create(location)).exchange();
		assertThat(read(fetched, "$.startAt")).isEqualTo(start.toString());
	}

	@Test
	void acceptsAStartTimeWrittenWithoutSeconds() {
		String toTheMinute = daysFromNow(10).toString().substring(0, 16) + "Z";

		assertThat(reserveStartingAt("\"" + toTheMinute + "\"")).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void rejectsAStartInThePast() {
		assertBadRequest(reserve("SEDAN", daysFromNow(-1), 1));
	}

	@Test
	void acceptsAStartAFewMinutesAgo() {
		Instant twoMinutesAgo = daysFromNow(0).minus(Duration.ofMinutes(2));

		assertThat(reserve("SEDAN", twoMinutesAgo, 1)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void rejectsAStartMoreThanAYearAhead() {
		assertBadRequest(reserve("SEDAN", daysFromNow(400), 1));
	}

	@Test
	void acceptsARentalOfOneDay() {
		assertThat(reserve("SEDAN", daysFromNow(10), 1)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void acceptsARentalOf365Days() throws Exception {
		Instant start = daysFromNow(10);

		MvcTestResult created = reserve("SEDAN", start, 365);

		assertThat(created).hasStatus(HttpStatus.CREATED);
		assertThat(Instant.parse(read(created, "$.endAt"))).isEqualTo(start.plus(Duration.ofHours(8760)));
	}

	@Test
	void acceptsAnEmailAsLongAsTheColumn() {
		String longestEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
		assertThat(longestEmail).hasSize(254);

		assertThat(reserveWith("customerEmail", "\"" + longestEmail + "\"")).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void rejectsAFractionalNumberOfDays() {
		assertBadRequest(reserveWith("days", "1.5"));
	}

	/** Jackson would otherwise read a number as the position of an enum constant: 2 books a van. */
	@ParameterizedTest
	@ValueSource(strings = {"2", "\"2\""})
	void rejectsACarTypeGivenAsANumber(String carTypeJson) {
		assertBadRequest(reserveWith("carType", carTypeJson));
	}

	@ParameterizedTest(name = "{0} = {1}")
	@MethodSource("badFields")
	void rejectsABadFieldAndNamesIt(String field, String json) {
		MvcTestResult result = reserveWith(field, json);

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
