# 음식 재료·영양 속성 데이터

## 파일
- `build_food_ingredients.py`: 음식명 규칙과 레시피 CSV로 재료 매핑 생성 (`food_ingredients.csv`, `unmatched.txt`)
- `build_nutrient_tags.py`: 식품영양성분 음식 DB에서 영양 속성 생성 (`food_nutrient_tags.csv`)

- `seed_food_ingredients.sql`: 세 CSV를 음식명으로 연결해 `food_ingredients`에 적재(수동 실행, 멱등). 실행 후 `apply_trigger_rules.sql` 실행

## 영양 속성 기준
음식 DB 전체 분포의 상위 25% 경계값(100g 또는 100ml당)을 사용함. 같은 이름의 행이 여럿이면 중앙값 사용

| 속성 | 열 | 기준 |
| --- | --- | --- |
| `nutrient:high_satfat` | 포화지방산(g) | 4.8 이상 |
| `nutrient:high_sodium` | 나트륨(mg) | 419 이상 |
| `nutrient:high_sugar` | 당류(g) | 9.6 이상 |

음식 1,544개 중 1,009개(이름 또는 대표식품명 일치)에만 적용됨. 지방(g)과 카페인은 일치한 음식에 값이 없어 제외함

## 출처
식품의약품안전처, 식품영양성분 데이터베이스(Korean Food Composition Database system, K-FCDB), 음식 DB 2026-08-28 버전. 원본 Excel은 저장소에 포함하지 않음

## LLM 추정 영양 속성 (검수 전)
- `build_nutrient_tags_manual.py`: 식약처 DB와 이름이 맞지 않은 535개 중 상식 기준으로 판단한 규칙 (`food_nutrient_tags_llm.csv`, 186개 음식 222행, source=`llm_estimate`)
- 실측값이 아니라 추정이며, 영양사 검수 전까지 참고용임. 국·찌개·김밥·초밥 등 경계가 모호한 음식은 일부러 태그하지 않음
- 적재 시 DB에는 실측 태그와 구분 없이 들어가므로 CSV의 source 열로만 구분 가능함
