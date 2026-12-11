package com.example.carrental.domain.reservation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Decides availability from the bookings of one car type and the number of cars the fleet holds in it.
 *
 * <p>Availability is the peak number of simultaneous bookings, not the number of bookings that
 * touch the requested period: two bookings that never overlap each other can share one car.
 */
public final class FleetAvailabilityPolicy {

	private final int fleetSize;
	private final List<RentalPeriodModel> booked;

	public FleetAvailabilityPolicy(int fleetSize, Collection<RentalPeriodModel> booked) {
		if (fleetSize < 0) {
			throw new IllegalArgumentException("Fleet size must not be negative: " + fleetSize);
		}
		this.fleetSize = fleetSize;
		this.booked = List.copyOf(booked);
	}

	public int peakOccupancy(RentalPeriodModel window) {
		List<Change> changes = new ArrayList<>();
		for (RentalPeriodModel period : booked) {
			if (period.overlaps(window)) {
				changes.add(new Change(later(period.start(), window.start()), +1));
				changes.add(new Change(earlier(period.end(), window.end()), -1));
			}
		}
		// At the same instant a return (-1) sorts before a pickup (+1), because periods are half-open.
		changes.sort(Comparator.comparing(Change::at).thenComparingInt(Change::cars));

		int inUse = 0;
		int peak = 0;
		for (Change change : changes) {
			inUse += change.cars();
			peak = Math.max(peak, inUse);
		}
		return peak;
	}

	public boolean hasFreeCarFor(RentalPeriodModel requested) {
		return peakOccupancy(requested) < fleetSize;
	}

	private static Instant later(Instant a, Instant b) {
		return a.isAfter(b) ? a : b;
	}

	private static Instant earlier(Instant a, Instant b) {
		return a.isBefore(b) ? a : b;
	}

	private record Change(Instant at, int cars) {
	}
}
