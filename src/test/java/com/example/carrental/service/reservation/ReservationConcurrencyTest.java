package com.example.carrental.service.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.example.carrental.domain.cartype.CarTypeEnum;
import com.example.carrental.domain.reservation.NoCarAvailableException;
import com.example.carrental.domain.reservation.ReservationModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Races requests for the only van. Not {@code @Transactional}: each request must commit its own
 * transaction for the others to see it.
 */
@SpringBootTest
class ReservationConcurrencyTest {

	/** Below Hikari's default pool of 10, so every request holds a connection at the same time. */
	private static final int REQUESTS = 8;

	@Autowired
	private ReservationService reservationService;

	@Autowired
	private JdbcTemplate jdbc;

	@AfterEach
	void deleteReservations() {
		jdbc.update("DELETE FROM reservation");
	}

	@RepeatedTest(5)
	void givesTheLastVanToExactlyOneOfManySimultaneousRequests() throws Exception {
		// Arrange
		Instant start = Instant.now().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofDays(20));
		CountDownLatch ready = new CountDownLatch(REQUESTS);
		CountDownLatch go = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);
		int booked = 0;
		int refused = 0;
		try {
			List<Future<ReservationModel>> requests = new ArrayList<>();
			for (int i = 0; i < REQUESTS; i++) {
				String email = "racer" + i + "@example.com";
				requests.add(pool.submit(() -> {
					ready.countDown();
					go.await();
					return reservationService.reserve(CarTypeEnum.VAN, email, start, 2);
				}));
			}
			assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();

			// Act
			go.countDown();
			for (Future<ReservationModel> request : requests) {
				try {
					request.get(30, TimeUnit.SECONDS);
					booked++;
				}
				catch (ExecutionException e) {
					if (!(e.getCause() instanceof NoCarAvailableException)) {
						throw e;
					}
					refused++;
				}
			}
		}
		finally {
			pool.shutdownNow();
		}

		// Assert
		assertThat(booked).as("successful reservations").isEqualTo(1);
		assertThat(refused).as("refused reservations").isEqualTo(REQUESTS - 1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reservation WHERE car_type_code = 'VAN'", Integer.class))
				.isEqualTo(1);
	}
}
