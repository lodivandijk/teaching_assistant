-- Phase C: slot types become data Jen can change through the chat, instead
-- of the fixed SlotType enum. Each type carries one of the four colour
-- categories, which the calendar and objective chips both read.
-- Also: timetable templates get a creation time so the current one can be
-- looked up again.

CREATE TABLE slot_type (
    id          uuid PRIMARY KEY,
    name        varchar(255) NOT NULL,
    category    varchar(32) NOT NULL CHECK (category IN ('CORE', 'TOPIC', 'SPECIALS', 'ROUTINE')),
    legacy_code varchar(64)
);
CREATE UNIQUE INDEX slot_type_name_key ON slot_type (lower(name));

INSERT INTO slot_type (id, name, category, legacy_code) VALUES
    (gen_random_uuid(), 'Maths', 'CORE', 'MATHS'),
    (gen_random_uuid(), 'English', 'CORE', 'ENGLISH'),
    (gen_random_uuid(), 'Science', 'CORE', 'SCIENCE'),
    (gen_random_uuid(), 'Topic', 'TOPIC', 'TOPIC'),
    (gen_random_uuid(), 'PE', 'SPECIALS', 'PE'),
    (gen_random_uuid(), 'French', 'SPECIALS', 'FRENCH'),
    (gen_random_uuid(), 'RE', 'SPECIALS', 'RE'),
    (gen_random_uuid(), 'Computing', 'SPECIALS', 'COMPUTING'),
    (gen_random_uuid(), 'Art', 'SPECIALS', 'ART'),
    (gen_random_uuid(), 'Registration', 'ROUTINE', 'REGISTRATION'),
    (gen_random_uuid(), 'Worship', 'ROUTINE', 'WORSHIP'),
    (gen_random_uuid(), 'Whole Class Reading', 'ROUTINE', 'WHOLE_CLASS_READING'),
    (gen_random_uuid(), 'Spelling', 'ROUTINE', 'SPELLING'),
    (gen_random_uuid(), 'Break', 'ROUTINE', 'BREAK'),
    (gen_random_uuid(), 'Lunchtime', 'ROUTINE', 'LUNCHTIME'),
    (gen_random_uuid(), 'Accelerated Reader', 'ROUTINE', 'ACCELERATED_READER');

ALTER TABLE template_slot ADD COLUMN slot_type_id uuid REFERENCES slot_type (id);
UPDATE template_slot t SET slot_type_id = s.id FROM slot_type s WHERE s.legacy_code = t.slot_type;
ALTER TABLE template_slot ALTER COLUMN slot_type_id SET NOT NULL;
ALTER TABLE template_slot DROP COLUMN slot_type;

ALTER TABLE slot ADD COLUMN slot_type_id uuid REFERENCES slot_type (id);
UPDATE slot t SET slot_type_id = s.id FROM slot_type s WHERE s.legacy_code = t.slot_type;
ALTER TABLE slot ALTER COLUMN slot_type_id SET NOT NULL;
ALTER TABLE slot DROP COLUMN slot_type;

ALTER TABLE slot_type DROP COLUMN legacy_code;

CREATE INDEX slot_date_idx ON slot (date);

ALTER TABLE timetable_template ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();
