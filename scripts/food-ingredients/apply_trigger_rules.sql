-- 재료·이름 규칙으로 food_triggers에 AUTO(검수 대기) 행 추가, 여러 번 실행해도 결과 동일
-- 제외: 정제 밀가루(근거 약함 보류), 생양파·마늘(익힘 여부 판단 불가), 이름 '라떼'
ALTER TABLE food_triggers ADD COLUMN IF NOT EXISTS review_status varchar(20) NOT NULL DEFAULT 'REVIEWED';

WITH rules(trigger_code, ingredient_code, name_regex) AS (
    VALUES
        ('spicy', '고추', NULL),
        ('spicy', '고추장', NULL),
        ('caffeine', '커피', NULL),
        ('caffeine', NULL, '녹차|홍차|말차|우롱|얼그레이|밀크티|버블티|아이스티|마테'),
        ('tomato', '토마토', NULL),
        ('citrus', '레몬', NULL),
        ('citrus', '감귤', NULL),
        ('citrus', NULL, '자몽|유자|오렌지|귤')
),
matched AS (
    SELECT DISTINCT f.food_id, tl.trigger_label_id
    FROM rules r
    JOIN trigger_labels tl ON tl.code = r.trigger_code
    JOIN foods f ON f.deleted_at IS NULL
    LEFT JOIN food_ingredients fi ON fi.food_id = f.food_id AND fi.ingredient_code = r.ingredient_code
    WHERE (r.ingredient_code IS NOT NULL AND fi.food_id IS NOT NULL)
       OR (r.name_regex IS NOT NULL AND f.name ~ r.name_regex)
)
INSERT INTO food_triggers (food_id, trigger_label_id, review_status, external_id, created_at, modified_at)
SELECT m.food_id, m.trigger_label_id, 'AUTO', gen_random_uuid(), now(), now()
FROM matched m
ON CONFLICT (food_id, trigger_label_id) DO NOTHING;
