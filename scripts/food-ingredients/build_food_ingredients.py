"""음식 이름 규칙으로 음식 -> 표준 재료 매핑 CSV 생성

사용: python3 -I build_food_ingredients.py <catalog.txt> <out_dir>
catalog.txt: id|이름|카테고리|트리거|알레르겐 형식 (##FOODS 섹션)
정확도 우선 — 이름에 근거가 있을 때만 재료를 붙임
"""

import csv
import re
import sys
from collections import Counter

# (재료, 포함 정규식, 제외 정규식 또는 None) — 위에서부터 모두 평가해 중복 허용
RULES = [
    # 곡류·가루
    ("쌀", r"쌀|밥|죽|(?<!호)떡(?!갈비)|누룽지|경단|송편|인절미|절편|설기|증편|약식|부꾸미|미음|식혜|유과|산자|리조또|쌀국수|가래떡|찰", None),
    ("밀가루", r"밀가루|부침가루|튀김가루|빵가루|당면|빵|(?<!쌀)(?<!메밀)(?<!냉)면$|(?<!쌀)국수|라면|우동|스파게티|수제비|만두|피자|토스트|샌드위치|버거|와플|파이|케이크|타르트|도넛"
               r"|핫도그|크로|머핀|스콘|비스킷|쿠키|크래커|마카롱|돈가스|까스|튀김|탕수|강정|짬뽕|짜장|자장|쫄면|호떡|베이글|또띠아|프레즐"
               r"|츄러스|핫케이크|페이스트리|고로케|바게트|치아바타|난자완스|멘보샤|칼국수|전$|부침|파전|지짐|팟타이|탄탄면|울면|기스면|쟁반"
               r"|떡볶이|로제|까르보|매작과|약과|양장피|깐풍|깐쇼|라조기|월남쌈", r"쌀국수|메밀국수|메밀소바|모밀"),
    ("메밀", r"메밀|막국수|모밀|소바|메밀묵|빙떡", None),
    ("보리", r"보리", None),
    ("귀리", r"귀리|시리얼|그래놀라", None),
    ("잡곡", r"잡곡|오곡|기장|수수|차조|율무|현미|흑미|혼합", None),
    ("옥수수", r"옥수수|콘치즈|팝콘", None),
    ("감자", r"감자|포테이토|해시", None),
    ("고구마", r"고구마|맛탕", None),
    # 육류
    ("닭고기", r"닭|치킨|삼계|백숙|너겟|깐풍기|라조기|찜닭|계탕", None),
    ("돼지고기", r"돼지|삼겹|제육|오겹|보쌈|족발|돈가스|돈까스|돈코츠|탕수육|동파육|갈매기살|막창|껍데기|순대|부대|목살|등갈비|꿔바로우", r"보쌈김치|오징어순대"),
    ("소고기", r"소고기|소불고기|불고기|비프|소갈비|갈비탕|곰탕|설렁탕|육개장|사골|차돌|스테이크|등심|안심|사태|육회|곱창|대창|선지|도가니|꼬리|소탕|소내장|함박|미트|떡갈비|소안심", r"돼지|오리|오징어|꿩|닭|런천"),
    ("가공육", r"햄|소시지|베이컨|스팸|런천미트|페퍼로니|부대찌개|핫도그|콤비네이션", None),
    ("오리고기", r"오리|훈제오리", None),
    ("양고기", r"양고기|양갈비", None),
    ("개고기", r"개고기|보신탕", None),
    # 해산물
    ("오징어", r"오징어|한치|갑오징어|꼴뚜기|오삼", None),
    ("낙지", r"낙지|쭈꾸미|주꾸미|세발낙지", None),
    ("문어", r"문어", None),
    ("새우", r"새우|감바스|깐쇼|깐풍새우|멘보샤|건새우", None),
    ("게", r"꽃게|대게|게살|게조림|게장|게국지|게탕", r"게맛살"),
    ("바지락", r"바지락", None),
    ("홍합", r"홍합|미더덕", None),
    ("굴", r"굴(?!비)", None),
    ("전복", r"전복", None),
    ("꼬막", r"꼬막|피조개|키조개|가리비|대합|백합|조개|재첩|골뱅이|소라|멍게|해삼", None),
    ("고등어", r"고등어", None),
    ("갈치", r"갈치", None),
    ("조기", r"조기|굴비", None),
    ("꽁치", r"꽁치", None),
    ("삼치", r"삼치", None),
    ("명태", r"명태|동태|북어|황태|코다리|대구|노가리|생태", None),
    ("가자미", r"가자미|도다리|넙치|서대", None),
    ("도미", r"도미|옥돔|우럭|광어|농어|민어|병어|숭어|볼락|참돔", None),
    ("장어", r"장어|붕장어|뱀장어", None),
    ("연어", r"연어", None),
    ("참치", r"참치", None),
    ("멸치", r"멸치|뱅어포|잔멸치|양미리", None),
    ("생선", r"생선|어탕|매운탕|탕수어|전어|청어|도루묵|임연수|메기|붕어|잉어|미꾸라지|추어|아귀|복어|복지리|복죽|홍어|곰치|짱뚱어|망둥어|명란|회$|물회|모듬회", None),
    ("어묵", r"어묵|오뎅|맛살|어육|쥐포|어묵탕|게맛살", None),
    ("김", r"김(?!치)|김밥|조미 김", r"김치"),
    ("미역", r"미역|톳|다시마|파래|매생이|해초", None),
    # 달걀·유제품
    ("달걀", r"달걀|계란|에그|오믈렛|오므라이스|스크램블|수란|알밥|알탕|카스텔라|마요", None),
    ("우유", r"우유|밀크|라떼|쉐이크|요거트|요구르트|그릭|아이스크림|젤라또|소프트아이스|크림|파르페|까르보|그라탕|티라미수|푸딩", r"두유|검은콩라떼|고구마라떼|곡물라떼|곶감라떼"),
    ("치즈", r"치즈|피자|까르보|그라탕|콘치즈|크림치즈|그릭|티라미수|오븐스파게티", None),
    ("버터", r"버터|크로와상|크로플|페이스트리|브레드", None),
    # 콩·견과
    ("두부", r"두부|순두부|연두부|마파", None),
    ("콩", r"(?<!완두)(?<!강낭)콩|두유|서리태|비지|청국장|콩나물|된장", r"콩나물"),
    ("콩나물", r"콩나물", None),
    ("팥", r"팥|단팥|앙금|양갱|수수팥", None),
    ("녹두", r"녹두|빈대떡", None),
    ("땅콩", r"땅콩|땅콩버터", None),
    ("깨", r"깨|참깨|들깨|흑임자", r"깻잎"),
    ("견과류", r"견과|아몬드|호두|잣|밤|은행|캐슈", None),
    # 채소
    ("배추", r"(?<!양)배추|얼갈이|백김치|보쌈김치", None),
    ("김치", r"김치|깍두기|총각|동치미|섞박지|물김치|열무김치|보쌈김치", None),
    ("무", r"(?<![가-힣])무(?![가-힣]*지개)|무밥|무국|무생채|무조림|무나물|무말랭이|무청|동치미|깍두기|단무지|총각|열무|굴무", r"무지개|무침|무스|율무"),
    ("당근", r"당근", None),
    ("양파", r"양파|어니언|양파링", None),
    ("마늘", r"마늘|갈릭|마늘쫑", None),
    ("파", r"파전|대파|쪽파|파김치|파무침|파강회", r"파래|파인|파스|파이|파프|파르|파삭"),
    ("부추", r"부추", None),
    ("시금치", r"시금치", None),
    ("깻잎", r"깻잎", None),
    ("상추", r"상추|양상추|치커리", None),
    ("채소", r"샐러드|채소|새싹|야채|겨자채", None),
    ("양배추", r"양배추", None),
    ("브로콜리", r"브로콜리", None),
    ("가지", r"가지(?!미)", r"가지미"),
    ("호박", r"호박|단호박|애호박", None),
    ("오이", r"오이|노각|오이소박이", None),
    ("고추", r"고추|고춧|꽈리|풋고추|청양|핫|매콤|매운|땡초|마라|불닭", r"고추장"),
    ("고추장", r"고추장|떡볶이|라볶이|제육|닭갈비|낙지볶음|쭈꾸미", None),
    ("된장", r"된장|쌈장|미소", None),
    ("간장", r"간장|장조림|데리야끼|(?<!돼지)불고기", None),
    ("피망", r"피망|파프리카|잡채", None),
    ("버섯", r"버섯|표고|느타리|새송이|양송이|팽이|송이", None),
    ("도라지", r"도라지", None),
    ("더덕", r"더덕", None),
    ("연근", r"연근|우엉", None),
    ("고사리", r"고사리|취나물|곤드레|시래기|우거지", None),
    ("나물", r"나물|무침|겉절이|냉채", r"오징어|낙지|골뱅이|꼬막|문어|홍어|회무침|물회|새우|쥐포|뱅어포|북어채|해파리|밴댕이|서대"),
    ("토마토", r"토마토|나폴리탄|로제|마리나라|피자|케찹|케첩", None),
    ("미나리", r"미나리|쑥갓|냉이|달래|두릅|방풍|세발|비름|참나물|돌나물", None),
    ("쑥", r"쑥|모싯잎", None),
    # 과일·음료
    ("사과", r"사과|애플", None),
    ("딸기", r"딸기", None),
    ("바나나", r"바나나", None),
    ("복숭아", r"복숭아", None),
    ("포도", r"포도|건포도|청포도", None),
    ("감귤", r"귤|감귤|오렌지|한라봉", None),
    ("레몬", r"레몬|라임|자몽|유자", None),
    ("수박", r"수박", None),
    ("망고", r"망고", None),
    ("멜론", r"멜론|참외", None),
    ("키위", r"키위", None),
    ("파인애플", r"파인애플", None),
    ("블루베리", r"블루베리|베리", None),
    ("매실", r"매실|오미자|대추|배도라지|곶감|단감|홍시", None),
    ("과일", r"과일|혼합과일|과실|화채|후르츠", None),
    ("커피", r"커피|라떼|아메리카노|카푸치노|모카|콜드브루|마끼아토|달고나", r"고구마라떼|곡물라떼|곶감라떼|검은콩라떼|요거트라떼|그린티라떼"),
    ("초콜릿", r"초콜릿|초코|코코아|브라우니|모카|카카오", None),
    ("차", r"차$|티$|홍차|녹차|밀크티|우롱|얼그레이|루이보스|마테|캐모마일|허브|콤부|아쌈|히비스커스|페퍼민트|쌍화", None),
    ("민트", r"민트|모히또", None),
    ("생강", r"생강|쌍화|뱅쇼", None),
    ("탄산", r"탄산|에이드|콜라|사이다", None),
    ("꿀", r"꿀|허니", None),
    ("설탕", r"캔디|젤리|사탕|카라멜", None),
]


