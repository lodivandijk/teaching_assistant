-- Baseline: the schema Hibernate's ddl-auto produced from the core entities
-- as of 2026-12-10, before Flyway took ownership. A database that already
-- has these tables (created by ddl-auto) is marked as V1 without running
-- this file — see spring.flyway.baseline-on-migrate in application.yml.

CREATE TABLE academic_year (
    id         uuid PRIMARY KEY,
    label      varchar(255) NOT NULL UNIQUE,
    start_date date NOT NULL,
    end_date   date NOT NULL
);

CREATE TABLE holiday (
    id               uuid PRIMARY KEY,
    academic_year_id uuid NOT NULL REFERENCES academic_year (id),
    start_date       date NOT NULL,
    end_date         date NOT NULL,
    label            varchar(255) NOT NULL
);

CREATE TABLE timetable_template (
    id    uuid PRIMARY KEY,
    label varchar(255) NOT NULL
);

CREATE TABLE template_slot (
    id          uuid PRIMARY KEY,
    template_id uuid NOT NULL REFERENCES timetable_template (id),
    day_of_week varchar(255) NOT NULL
        CHECK (day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    start_time  time(6) NOT NULL,
    end_time    time(6) NOT NULL,
    slot_type   varchar(255) NOT NULL
        CHECK (slot_type IN ('MATHS', 'ENGLISH', 'SCIENCE', 'PE', 'FRENCH', 'RE', 'COMPUTING', 'ART', 'TOPIC',
                             'REGISTRATION', 'WORSHIP', 'WHOLE_CLASS_READING', 'SPELLING', 'BREAK', 'LUNCHTIME',
                             'ACCELERATED_READER'))
);

CREATE TABLE slot (
    id                              uuid PRIMARY KEY,
    date                            date NOT NULL,
    start_time                      time(6) NOT NULL,
    end_time                        time(6) NOT NULL,
    slot_type                       varchar(255) NOT NULL
        CHECK (slot_type IN ('MATHS', 'ENGLISH', 'SCIENCE', 'PE', 'FRENCH', 'RE', 'COMPUTING', 'ART', 'TOPIC',
                             'REGISTRATION', 'WORSHIP', 'WHOLE_CLASS_READING', 'SPELLING', 'BREAK', 'LUNCHTIME',
                             'ACCELERATED_READER')),
    status                          varchar(255) NOT NULL CHECK (status IN ('SCHEDULED', 'CANCELLED')),
    generated_from_template_slot_id uuid REFERENCES template_slot (id)
);

CREATE TABLE calendar_week_render (
    id               uuid PRIMARY KEY,
    academic_year_id uuid NOT NULL REFERENCES academic_year (id),
    week_start       date NOT NULL,
    image            bytea NOT NULL,
    rendered_at      timestamp(6) with time zone NOT NULL,
    stale            boolean NOT NULL,
    UNIQUE (academic_year_id, week_start)
);

CREATE TABLE curriculum_statement (
    id             uuid PRIMARY KEY,
    code           varchar(255),
    key_stage      varchar(255) NOT NULL,
    year_group     varchar(255) NOT NULL,
    subject        varchar(255) NOT NULL,
    statement_text text NOT NULL
);

CREATE TABLE subject (
    id               uuid PRIMARY KEY,
    academic_year_id uuid NOT NULL REFERENCES academic_year (id),
    name             varchar(255) NOT NULL,
    description      text
);

CREATE TABLE learning_objective (
    id                      uuid PRIMARY KEY,
    subject_id              uuid NOT NULL REFERENCES subject (id),
    curriculum_statement_id uuid REFERENCES curriculum_statement (id),
    description             text NOT NULL
);

CREATE TABLE topic (
    id               uuid PRIMARY KEY,
    academic_year_id uuid NOT NULL REFERENCES academic_year (id),
    title            varchar(255) NOT NULL,
    start_date       date NOT NULL,
    end_date         date NOT NULL,
    summary          text,
    notes            text
);

CREATE TABLE topic_objective (
    id           uuid PRIMARY KEY,
    topic_id     uuid NOT NULL REFERENCES topic (id),
    objective_id uuid NOT NULL REFERENCES learning_objective (id),
    status       varchar(255) NOT NULL
        CHECK (status IN ('PENDING', 'DELIVERED', 'PARTIALLY_DELIVERED', 'SKIPPED')),
    notes        text
);

CREATE TABLE lesson (
    id           uuid PRIMARY KEY,
    topic_id     uuid NOT NULL REFERENCES topic (id),
    subject      varchar(255) NOT NULL,
    title        varchar(255) NOT NULL,
    description  varchar(255),
    plan_content text,
    deck_content text,
    slot_id      uuid REFERENCES slot (id)
);

CREATE TABLE lesson_objective (
    id                 uuid PRIMARY KEY,
    lesson_id          uuid NOT NULL REFERENCES lesson (id),
    topic_objective_id uuid NOT NULL REFERENCES topic_objective (id)
);

CREATE TABLE event (
    id         uuid PRIMARY KEY,
    title      varchar(255) NOT NULL,
    date       date NOT NULL,
    start_time time(6),
    end_time   time(6),
    notes      text
);

CREATE TABLE event_objective (
    id                 uuid PRIMARY KEY,
    event_id           uuid NOT NULL REFERENCES event (id),
    topic_objective_id uuid NOT NULL REFERENCES topic_objective (id)
);

CREATE TABLE asset (
    id          uuid PRIMARY KEY,
    lesson_id   uuid REFERENCES lesson (id),
    title       varchar(255) NOT NULL,
    description text,
    content     text
);
