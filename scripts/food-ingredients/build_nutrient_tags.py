import collections
import csv
import statistics
import sys

import openpyxl

# 식품영양성분 데이터베이스(K-FCDB) 음식 DB 기준 상위 25% 경계값(100g 또는 100ml당)
THRESHOLDS = {
    "nutrient:high_satfat": ("포화지방산(g)", 4.8),
    "nutrient:high_sodium": ("나트륨(mg)", 419.0),
    "nutrient:high_sugar": ("당류(g)", 9.6),
}


def to_float(value):
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def load_catalog(path):
    foods = []
    for line in open(path, encoding="utf-8"):
        parts = line.rstrip("\n").split("|")
        if len(parts) >= 2 and parts[0].isdigit():
            foods.append((int(parts[0]), parts[1]))
    return foods


def load_nutrients(path):
    wb = openpyxl.load_workbook(path, read_only=True)
    ws = wb.worksheets[0]
    ws.reset_dimensions()
    rows = ws.iter_rows(values_only=True)
    header = next(rows)
    index = {name: i for i, name in enumerate(header)}
    by_name = collections.defaultdict(list)
    by_rep = collections.defaultdict(list)
    for row in rows:
        values = {key: to_float(row[index[col]]) for key, (col, _) in THRESHOLDS.items()}
        by_name[(row[index["식품명"]] or "").strip()].append(values)
        by_rep[(row[index["대표식품명"]] or "").strip()].append(values)
    return by_name, by_rep


def median_of(rows, key):
    values = [r[key] for r in rows if r[key] is not None]
    return statistics.median(values) if values else None


def main(catalog_path, xlsx_path, out_path):
    by_name, by_rep = load_nutrients(xlsx_path)
    out = []
    matched = 0
    for food_id, name in load_catalog(catalog_path):
        rows = by_name.get(name) or by_rep.get(name)
        if not rows:
            continue
        matched += 1
        for key, (_, threshold) in THRESHOLDS.items():
            value = median_of(rows, key)
            if value is not None and value >= threshold:
                out.append((food_id, name, key, "nutrient_db"))
    with open(out_path, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["food_id", "food_name", "ingredient", "source"])
        writer.writerows(out)
    counts = collections.Counter(r[2] for r in out)
    print("matched foods", matched, "rows", len(out), dict(counts))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3])
