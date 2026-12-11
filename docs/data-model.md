# Car Rental: data model

Source of requirements: [`requirements/Technical_Assessment.pdf`](requirements/Technical_Assessment.pdf).

| # | Requirement in the assessment |
|---|---|
| R1 | Reserve a car of a given type at a desired date and time for a given number of days |
| R2 | There are 3 types of cars: Sedan, SUV, van |
| R3 | The number of cars of each type is limited |
| R4 | Unit tests prove the system satisfies the requirements |

## Entities

| Entity | Definition | Why it is its own table |
|---|---|---|
| `car_type` | A category of car that can be reserved, with the number of cars the fleet holds in it | Answers "how many cars of this type exist?" (R2, R3). It is also the row locked while a reservation is made |
| `reservation` | A customer's claim on one car of a type for a period of time | Answers "how many cars of this type are taken during a period?" (R1) |

`tables: 6 -> 2`

- `car` (one row per physical vehicle) cut: the assessment reserves a *type*, and nothing asks which vehicle. Availability needs only the count.
- `customer` merged into `reservation` as `customer_email`: the email says who reserved, and no customer attribute or lifecycle exists beyond it.
- `location` cut: no requirement mentions branches.
- `rental_period` merged into `reservation` as two columns: it is 1:1 and has no identity. In code it is a value object.

## Relationships

- Each reservation is for exactly one car type.
- Each car type may have zero or more reservations.

## Diagram

```mermaid
erDiagram
    CAR_TYPE ||--o{ RESERVATION : "is reserved by"

    CAR_TYPE {
        varchar code PK "SEDAN, SUV or VAN"
        int fleet_size "NOT NULL, CHECK >= 0"
    }

    RESERVATION {
        uuid id PK
        varchar car_type_code FK "NOT NULL"
        varchar customer_email "NOT NULL"
        timestamptz start_at "NOT NULL, inclusive, UTC"
        timestamptz end_at "NOT NULL, exclusive, UTC, CHECK > start_at"
    }
```

Index: `reservation (car_type_code, start_at, end_at)`, for the overlap query.

## Invariants

| # | Invariant | Enforced by |
|---|---|---|
| I1 | At every instant, the reservations of a type that cover it number at most that type's `fleet_size` | Application: in one `READ COMMITTED` transaction, lock the `car_type` row (`SELECT ... FOR UPDATE`) **before** reading any reservation, then check and insert |
| I2 | A reservation lasts a whole number of days, from 1 to 365 | Application: `end_at = start_at + days * 24h` |
| I3 | `end_at > start_at` | `CHECK` |
| I4 | `fleet_size >= 0` | `CHECK` |
| I5 | `code` is one of the three types | `CHECK` in the database, enum in code |
| I6 | A reservation starts no earlier than 5 minutes before, and no later than 365 days after, the time it is made. The 5 minutes let a "right now" request survive the trip to the server | Application, against an injected `java.time.Clock` |
| I7 | A reservation has a well-formed customer email | `NOT NULL` in the database; format validated by the application, which also rejects control and invisible characters |
| I8 | A start time has whole minutes (no seconds or fractions), so one rental's end can meet the next one's start exactly | Application |

I1 spans several rows, so no plain column constraint can express it. The isolation level matters: under `SERIALIZABLE`, H2 lets a transaction that waited for the lock keep reading its old snapshot, miss the booking just committed, and overbook.

## Representation: reservations are intervals

A reservation is the half-open interval `[start_at, end_at)`. A car returned at 10:00 can be picked up again at 10:00.

Operations, by frequency: (1) check availability and create a reservation, (2) read a reservation, (3) read the fleet size.

**Availability is the peak number of simultaneous reservations, not the number of overlapping rows.** With 2 sedans:

```text
existing A   |==|
existing B             |==|
request      |=============|
```

Two rows overlap the request, but they never overlap each other, so at most one sedan is busy at any moment and the request must be accepted. Counting rows would wrongly reject it.

The check:

1. Load reservations of the type with `start_at < requestEnd AND end_at > requestStart`.
2. Sweep their start and end points in time order, processing an end before a start at the same instant, and record the highest number active within the requested period.
3. Accept if `peak < fleet_size`.

Any set of intervals whose peak is at most N can be assigned to N cars (interval graph colouring), so accepting on the peak never promises a car that cannot be handed out, provided cars are assigned at pickup and not at booking.

Cost: `O(k log k)` for `k` overlapping reservations. Trade-off accepted: no reservation knows which vehicle it gets.

## Patterns

Applied:

- **Thing vs Type** (Hay), type side only: the reservation targets the type.
- **Aggregate as consistency boundary** (Evans): a car type and its reservations change under one lock.

Considered and rejected:

- **Thing vs Type with instances** (`car` table, reservation assigned to a car at booking): availability becomes a simpler query, but assigning at booking time can fragment the calendar and reject a request that a different assignment would fit.
- **Stored availability counter**: availability depends on the period, so one number cannot hold it.
- **Party and Role**: the only party fact is an email, with one role. A `customer` table would be added once a customer has anything else to remember.
- **Classification table users can extend**: the three types are fixed by R2. `car_type` is a table because it carries `fleet_size`.

## Assumptions

- All times are UTC instants. Clients send an offset or `Z`; a time without one is rejected.
- A rental of N days lasts exactly N × 24 hours. Across a daylight-saving change the local return time therefore differs from the pickup time by an hour.
- One location.
- No turnaround time between a return and the next pickup.
- A customer may hold any number of reservations, including overlapping ones.

## Known limitations

- **Retried requests are not deduplicated.** A client that resends after a timeout gets a second reservation, which cannot be told apart from wanting two cars.
- **Late returns are not modelled.** Every car is assumed back at `end_at`.
- **Cars cannot be taken out of service for a period.** `fleet_size` is a single number.
- **No per-customer limit.** One email can reserve the whole fleet.

## Decisions

Settled with the project owner on 2026-12-11:

1. A reservation is not assigned a specific vehicle.
2. A reservation records the customer's email.
3. No cancellation. Adding it later means a `cancelled_at` column excluded from the overlap query.
