package com.example.carrental.domain.reservation;

/** A requested reservation breaks a booking rule; the message is meant for the client. */
public class InvalidReservationException extends RuntimeException {

	public InvalidReservationException(String message) {
		super(message);
	}
}
