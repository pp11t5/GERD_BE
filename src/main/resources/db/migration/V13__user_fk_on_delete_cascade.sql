-- 유저 하드 삭제 시 함께 지워져야 하는 테이블의 users FK를 ON DELETE CASCADE로 통일
-- ddl-auto: update는 기존 FK 제약을 바꾸지 않아 @OnDelete(CASCADE) 추가 이전에 만들어진 운영 DB에는 NO ACTION이 남아 있을 수 있고,
-- 그 경우 DELETE FROM users가 auth_accounts 등의 FK 위반으로 실패한다.
-- 환경별로 제약 이름이 달라 pg_constraint에서 동적으로 조회해 제거한 뒤 재생성하고, 테이블이 없으면 건너뛴다.
DO $$
DECLARE
    t TEXT;
    r RECORD;
BEGIN
    FOREACH t IN ARRAY ARRAY[
        'auth_accounts',
        'notification_pending',
        'user_fcm_tokens',
        'user_notification_settings',
        'user_profiles',
        'user_streaks',
        'weekly_reports'
    ]
    LOOP
        IF to_regclass(t) IS NULL THEN
            CONTINUE;
        END IF;

        FOR r IN
            SELECT conname
            FROM pg_constraint
            WHERE conrelid = t::regclass
              AND contype = 'f'
              AND confrelid = 'users'::regclass
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', t, r.conname);
        END LOOP;

        EXECUTE format(
            'ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE',
            t, 'fk_' || t || '_user_id'
        );
    END LOOP;
END $$;
