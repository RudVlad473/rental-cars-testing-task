package com.example.carrental.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
class FallbackErrorControllerTest {

	@Autowired
	private MockMvcTester mvc;

	@Test
	void answersADirectVisitWithNotFound() {
		// Act
		MvcTestResult result = mvc.get().uri("/error").exchange();

		// Assert
		assertThat(result)
				.hasStatus(HttpStatus.NOT_FOUND)
				.hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void keepsTheStatusOfAFailureTheServerForwards() {
		// Act
		MvcTestResult result = mvc.get().uri("/error")
				.requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500)
				.exchange();

		// Assert
		assertThat(result)
				.hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
				.hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
	}
}
