package com.example.carrental.persistence;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CarTypeRepository extends JpaRepository<CarTypeEntity, String> {

	/** {@code SELECT ... FOR UPDATE}: other reservations of this type wait until the transaction ends. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from CarTypeEntity c where c.code = :code")
	Optional<CarTypeEntity> findByCodeForUpdate(@Param("code") String code);
}
