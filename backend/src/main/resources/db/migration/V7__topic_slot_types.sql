-- Which timetable slots a topic is taught in (e.g. Living Things: Science
-- and Topic). Jen says so when the topic is created; the term view uses it
-- to show the topic's slots before any lesson is planned.
CREATE TABLE topic_slot_type (
    topic_id     uuid NOT NULL REFERENCES topic (id) ON DELETE CASCADE,
    slot_type_id uuid NOT NULL REFERENCES slot_type (id),
    PRIMARY KEY (topic_id, slot_type_id)
);
