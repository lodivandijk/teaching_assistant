-- Phone notifications (Web Push) for the Sunday parent update.
-- One row per device that turned reminders on.
CREATE TABLE push_subscription (
    endpoint   text PRIMARY KEY,
    p256dh     text NOT NULL,
    auth       text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

-- Small app-wide settings: the Sunday update's on/off switch, and the VAPID
-- key pair that signs notifications (generated on first use).
CREATE TABLE app_setting (
    name  varchar(100) PRIMARY KEY,
    value text NOT NULL
);
