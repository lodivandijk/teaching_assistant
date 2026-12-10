-- Saved chats (Phase B). Each message row holds one Anthropic MessageParam
-- exactly as sent or received (JSON), so thinking blocks and web search
-- results replay unchanged on the next turn.

CREATE TABLE conversation (
    id         uuid PRIMARY KEY,
    title      varchar(255) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE conversation_message (
    conversation_id uuid NOT NULL REFERENCES conversation (id) ON DELETE CASCADE,
    seq             int NOT NULL,
    message         jsonb NOT NULL,
    PRIMARY KEY (conversation_id, seq)
);
