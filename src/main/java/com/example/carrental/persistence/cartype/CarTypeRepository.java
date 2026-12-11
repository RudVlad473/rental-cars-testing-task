package com.example.carrental.persistence.cartype;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CarTypeRepository extends JpaRepository<CarTypeEntity, String> {

	/**
	 * Takes a write lock on the car type's row (SELECT ... FOR UPDATE), which blocks other bookings of
	 * that car type until the transaction ends.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from CarTypeEntity c where c.code = :code")
	Optional<CarTypeEntity> findByCodeWithLock(@Param("code") String code);
}
