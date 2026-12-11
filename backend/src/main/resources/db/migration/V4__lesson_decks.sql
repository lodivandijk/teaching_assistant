-- Phase D: teaching decks. The newest deck_template row is the master every
-- new deck is built from (none = the built-in plain template). Each lesson
-- has at most one built deck.

CREATE TABLE deck_template (
    id          uuid PRIMARY KEY,
    filename    varchar(255) NOT NULL,
    content     bytea NOT NULL,
    uploaded_at timestamptz NOT NULL
);

CREATE TABLE lesson_deck (
    lesson_id         uuid PRIMARY KEY REFERENCES lesson (id) ON DELETE CASCADE,
    pptx              bytea NOT NULL,
    slide_count       int NOT NULL,
    template_filename varchar(255) NOT NULL,
    built_at          timestamptz NOT NULL
);
