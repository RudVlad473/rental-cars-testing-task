# Car Rental

A simulated car rental system: reserve a sedan, SUV or van from a chosen date and time for a number of days, from a limited fleet that is never overbooked.

Built for a technical assessment (its requirements are [listed below](#the-assessment-requirement-by-requirement)) with Java 21, Spring Boot 4.2 and an in-memory H2 database.

## Quick start

With Docker:

```bash
docker build -t car-rental .
docker run --rm -p 8080:8080 car-rental
```

Or with a local JDK 21:

```bash
./mvnw spring-boot:run     # start on port 8080
./mvnw verify              # run the tests
```

Reserve a van (`startAt` must be in the future, at most a year ahead):

```bash
curl -i http://localhost:8080/api/reservations \
  -H 'Content-Type: application/json' \
  -d '{"carType":"VAN","customerEmail":"jane@example.com","startAt":"'"$(date -u -d '+7 days' +%Y-%m-%dT10:00:00Z)"'","days":3}'
```

(`date -d` is GNU; on macOS use `date -u -v+7d +%Y-%m-%dT10:00:00Z`.)

```text
HTTP/1.1 201
Location: /api/reservations/28ecc3fc-e1bf-40d1-a726-efb2a54b9f87

{"id":"28ecc3fc-e1bf-40d1-a726-efb2a54b9f87","carType":"VAN","customerEmail":"jane@example.com",
 "startAt":"2026-12-18T10:00:00Z","endAt":"2026-12-21T10:00:00Z","days":3}
```

The fleet has one van, so running the same command again answers:

```text
HTTP/1.1 409

{"title":"No car available","status":409,
 "detail":"No VAN is available from 2026-12-18T10:00:00Z to 2026-12-21T10:00:00Z"}
```

## The assessment, requirement by requirement

| Requirement | How it is met | Proven by |
|---|---|---|
| Reserve a car of a given type at a desired date and time for a given number of days | `POST /api/reservations` → [`ReservationService`](src/main/java/com/example/carrental/service/reservation/ReservationService.java), with the period modelled as [`RentalPeriodModel`](src/main/java/com/example/carrental/domain/reservation/RentalPeriodModel.java) | [`ReservationServiceTest`](src/test/java/com/example/carrental/service/reservation/ReservationServiceTest.java), [`RentalPeriodModelTest`](src/test/java/com/example/carrental/domain/reservation/RentalPeriodModelTest.java) |
| Three types of cars: Sedan, SUV, van | [`CarTypeEnum`](src/main/java/com/example/carrental/domain/cartype/CarTypeEnum.java), enforced again by a database constraint | [`ReservationApiIntegrationTest`](src/test/java/com/example/carrental/web/reservation/ReservationApiIntegrationTest.java), [`CreateReservationRequestTest`](src/test/java/com/example/carrental/web/reservation/CreateReservationRequestTest.java) |
| The number of cars of each type is limited | Fleet of 3 sedans, 2 SUVs, 1 van ([`data.sql`](src/main/resources/data.sql)); [`FleetAvailabilityPolicy`](src/main/java/com/example/carrental/domain/reservation/FleetAvailabilityPolicy.java) decides availability | [`FleetAvailabilityPolicyTest`](src/test/java/com/example/carrental/domain/reservation/FleetAvailabilityPolicyTest.java), [`ReservationConcurrencyTest`](src/test/java/com/example/carrental/service/reservation/ReservationConcurrencyTest.java) |
| Unit tests prove the system satisfies the requirements | Unit tests for the domain and the request's field rules; service, API and concurrency tests against the running application. [Nothing is mocked](#testing) | `./mvnw verify` |
| Object-oriented principles | Booking rules live in small domain objects with no framework dependency; web, service and persistence layers sit around them | [`domain/`](src/main/java/com/example/carrental/domain) |
| Note known limitations and tradeoffs | [Below](#tradeoffs) | |

## Where the effort went

### 1. Availability is a peak, not a count

The obvious check, "count the reservations that overlap the request and compare with the fleet size", rejects bookings it should accept. With 2 SUVs:

```text
booking A    |==|
booking B              |==|
request      |=============|
```

Two bookings overlap the request, but never each other, so one SUV is free the whole time. `FleetAvailabilityPolicy` sweeps the start and end times in order and takes the **highest number of cars in use at any one moment**. Periods are half-open, so a car returned at 10:00 can be picked up at 10:00.

### 2. Two people cannot get the last car

Checking and then saving is a race: two requests can both see the last van as free. The service locks the car type's row (`SELECT ... FOR UPDATE`) **before** reading any reservation, in a `READ_COMMITTED` transaction, so requests for the same type queue up while other types proceed.

`ReservationConcurrencyTest` fires 8 simultaneous requests at the one van and requires exactly one success. With the lock removed, the test fails with several customers holding the same van.

## API

| Request | Success | Errors |
|---|---|---|
| `POST /api/reservations` | `201` with a `Location` header | `400` invalid input, `406` client does not accept JSON, `409` no car available, `413` body too large |
| `GET /api/reservations/{id}` | `200` | `404` unknown id |

| Field | Rule |
|---|---|
| `carType` | `SEDAN`, `SUV` or `VAN` |
| `customerEmail` | A valid email, up to 254 characters, no control or invisible characters |
| `startAt` | ISO-8601 with `Z` or an offset, whole minutes, from 5 minutes ago to 365 days ahead |
| `days` | Whole number from 1 to 365; a day is exactly 24 hours |

Errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details.

## Design

Packages are split by layer first, then by feature inside each layer:

```text
com.example.carrental
  web              HTTP, request validation, error mapping
    reservation
  service          the reservation use case and its transaction
    reservation
  domain           booking rules; plain Java
    cartype
    reservation
  persistence      JPA entities and repositories
    cartype
    reservation
```

`reservation` builds on `cartype`, never the other way round. The error handler sits directly in `web` because it applies to every controller.

Two tables, `car_type` and `reservation`. The [data model](docs/data-model.md) has the diagram, the invariants, and the alternatives that were rejected.

## Testing

**Nothing is mocked.** Domain rules are plain objects and are tested directly. Everything else runs against the real application: real repositories on H2, a real server answering real HTTP, and the system clock. Mockito is excluded from the build, so a mock does not compile.

The price is that service and API tests start the application, and cannot freeze time: the exact edges of the booking window are pinned in the domain test, where the current time is just an argument.

## Red-team testing

After the app was finished and its tests passed, an AI agent was given one job: break it. It attacked a running container with malformed and hostile requests, thousands of bookings and bursts of concurrent ones.

**It could not overbook.** 1,500 bookings built around interval edge cases matched its own independent availability calculation, and rounds of 300 simultaneous requests never exceeded the fleet.

**It did find six holes**, all fixed. Each fix has a test that failed before it:

| Attack | What happened | Fix | Test |
|---|---|---|---|
| Ask for the answer as HTML (`Accept: text/html`) | The car was booked, then the client got a `406` | The endpoint declares it returns JSON, so the request is refused before booking | [`ReservationApiIntegrationTest`](src/test/java/com/example/carrental/web/reservation/ReservationApiIntegrationTest.java) |
| Send an empty `Host` header | The car was booked, then the client got a `500` and never learned the id | `Location` is a relative path and no longer built from the header | same |
| Send a made-up `Host` header | It was echoed back in `Location`, pointing the client anywhere | same fix | same |
| Send a 50 MB body | `OutOfMemoryError` | Limits on body and string size; the answer is `413` | same |
| Put invisible or text-reversing Unicode in the email | Accepted and stored | Those characters are rejected | [`CreateReservationRequestTest`](src/test/java/com/example/carrental/web/reservation/CreateReservationRequestTest.java) |
| Open `/error` directly | A `500` reporting status `999` | Replaced the default error page; it answers `404` | [`FallbackErrorControllerTest`](src/test/java/com/example/carrental/web/FallbackErrorControllerTest.java) |

Left as they are, being harmless: `"days": "3"` is accepted as a number, `" VAN "` is accepted with its spaces, and a `TRACE` request is answered with an ordinary `405`.

## Tradeoffs

Deliberate choices:

| Choice | Gain | Cost |
|---|---|---|
| A reservation holds a car *type*, not a specific vehicle | Never rejects a request just because of how earlier bookings were assigned to cars | Vehicles have to be assigned at pickup, which is not implemented |
| Pessimistic lock per car type | Simple and clearly correct | Reservations of one type are processed one at a time; a request waiting over 10 seconds fails with a 500 |
| All times in UTC, a day is 24 hours | No time zone or daylight-saving ambiguity | Across a clock change, the local return time shifts by an hour |
| H2 in memory | Runs with no setup | Data is lost on restart; single instance only |

Known limitations:

- A retried request creates a second reservation; there is no idempotency key.
- Late returns are not modelled.
- A car cannot be taken out of service for a period.
- No authentication or per-customer limit: anyone can reserve the whole fleet, and anyone with a reservation id can read it.
- No cancellation.
- When the request body cannot be parsed (an unknown car type, a time without an offset), the `400` does not say which field was wrong.

## Beyond the brief

The assessment asks for the system and its tests. The REST API, database, input rules, customer email and Dockerfile are additions to make it something you can run and poke at; the core of the exercise is [`domain/`](src/main/java/com/example/carrental/domain) and [`ReservationService`](src/main/java/com/example/carrental/service/reservation/ReservationService.java).
