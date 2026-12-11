package com.example.carrental.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.carrental.domain.CarType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<ReservationEntity, UUID> {

	/** Reservations of the type that share at least one instant with {@code [start, end)}. */
	@Query("select r from ReservationEntity r where r.carType = :carType and r.startAt < :end and r.endAt > :start")
	List<ReservationEntity> findOverlapping(@Param("carType") CarType carType, @Param("start") Instant start,
			@Param("end") Instant end);
}
