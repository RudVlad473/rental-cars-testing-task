package com.example.carrental.service;

import com.example.carrental.domain.CarType;
import com.example.carrental.domain.RentalPeriod;

public class NoCarAvailableException extends RuntimeException {

	public NoCarAvailableException(CarType carType, RentalPeriod period) {
		super("No " + carType + " is available from " + period.start() + " to " + period.end());
	}
}
