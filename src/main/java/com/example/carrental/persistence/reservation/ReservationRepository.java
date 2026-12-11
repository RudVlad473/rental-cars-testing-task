package com.example.carrental.persistence.reservation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.carrental.domain.cartype.CarTypeEnum;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<ReservationEntity, UUID> {

	/** Reservations of the type that share at least one instant with [start, end). */
	@Query("select r from ReservationEntity r where r.carType = :carType and r.startAt < :end and r.endAt > :start")
	List<ReservationEntity> findOverlapping(@Param("carType") CarTypeEnum carType, @Param("start") Instant start,
			@Param("end") Instant end);
}
