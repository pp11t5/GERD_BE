import csv
import re
import sys

# 식약처 영양 DB와 이름이 맞지 않은 음식에 대해 LLM이 상식 기준으로 판단한 추정 규칙(검수 전)
# 기준은 build_nutrient_tags.py와 같은 100g당 상위 25% 경계(포화지방 4.8g, 나트륨 419mg, 당류 9.6g)
SATFAT = [
    r"크로와상|페이스트리|파이$|파이 |타르트|크림치즈|크로플|치즈 ?핫도그|버거|치즈 ?피자|피자",
    r"아이스크림|젤라또|케이크|티라미수|브라우니|맘모스|앙버터|크림빵|소시지빵|허니브레드|갈릭 토스트|카야",
    r"치킨|너겟|치즈돈가스|치즈 햄샌드위치|까르보나라|크림소스|해물 치즈",
    r"갈비구이|곱창구이|스테이크|삼겹살|돼지껍데기|돼지머리|제육수육|오리간장불고기|견과류$",
]
SUGAR = [
    r"크림빵|맘모스|앙버터|호두 팥빵|초콜릿 (크로|페이스트)|초콜릿 크로플|허니브레드|호떡|만주|사과파이|과일 타르트|팥 찹쌀떡",
    r"케이크|브라우니|티라미수|아이스크림|젤라또|파르페|빙수|카라멜팝콘|콩자반",
    r"에이드|아이스티|버블티|밀크티|모히또|꿀과실차|매실차|배도라지차|유자민트차|딸기주스|사과주스|혼합과일주스",
    r"스무디$",
    r"(딸기|망고|블루베리) ?요거트$|그래놀라볼|케찹|케첩|우엉 장조림",
]
SATFAT_EXCLUDE = r"찌개"
SUGAR_EXCLUDE = r"고구마 스무디|곡물 스무디"
SODIUM = [
    r"조림$",
    r"멸치.*볶음|잔멸치볶음|건새우 마늘쫑볶음|햄 (감자|김치)볶음|참치 김치볶음|소시지케첩볶음",
    r"소시지 (샌드위치|빵|페이스트리)|햄치즈 토스트|치즈 햄샌드위치|핫도그|햄달걀부침",
    r"버거|피자|참치 샌드위치",
    r"비빔라면|짜장라면|삼각김밥|김치전|파전|고추장아찌무침|오징어무말랭이무침",
    r"(간장|고추장).*(북어|삼치|조기|동태|가자미|장어).*구이|치킨|너겟|치즈돈가스|장조림",
]
SODIUM_EXCLUDE = r"두부조림"


def tags(name):
    out = []
    for key, rules, exclude in (
        ("nutrient:high_satfat", SATFAT, SATFAT_EXCLUDE),
        ("nutrient:high_sugar", SUGAR, SUGAR_EXCLUDE),
        ("nutrient:high_sodium", SODIUM, SODIUM_EXCLUDE),
    ):
        if exclude and re.search(exclude, name):
            continue
        if any(re.search(rule, name) for rule in rules):
            out.append(key)
    return out


def main(unmatched_path, out_path):
    rows = []
    for line in open(unmatched_path, encoding="utf-8"):
        food_id, name = line.rstrip("\n").split("|", 1)
        rows.extend((int(food_id), name, tag, "llm_estimate") for tag in tags(name))
    with open(out_path, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["food_id", "food_name", "ingredient", "source"])
        writer.writerows(rows)
    print(len(rows), len({r[0] for r in rows}))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
