package com.example.carrental.web.reservation;

import java.net.URI;
import java.util.UUID;

import com.example.carrental.domain.reservation.ReservationModel;
import com.example.carrental.service.reservation.ReservationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

	private final ReservationService reservationService;

	public ReservationController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	// produces: a client that cannot read the answer is refused before a car is booked, not after.
	@PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<ReservationResponse> create(@Valid @RequestBody CreateReservationRequest request) {
		ReservationModel reservation = reservationService.reserve(
				request.carType(), request.customerEmail(), request.startAt(), request.days());
		// Relative, because the Host header is whatever the client chose to send.
		URI location = URI.create("/api/reservations/" + reservation.id());
		return ResponseEntity.created(location).body(ReservationResponse.from(reservation));
	}

	@GetMapping("/{id}")
	ReservationResponse get(@PathVariable UUID id) {
		return reservationService.find(id)
				.map(ReservationResponse::from)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No reservation " + id));
	}
}
