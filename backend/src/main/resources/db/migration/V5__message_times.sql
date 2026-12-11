-- When each chat message was saved, shown under each message in the chat.
-- Messages saved before this migration get the migration time.
ALTER TABLE conversation_message ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();
