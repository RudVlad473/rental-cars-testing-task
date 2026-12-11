package com.example.carrental.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FallbackErrorControllerTest {

	@Value("${local.server.port}")
	private int port;

	private ApiClient api;

	@BeforeEach
	void connect() {
		api = new ApiClient(port);
	}

	@Test
	void answersADirectVisitWithNotFound() {
		// Act
		HttpResponse<String> response = api.get("/error");

		// Assert
		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
	}

	/** The server itself refuses TRACE and forwards the failure here. */
	@Test
	void keepsTheStatusOfAFailureTheServerForwards() {
		// Act
		HttpResponse<String> response = api.trace("/api/reservations");

		// Assert
		assertThat(response.statusCode()).isEqualTo(405);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
	}
}
