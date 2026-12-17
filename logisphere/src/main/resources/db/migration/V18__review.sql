-- Module review : un avis vérifié par réservation livrée.
CREATE TABLE review.review (
    id                UUID        PRIMARY KEY,
    booking_id        UUID        NOT NULL REFERENCES booking.booking (id),
    customer_id       UUID        NOT NULL REFERENCES customer.customer (id),
    carrier_id        UUID        NOT NULL REFERENCES carrier.carrier (id),
    rating            INTEGER     NOT NULL,
    comment           TEXT,
    carrier_reply     TEXT,
    moderation_status VARCHAR(15) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_review_booking UNIQUE (booking_id),
    CONSTRAINT ck_review_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_review_moderation CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED'))
);
CREATE INDEX ix_review_carrier ON review.review (carrier_id, moderation_status);
