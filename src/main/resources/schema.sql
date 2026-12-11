CREATE TABLE car_type (
    code       VARCHAR(10) PRIMARY KEY,
    fleet_size INT         NOT NULL,
    CONSTRAINT car_type_code_known CHECK (code IN ('SEDAN', 'SUV', 'VAN')),
    CONSTRAINT car_type_fleet_size_not_negative CHECK (fleet_size >= 0)
);

CREATE TABLE reservation (
    id             UUID                     PRIMARY KEY,
    car_type_code  VARCHAR(10)              NOT NULL REFERENCES car_type (code),
    customer_email VARCHAR(254)             NOT NULL,
    start_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    end_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT reservation_ends_after_start CHECK (end_at > start_at)
);

CREATE INDEX reservation_overlap_idx ON reservation (car_type_code, start_at, end_at);
