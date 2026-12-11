package com.example.carrental.web;

import com.example.carrental.domain.InvalidReservationException;
import com.example.carrental.service.NoCarAvailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Renders errors as RFC 9457 problem details. The base class covers Spring's own exceptions, such as
 * an unreadable body, a failed validation or a {@code ResponseStatusException}.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(NoCarAvailableException.class)
	ProblemDetail noCarAvailable(NoCarAvailableException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
		problem.setTitle("No car available");
		return problem;
	}

	@ExceptionHandler(InvalidReservationException.class)
	ProblemDetail invalidReservation(InvalidReservationException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
		problem.setTitle("Invalid reservation request");
		return problem;
	}
}