SKIP_SECTION = re.compile(r"양념|소스|드레싱|고명|육수|국물|시럽|장$|양념장|무침장|초고추장|밑간|절임물|반죽물")
AMOUNT = re.compile(r"\s*[\d½¼¾⅓⅔⅛].*$|\s*약간.*$|\s*적당량.*$|\s*조금.*$")
# CSV 출처에서는 양념성 재료를 제외 (거의 모든 음식에 들어가 유사도를 왜곡)
SEASONING = {"마늘", "파", "간장", "고추장", "된장", "고추", "깨", "꿀", "생강", "고사리", "나물"}


def normalize(name):
    name = re.sub(r"\(.*?\)", "", name)
    return re.sub(r"[\s·\-_/,]", "", name)


def recipe_main_tokens(text):
    skip = False
    tokens = []
    for raw in text.replace("\r", "").split("\n"):
        line = raw.strip()
        if not line:
            continue
        body = line
        heading = None
        if line[0] in "●·※" and ":" in line:
            heading, body = line[1:].split(":", 1)
        elif "," not in line and not re.search(r"\d", line) and len(line) <= 14:
            skip = bool(SKIP_SECTION.search(line))
            continue
        if heading is not None:
            skip = bool(SKIP_SECTION.search(heading))
        if skip:
            continue
        body = re.sub(r"^\[[^\]]*\]", "", body.strip())
        for token in body.split(","):
            name = re.sub(r"\(.*?\)", "", AMOUNT.sub("", token.strip())).strip()
            if 0 < len(name) <= 14:
                tokens.append(name)
    return tokens


