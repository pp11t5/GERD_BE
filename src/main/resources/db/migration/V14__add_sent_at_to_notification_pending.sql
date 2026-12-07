-- 식후 알림 실제 발송 시각 기록용 컬럼 추가 — scheduled_at 대비 발송 지연 분석에 사용
-- 기존 SENT 행은 발송 시각을 알 수 없어 NULL로 둠
ALTER TABLE IF EXISTS notification_pending
    ADD COLUMN IF NOT EXISTS sent_at TIMESTAMP;
