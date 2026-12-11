package com.example.carrental.domain.reservation;

import com.example.carrental.domain.cartype.CarTypeEnum;

public class NoCarAvailableException extends RuntimeException {

	public NoCarAvailableException(CarTypeEnum carType, RentalPeriodModel period) {
		super("No " + carType + " is available from " + period.start() + " to " + period.end());
	}
}
