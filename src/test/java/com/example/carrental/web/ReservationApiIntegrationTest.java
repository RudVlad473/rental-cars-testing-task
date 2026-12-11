package com.example.carrental.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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

	/** Takes {@code startAt} as raw JSON, so a test can send a number or a malformed string. */
	private MvcTestResult reserveStartingAt(String startAtJson) {
		return post("""
				{"carType": "SEDAN", "customerEmail": "%s", "startAt": %s, "days": 1}
				""".formatted(EMAIL, startAtJson));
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