def load_recipes(path):
    recipes = {}
    for row in csv.DictReader(open(path, newline="", encoding="utf-8-sig")):
        found = []
        for token in recipe_main_tokens(row["RCP_PARTS_DTLS"]):
            found += [i for i in ingredients_of(token) if i not in SEASONING]
        recipes[normalize(row["RCP_NM"])] = list(dict.fromkeys(found))
    return recipes


def parse_catalog(path):
    foods = []
    section = ""
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if line.startswith("##"):
            section = line
        elif section == "##FOODS" and line.count("|") == 4:
            fid, name, cats, triggers, allergens = line.split("|")
            foods.append((int(fid), name, cats, triggers, allergens))
    return foods


def ingredients_of(name):
    found = []
    for ingredient, include, exclude in RULES:
        if re.search(include, name) and not (exclude and re.search(exclude, name)):
            found.append(ingredient)
    return found


def main(catalog, out_dir, recipes_path=None):
    foods = parse_catalog(catalog)
    recipes = load_recipes(recipes_path) if recipes_path else {}
    counter = Counter()
    unmatched = []
    from_recipe = 0
    with open(f"{out_dir}/food_ingredients.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["food_id", "food_name", "ingredient", "source"])
        for fid, name, cats, triggers, allergens in foods:
            by_name = ingredients_of(name)
            by_recipe = [i for i in recipes.get(normalize(name), []) if i not in by_name]
            from_recipe += bool(recipes.get(normalize(name)))
            if not by_name and not by_recipe:
                unmatched.append(f"{fid}|{name}|{cats}")
            for ingredient in by_name:
                writer.writerow([fid, name, ingredient, "name_rule"])
                counter[ingredient] += 1
            for ingredient in by_recipe:
                writer.writerow([fid, name, ingredient, "recipe_csv"])
                counter[ingredient] += 1
    print(f"recipes={len(recipes)} foods_with_recipe={from_recipe}")
    with open(f"{out_dir}/unmatched.txt", "w", encoding="utf-8") as f:
        f.write("\n".join(unmatched))
    covered = len(foods) - len(unmatched)
    print(f"foods={len(foods)} covered={covered} ({covered * 100 // len(foods)}%) unmatched={len(unmatched)}")
    print("ingredients=", len(counter), "rows=", sum(counter.values()))
    print("top:", counter.most_common(30))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None)
