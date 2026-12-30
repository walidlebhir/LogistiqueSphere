ALTER TABLE notification.notification DROP CONSTRAINT ck_notification_channel;
ALTER TABLE notification.notification ADD CONSTRAINT ck_notification_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP'));
CREATE INDEX ix_notification_inbox ON notification.notification (tenant_id, recipient_user_id, created_at DESC) WHERE channel = 'IN_APP';
