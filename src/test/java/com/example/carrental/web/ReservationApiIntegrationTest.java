package com.example.carrental.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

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

	private MvcTestResult reserve(String carType, Instant start, int days) {
		return mvc.post().uri("/api/reservations")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"carType": "%s", "customerEmail": "%s", "startAt": "%s", "days": %d}
						""".formatted(carType, EMAIL, start, days))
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
