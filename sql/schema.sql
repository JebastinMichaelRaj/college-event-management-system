-- College Event Management System - MySQL 8 schema
-- Optional: the application creates/updates these tables itself (spring.jpa.hibernate.ddl-auto=update).
-- Use this script if you prefer to create the schema by hand, then start the app with JPA_DDL_AUTO=none.
-- Run:  mysql -u <user> -p college_events < sql/schema.sql

CREATE TABLE IF NOT EXISTS users (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    full_name   VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL,
    password    VARCHAR(255) NOT NULL,
    role        VARCHAR(20)  NOT NULL,             -- STUDENT | ORGANIZER | ADMIN
    enabled     BIT          NOT NULL DEFAULT 1,
    created_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS events (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    title            VARCHAR(150)  NOT NULL,
    description      VARCHAR(2000) NOT NULL,
    event_date_time  DATETIME(6)   NOT NULL,
    venue            VARCHAR(150)  NOT NULL,
    capacity         INT           NOT NULL,
    category         VARCHAR(20)   NOT NULL,       -- TECHNICAL | CULTURAL | SPORTS | WORKSHOP | SEMINAR | OTHER
    status           VARCHAR(20)   NOT NULL,       -- DRAFT | PENDING_APPROVAL | PUBLISHED | REJECTED | CANCELLED
    organizer_id     BIGINT        NOT NULL,
    reviewed_by_id   BIGINT        NULL,
    rejection_reason VARCHAR(500)  NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    submitted_at     DATETIME(6)   NULL,
    reviewed_at      DATETIME(6)   NULL,
    cancelled_at     DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_events_organizer FOREIGN KEY (organizer_id)   REFERENCES users (id),
    CONSTRAINT fk_events_reviewer  FOREIGN KEY (reviewed_by_id) REFERENCES users (id),
    CONSTRAINT ck_events_capacity  CHECK (capacity > 0),
    INDEX idx_events_status_date (status, event_date_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS registrations (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    event_id              BIGINT       NOT NULL,
    student_id            BIGINT       NOT NULL,
    status                VARCHAR(20)  NOT NULL,   -- PENDING | APPROVED | REJECTED | CANCELLED
    attended              BIT          NOT NULL DEFAULT 0,
    attendance_marked_at  DATETIME(6)  NULL,
    registered_at         DATETIME(6)  NOT NULL,
    reviewed_at           DATETIME(6)  NULL,
    reviewed_by_id        BIGINT       NULL,
    remarks               VARCHAR(500) NULL,
    certificate_issued_at DATETIME(6)  NULL,
    updated_at            DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_registration_event_student UNIQUE (event_id, student_id),
    CONSTRAINT fk_registrations_event    FOREIGN KEY (event_id)       REFERENCES events (id),
    CONSTRAINT fk_registrations_student  FOREIGN KEY (student_id)     REFERENCES users (id),
    CONSTRAINT fk_registrations_reviewer FOREIGN KEY (reviewed_by_id) REFERENCES users (id),
    INDEX idx_registrations_status (status),
    INDEX idx_registrations_student (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
