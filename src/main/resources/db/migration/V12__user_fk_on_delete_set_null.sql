-- 식사기록·증상기록은 유저 하드 삭제 후에도 보존해야 하므로 users FK를 ON DELETE SET NULL로 통일
-- ddl-auto: update는 기존 FK 제약을 바꾸지 않아 운영 DB에는 NO ACTION이 남아 있었고,
-- 그 때문에 meal_foods FK 위반으로 하드 삭제 배치가 매일 실패했다.
-- 환경별로 제약 이름이 달라 pg_constraint에서 동적으로 조회해 제거한 뒤 재생성한다.
DO $$
DECLARE
    t TEXT;
    r RECORD;
BEGIN
    FOREACH t IN ARRAY ARRAY['meal_records', 'meal_foods', 'symptom_records']
    LOOP
        FOR r IN
            SELECT conname
            FROM pg_constraint
            WHERE conrelid = t::regclass
              AND contype = 'f'
              AND confrelid = 'users'::regclass
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', t, r.conname);
        END LOOP;

        EXECUTE format('ALTER TABLE %I ALTER COLUMN user_id DROP NOT NULL', t);
        EXECUTE format(
            'ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE SET NULL',
            t, 'fk_' || t || '_user_id'
        );
    END LOOP;
END $$;
