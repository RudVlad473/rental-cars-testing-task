package com.example.carrental.web.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.Socket;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.example.carrental.web.ApiClient;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReservationApiIntegrationTest {

	private static final String EMAIL = "jane@example.com";
	private static final String RESERVATIONS = "/api/reservations";

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private ApiClient api;

	@BeforeEach
	void connect() {
		api = new ApiClient(port);
	}

	@AfterEach
	void deleteReservations() {
		jdbc.update("DELETE FROM reservation");
	}

	@Nested
	class CreatingAndReadingBack {

		@Test
		void reservesACarAndReadsItBack() {
			// Arrange
			Instant start = daysFromNow(10);

			// Act
			HttpResponse<String> created = reserve("SEDAN", start, 3);

			// Assert
			assertThat(created.statusCode()).isEqualTo(201);
			String id = read(created, "$.id");
			String location = location(created);
			assertThat(location).isEqualTo(RESERVATIONS + "/" + id);
			assertThat(read(created, "$.carType")).isEqualTo("SEDAN");
			assertThat(read(created, "$.customerEmail")).isEqualTo(EMAIL);
			assertThat(Instant.parse(read(created, "$.startAt"))).isEqualTo(start);
			assertThat(Instant.parse(read(created, "$.endAt"))).isEqualTo(start.plus(Duration.ofHours(72)));
			assertThat(JsonPath.<Integer>read(created.body(), "$.days")).isEqualTo(3);

			// Act: read it back
			HttpResponse<String> fetched = api.get(location);

			// Assert: read it back
			assertThat(fetched.statusCode()).isEqualTo(200);
			assertThat(read(fetched, "$.id")).isEqualTo(id);
			assertThat(Instant.parse(read(fetched, "$.startAt"))).isEqualTo(start);
			assertThat(storedReservations()).isEqualTo(1);
		}
	}

	@Nested
	class FleetLimit {

		@Test
		void rejectsTheFourthSedanForTheSamePeriod() {
			// Arrange
			Instant start = daysFromNow(20);
			for (int sedan = 1; sedan <= 3; sedan++) {
				assertThat(reserve("SEDAN", start, 2).statusCode()).isEqualTo(201);
			}

			// Act
			HttpResponse<String> rejected = reserve("SEDAN", start, 2);

			// Assert
			assertNoCarAvailable(rejected);
			assertThat(rejected.body()).doesNotContain(EMAIL);
			assertThat(storedReservations()).isEqualTo(3);
		}

		@Test
		void rejectsASecondVanForTheSamePeriod() {
			// Arrange
			Instant start = daysFromNow(30);
			assertThat(reserve("VAN", start, 2).statusCode()).isEqualTo(201);

			// Act
			HttpResponse<String> rejected = reserve("VAN", start, 2);

			// Assert
			assertNoCarAvailable(rejected);
		}

		@Test
		void acceptsAPickupAtTheInstantTheCarIsReturned() {
			// Arrange
			Instant start = daysFromNow(40);
			assertThat(reserve("VAN", start, 1).statusCode()).isEqualTo(201);

			// Act
			HttpResponse<String> next = reserve("VAN", start.plus(Duration.ofDays(1)), 1);

			// Assert
			assertThat(next.statusCode()).isEqualTo(201);
		}

		@Test
		void judgesAvailabilityByPeakUseNotByTheNumberOfOverlappingReservations() {
			// Arrange
			Instant start = daysFromNow(50);
			assertThat(reserve("SUV", start, 1).statusCode()).isEqualTo(201);
			assertThat(reserve("SUV", start.plus(Duration.ofDays(2)), 1).statusCode()).isEqualTo(201);

			// Act
			// Overlaps both bookings above, but they never overlap each other: one of the two SUVs is free.
			HttpResponse<String> spanningBoth = reserve("SUV", start, 3);

			// Assert
			assertThat(spanningBoth.statusCode()).isEqualTo(201);

			// Act: once the fleet is full
			// Now both SUVs are taken on the first day.
			HttpResponse<String> onTheFirstDay = reserve("SUV", start, 1);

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
			HttpResponse<String> response = reserveStartingAt("\"" + withoutOffset + "\"");

			// Assert
			assertBadRequest(response);
		}

		@Test
		void rejectsAStartTimeGivenAsANumber() {
			// Act
			HttpResponse<String> response = reserveStartingAt(Long.toString(daysFromNow(10).getEpochSecond()));

			// Assert
			assertBadRequest(response);
		}

		@Test
		void rejectsAStartTimeGivenAsANumericString() {
			// Act
			HttpResponse<String> response = reserveStartingAt("\"" + daysFromNow(10).getEpochSecond() + "\"");

			// Assert
			assertBadRequest(response);
		}

		@Test
		void rejectsAStartTimeWithSeconds() {
			// Act
			HttpResponse<String> response = reserveStartingAt("\"" + daysFromNow(10).plusSeconds(30) + "\"");

			// Assert
			assertBadRequest(response);
			assertThat(read(response, "$.title")).isEqualTo("Invalid reservation request");
			assertThat(read(response, "$.detail")).contains("whole minute");
		}

		@Test
		void rejectsAStartTimeWithAFractionOfASecond() {
			// Act
			HttpResponse<String> response = reserveStartingAt("\"" + daysFromNow(10).plusMillis(500) + "\"");

			// Assert
			assertBadRequest(response);
		}

		@Test
		void storesAStartTimeWithAnOffsetAsTheSameInstantInUtc() {
			// Arrange
			Instant start = daysFromNow(10);

			// Act
			HttpResponse<String> created = reserveStartingAt("\"" + start.atOffset(ZoneOffset.ofHours(2)) + "\"");

			// Assert
			assertThat(created.statusCode()).isEqualTo(201);
			assertThat(read(created, "$.startAt")).isEqualTo(start.toString());

			// Act: read it back
			HttpResponse<String> fetched = api.get(location(created));

			// Assert: read it back
			assertThat(read(fetched, "$.startAt")).isEqualTo(start.toString());
		}

		@Test
		void acceptsAStartTimeWrittenWithoutSeconds() {
			// Arrange
			String toTheMinute = daysFromNow(10).toString().substring(0, 16) + "Z";

			// Act
			HttpResponse<String> response = reserveStartingAt("\"" + toTheMinute + "\"");

			// Assert
			assertThat(response.statusCode()).isEqualTo(201);
		}
	}

	@Nested
	class BookingWindow {

		@Test
		void rejectsAStartInThePast() {
			// Act
			HttpResponse<String> response = reserve("SEDAN", daysFromNow(-1), 1);

			// Assert
			assertBadRequest(response);
		}

		@Test
		void acceptsAStartAFewMinutesAgo() {
			// Arrange
			Instant twoMinutesAgo = daysFromNow(0).minus(Duration.ofMinutes(2));

			// Act
			HttpResponse<String> response = reserve("SEDAN", twoMinutesAgo, 1);

			// Assert
			assertThat(response.statusCode()).isEqualTo(201);
		}

		@Test
		void rejectsAStartMoreThanAYearAhead() {
			// Act
			HttpResponse<String> response = reserve("SEDAN", daysFromNow(400), 1);

			// Assert
			assertBadRequest(response);
		}
	}

	@Nested
	class RentalLength {

		@Test
		void acceptsARentalOfOneDay() {
			// Act
			HttpResponse<String> response = reserve("SEDAN", daysFromNow(10), 1);

			// Assert
			assertThat(response.statusCode()).isEqualTo(201);
		}

		@Test
		void acceptsARentalOf365Days() {
			// Arrange
			Instant start = daysFromNow(10);

			// Act
			HttpResponse<String> created = reserve("SEDAN", start, 365);

			// Assert
			assertThat(created.statusCode()).isEqualTo(201);
			assertThat(Instant.parse(read(created, "$.endAt"))).isEqualTo(start.plus(Duration.ofHours(8760)));
		}

		@Test
		void rejectsAFractionalNumberOfDays() {
			// Act
			HttpResponse<String> response = reserveWith("days", "1.5");

			// Assert
			assertBadRequest(response);
		}
	}

	@Nested
	class ValidationFailure {

		@Test
		void namesTheRejectedFieldUnderErrors() {
			// Act
			HttpResponse<String> response = reserveWith("days", "0");

			// Assert
			assertBadRequest(response);
			assertThat(read(response, "$.errors.days")).isNotBlank();
		}
	}

	@Nested
	class HostileRequests {

		@Test
		void booksNothingForAClientThatDoesNotAcceptJson() {
			// Arrange
			String van = """
					{"carType": "VAN", "customerEmail": "%s", "startAt": "%s", "days": 1}
					""".formatted(EMAIL, daysFromNow(10));

			// Act
			HttpResponse<String> response = api.post(RESERVATIONS, van, "text/html");

			// Assert
			assertThat(response.statusCode()).isEqualTo(406);
			assertThat(storedReservations()).isZero();
		}

		@ParameterizedTest
		@ValueSource(strings = {"", "evil.example:99999"})
		void buildsTheLocationWithoutTrustingTheHostHeader(String host) throws IOException {
			// Arrange
			String van = """
					{"carType": "VAN", "customerEmail": "%s", "startAt": "%s", "days": 1}
					""".formatted(EMAIL, daysFromNow(10));

			// Act
			String response = postWithHostHeader(host, van);

			// Assert
			assertThat(response).startsWith("HTTP/1.1 201");
			assertThat(response).contains("\r\nLocation: " + RESERVATIONS + "/");
		}

		@Test
		void refusesAnOversizedBody() {
			// Act
			HttpResponse<String> response = reserveWith("customerEmail", "\"" + "a".repeat(100_000) + "@example.com\"");

			// Assert
			assertThat(response.statusCode()).isEqualTo(413);
			assertProblemDetails(response);
		}

		/** Written to a socket, because HTTP clients do not let a caller choose the Host header. */
		private String postWithHostHeader(String host, String body) throws IOException {
			byte[] content = body.getBytes(StandardCharsets.UTF_8);
			String head = "POST %s HTTP/1.1\r\nHost: %s\r\nContent-Type: application/json\r\nContent-Length: %d\r\nConnection: close\r\n\r\n"
					.formatted(RESERVATIONS, host, content.length);
			try (Socket socket = new Socket("localhost", port)) {
				socket.getOutputStream().write(head.getBytes(StandardCharsets.UTF_8));
				socket.getOutputStream().write(content);
				return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			}
		}
	}

	@Nested
	class LookingUp {

		@Test
		void answersAnUnknownReservationIdWithProblemDetails() {
			// Act
			HttpResponse<String> response = api.get(RESERVATIONS + "/" + UUID.randomUUID());

			// Assert
			assertThat(response.statusCode()).isEqualTo(404);
			assertProblemDetails(response);
		}
	}

	private static void assertBadRequest(HttpResponse<String> response) {
		assertThat(response.statusCode()).isEqualTo(400);
		assertProblemDetails(response);
	}

	private static void assertNoCarAvailable(HttpResponse<String> response) {
		assertThat(response.statusCode()).isEqualTo(409);
		assertProblemDetails(response);
		assertThat(JsonPath.<Integer>read(response.body(), "$.status")).isEqualTo(409);
		assertThat(read(response, "$.title")).isEqualTo("No car available");
	}

	private static void assertProblemDetails(HttpResponse<String> response) {
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
	}

	private HttpResponse<String> reserve(String carType, Instant start, int days) {
		return api.post(RESERVATIONS, """
				{"carType": "%s", "customerEmail": "%s", "startAt": "%s", "days": %d}
				""".formatted(carType, EMAIL, start, days));
	}

	/** Takes startAt as raw JSON, so a test can send a number or a malformed string. */
	private HttpResponse<String> reserveStartingAt(String startAtJson) {
		return reserveWith("startAt", startAtJson);
	}

	/** Sends a valid request with one field replaced by raw JSON. */
	private HttpResponse<String> reserveWith(String field, String json) {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("carType", "\"SEDAN\"");
		fields.put("customerEmail", "\"" + EMAIL + "\"");
		fields.put("startAt", "\"" + daysFromNow(10) + "\"");
		fields.put("days", "1");
		fields.put(field, json);
		return api.post(RESERVATIONS, fields.entrySet().stream()
				.map(entry -> "\"%s\": %s".formatted(entry.getKey(), entry.getValue()))
				.collect(Collectors.joining(", ", "{", "}")));
	}

	private Integer storedReservations() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM reservation", Integer.class);
	}

	/** Relative to the real clock, on a whole minute, so the start is always a bookable one. */
	private static Instant daysFromNow(int days) {
		return Instant.now().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofDays(days));
	}

	private static String location(HttpResponse<String> response) {
		return response.headers().firstValue("Location").orElseThrow();
	}

	private static String read(HttpResponse<String> response, String path) {
		return JsonPath.read(response.body(), path);
	}
}
