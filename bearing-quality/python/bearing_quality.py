"""Учёт партий подшипников и результатов контроля качества.

Процедурная реализация алгоритмов А1-А6. Состояние системы хранится
в словаре ``plant``, который создаётся функцией ``create_plant`` и
передаётся во все функции модуля.

А1 - формирование производственных партий по позиции заказа;
А2 - определение объёма выборки по ГОСТ Р ИСО 2859-1-2007;
А3 - регистрация результатов проверки партии и расчёт доли брака;
А4 - принятие решения по партии;
А5 - поиск партий с долей брака выше нормы;
А6 - отчёт по качеству за период с анализом Парето.
"""

import bisect
import heapq
import math
from collections import defaultdict
from datetime import date, timedelta

# Таблица 1 ГОСТ Р ИСО 2859-1-2007, общий уровень контроля II:
# верхние границы интервалов объёма партии и кодовые буквы.
LOT_UPPER_BOUNDS = (8, 15, 25, 50, 90, 150, 280, 500, 1200, 3200,
                    10000, 35000, 150000, 500000)
CODE_LETTERS = "ABCDEFGHJKLMNPQ"
# Объём выборки для кодовой буквы (таблица 2-А стандарта).
SAMPLE_SIZE = {"A": 2, "B": 3, "C": 5, "D": 8, "E": 13, "F": 20,
               "G": 32, "H": 50, "J": 80, "K": 125, "L": 200,
               "M": 315, "N": 500, "P": 800, "Q": 1250, "R": 2000}

# Коэффициент границы доработки: при доле брака выше нормы, но не
# выше REWORK_FACTOR * норма, партия направляется на сплошную
# разбраковку (регламент предприятия, принятый в модели).
REWORK_FACTOR = 3

PLANNED = "planned"
PRODUCED = "produced"
ACCEPTED = "accepted"
REWORK = "rework"
REJECTED = "rejected"
SHIPPED = "shipped"

# Допустимые переходы статуса партии.
TRANSITIONS = {
    PLANNED: {PRODUCED},
    PRODUCED: {ACCEPTED, REWORK, REJECTED},
    REWORK: {ACCEPTED, REJECTED},
    ACCEPTED: {SHIPPED},
    REJECTED: set(),
    SHIPPED: set(),
}
INSPECTABLE = {PRODUCED, REWORK}


class QualityError(Exception):
    """Нарушение бизнес-правила учёта партий и контроля качества."""


# ------------------------------------------------------------------
# Создание и заполнение справочников
# ------------------------------------------------------------------

def create_plant():
    """Создаёт пустое состояние системы учёта."""
    return {
        "bearing_types": {},     # обозначение -> параметры типа
        "defect_types": {},      # код -> наименование
        "orders": {},            # номер заказа -> заказ
        "items": {},             # номер позиции -> позиция заказа
        "lots": {},              # номер партии -> партия
        "inspections": [],       # список проверок в порядке ввода
        "line_load": defaultdict(int),  # (участок, дата) -> штук
        "next_id": {"item": 1, "lot": 1, "inspection": 1},
    }


def add_bearing_type(plant, code, name, max_lot, allowed_rate):
    """Добавляет тип подшипника.

    ``max_lot`` - наибольший размер партии, шт.;
    ``allowed_rate`` - допустимая доля брака (0.01 = 1 %).
    """
    if max_lot <= 0:
        raise QualityError("Размер партии должен быть положительным")
    if not 0 < allowed_rate < 1:
        raise QualityError("Допустимая доля брака должна быть в (0; 1)")
    plant["bearing_types"][code] = {
        "code": code, "name": name, "max_lot": max_lot,
        "allowed_rate": allowed_rate,
    }


def add_defect_type(plant, code, name):
    """Добавляет вид дефекта в справочник."""
    plant["defect_types"][code] = name


def register_order(plant, order_no, customer, due, positions):
    """Регистрирует заказ покупателя.

    ``positions`` - список пар (обозначение типа, количество).
    Возвращает список номеров созданных позиций.
    """
    if order_no in plant["orders"]:
        raise QualityError(f"Заказ {order_no} уже зарегистрирован")
    if not positions:
        raise QualityError("Заказ должен содержать хотя бы одну позицию")
    item_ids = []
    for code, quantity in positions:
        if code not in plant["bearing_types"]:
            raise QualityError(f"Неизвестный тип подшипника {code}")
        if quantity <= 0:
            raise QualityError("Количество в позиции должно быть больше 0")
    for code, quantity in positions:
        item_id = plant["next_id"]["item"]
        plant["next_id"]["item"] += 1
        plant["items"][item_id] = {
            "id": item_id, "order": order_no, "type": code,
            "quantity": quantity, "lots": [],
        }
        item_ids.append(item_id)
    plant["orders"][order_no] = {
        "no": order_no, "customer": customer, "due": due,
        "items": item_ids, "status": "registered",
    }
    return item_ids


# ------------------------------------------------------------------
# А1. Формирование производственных партий по позиции заказа
# ------------------------------------------------------------------

def split_quantity(quantity, max_lot):
    """Делит количество на k = ceil(q / max_lot) близких по размеру
    партий; размеры отличаются не более чем на 1 шт. Сложность O(k).
    """
    k = math.ceil(quantity / max_lot)
    base, extra = divmod(quantity, k)
    return [base + 1 if i < extra else base for i in range(k)]


def plan_lots(plant, item_id, line, capacity, start, horizon=60):
    """Формирует партии позиции заказа и планирует их выпуск.

    Каждая партия ставится на первую дату начиная со ``start``, в
    которую остаток мощности участка ``line`` (``capacity`` шт. в
    сутки) не меньше размера партии. Сложность O(k + Δ), где k - число
    партий, Δ - число просмотренных дат.
    Возвращает список номеров партий.
    """
    item = plant["items"].get(item_id)
    if item is None:
        raise QualityError(f"Позиция {item_id} не найдена")
    if item["lots"]:
        raise QualityError(f"Партии позиции {item_id} уже сформированы")
    btype = plant["bearing_types"][item["type"]]
    sizes = split_quantity(item["quantity"], btype["max_lot"])
    if max(sizes) > capacity:
        raise QualityError("Размер партии превышает мощность участка")
    due = plant["orders"][item["order"]]["due"]
    day = start
    last_day = start + timedelta(days=horizon)
    lot_ids = []
    for size in sizes:
        while plant["line_load"][(line, day)] + size > capacity:
            day += timedelta(days=1)
            if day > last_day:
                raise QualityError("Нет свободной мощности на горизонте")
        plant["line_load"][(line, day)] += size
        lot_id = plant["next_id"]["lot"]
        plant["next_id"]["lot"] += 1
        plant["lots"][lot_id] = {
            "id": lot_id, "item": item_id, "type": item["type"],
            "size": size, "line": line, "date": day,
            "status": PLANNED, "late": day > due,
        }
        item["lots"].append(lot_id)
        lot_ids.append(lot_id)
    return lot_ids


def change_status(plant, lot_id, new_status):
    """Меняет статус партии с проверкой допустимости перехода."""
    lot = plant["lots"].get(lot_id)
    if lot is None:
        raise QualityError(f"Партия {lot_id} не найдена")
    if new_status not in TRANSITIONS[lot["status"]]:
        raise QualityError(
            f"Переход {lot['status']} -> {new_status} недопустим")
    lot["status"] = new_status


def mark_produced(plant, lot_id):
    """Отмечает выпуск партии участком производства."""
    change_status(plant, lot_id, PRODUCED)


# ------------------------------------------------------------------
# А2. Определение объёма выборки (ГОСТ Р ИСО 2859-1, уровень II)
# ------------------------------------------------------------------

def sampling_plan(lot_size):
    """Возвращает (кодовая буква, объём выборки, сплошной контроль).

    Кодовая буква находится бинарным поиском по верхним границам
    интервалов объёма партии: O(log T), T = 15 интервалов. Если объём
    выборки не меньше объёма партии, назначается сплошной контроль.
    """
    if lot_size < 2:
        raise QualityError("Объём партии должен быть не меньше 2 шт.")
    pos = bisect.bisect_left(LOT_UPPER_BOUNDS, lot_size)
    letter = CODE_LETTERS[pos]
    sample = SAMPLE_SIZE[letter]
    if sample >= lot_size:
        return letter, lot_size, True
    return letter, sample, False


# ------------------------------------------------------------------
# А3. Регистрация результатов проверки партии
# ------------------------------------------------------------------

def register_inspection(plant, lot_id, inspector, day, inspected,
                        defects):
    """Регистрирует результат проверки и рассчитывает долю брака.

    ``defects`` - словарь {код дефекта: число дефектных изделий};
    каждое дефектное изделие учитывается по основному дефекту.
    Сложность O(q), q - число видов дефектов в проверке.
    Возвращает запись проверки.
    """
    lot = plant["lots"].get(lot_id)
    if lot is None:
        raise QualityError(f"Партия {lot_id} не найдена")
    if lot["status"] not in INSPECTABLE:
        raise QualityError(
            f"Партия {lot_id} в статусе {lot['status']} не проверяется")
    _letter, required, full = sampling_plan(lot["size"])
    if lot["status"] == REWORK:
        required, full = lot["size"], True
    if inspected > lot["size"]:
        raise QualityError("Проверено больше изделий, чем в партии")
    if inspected < required:
        raise QualityError(
            f"Проверено {inspected} шт., требуется не менее {required}")
    defective = 0
    for code, count in defects.items():
        if code not in plant["defect_types"]:
            raise QualityError(f"Неизвестный вид дефекта {code}")
        if count < 0:
            raise QualityError("Число дефектных изделий отрицательно")
        defective += count
    if defective > inspected:
        raise QualityError("Дефектных изделий больше, чем проверено")
    record = {
        "id": plant["next_id"]["inspection"], "lot": lot_id,
        "type": lot["type"], "inspector": inspector, "date": day,
        "inspected": inspected, "defective": defective,
        "good": inspected - defective, "full": full,
        "rate": defective / inspected,
        "defects": {c: n for c, n in defects.items() if n > 0},
        "decision": None,
    }
    plant["next_id"]["inspection"] += 1
    plant["inspections"].append(record)
    return record


# ------------------------------------------------------------------
# А4. Принятие решения по партии
# ------------------------------------------------------------------

def classify(rate, allowed, after_sorting=False):
    """Решение по доле брака.

    При выборочном контроле: доля брака не выше нормы - партия
    принимается; не выше REWORK_FACTOR * норма - направляется на
    сплошную разбраковку; иначе бракуется. После сплошной разбраковки
    дефектные изделия изымаются, и партия принимается, если доля брака
    не превышает предельную (REWORK_FACTOR * норма), иначе бракуется.
    """
    limit = REWORK_FACTOR * allowed
    if after_sorting:
        return ACCEPTED if rate <= limit else REJECTED
    if rate <= allowed:
        return ACCEPTED
    if rate <= limit:
        return REWORK
    return REJECTED


def decide_lot(plant, inspection):
    """Принимает решение по партии по результату проверки.

    Принятое количество равно объёму партии за вычетом изъятых
    дефектных изделий.
    Если все партии заказа приняты, заказ получает статус
    «готов к отгрузке». Сложность O(1 + K), K - число партий заказа.
    """
    lot = plant["lots"][inspection["lot"]]
    allowed = plant["bearing_types"][lot["type"]]["allowed_rate"]
    decision = classify(inspection["rate"], allowed,
                        after_sorting=lot["status"] == REWORK)
    change_status(plant, lot["id"], decision)
    inspection["decision"] = decision
    if decision == ACCEPTED:
        lot["accepted"] = lot["size"] - inspection["defective"]
    order = plant["orders"][plant["items"][lot["item"]]["order"]]
    statuses = [plant["lots"][lid]["status"]
                for iid in order["items"]
                for lid in plant["items"][iid]["lots"]]
    if all(s == ACCEPTED for s in statuses):
        order["status"] = "ready"
    elif REJECTED in statuses:
        order["status"] = "replan"
    return decision


def ship_order(plant, order_no):
    """Отгружает заказ, все партии которого приняты."""
    order = plant["orders"].get(order_no)
    if order is None or order["status"] != "ready":
        raise QualityError(f"Заказ {order_no} не готов к отгрузке")
    for iid in order["items"]:
        for lid in plant["items"][iid]["lots"]:
            change_status(plant, lid, SHIPPED)
    order["status"] = "shipped"


# ------------------------------------------------------------------
# А5. Поиск партий с долей брака выше нормы
# ------------------------------------------------------------------

def find_problem_lots(plant, date_from, date_to, top=None):
    """Возвращает проверки за период с долей брака выше нормы.

    Результат упорядочен по убыванию отношения доли брака к норме.
    Полная сортировка - O(N log N); при заданном ``top`` используется
    куча (heapq.nlargest) - O(N log t).
    """
    rows = []
    for rec in plant["inspections"]:
        if not date_from <= rec["date"] <= date_to:
            continue
        allowed = plant["bearing_types"][rec["type"]]["allowed_rate"]
        if rec["rate"] > allowed:
            rows.append((rec["rate"] / allowed, rec["id"], rec))
    if top is not None:
        best = heapq.nlargest(top, rows, key=lambda r: (r[0], -r[1]))
    else:
        best = sorted(rows, key=lambda r: (-r[0], r[1]))
    return [{"inspection": r[2]["id"], "lot": r[2]["lot"],
             "type": r[2]["type"], "rate": r[2]["rate"],
             "excess": r[0]} for r in best]


# ------------------------------------------------------------------
# А6. Отчёт по качеству за период
# ------------------------------------------------------------------

def quality_report(plant, date_from, date_to, pareto_level=0.8):
    """Формирует отчёт по качеству за период.

    Возвращает словарь с итогами по типам подшипников и таблицей
    Парето по видам дефектов (класс A - дефекты, дающие вместе
    ``pareto_level`` брака). Сложность O(N·q + R log R).
    """
    by_type = {}
    by_defect = defaultdict(int)
    for rec in plant["inspections"]:
        if not date_from <= rec["date"] <= date_to:
            continue
        row = by_type.setdefault(rec["type"], {
            "type": rec["type"], "inspections": 0, "inspected": 0,
            "defective": 0})
        row["inspections"] += 1
        row["inspected"] += rec["inspected"]
        row["defective"] += rec["defective"]
        for code, count in rec["defects"].items():
            by_defect[code] += count
    types = []
    for code in sorted(by_type):
        row = by_type[code]
        row["rate"] = row["defective"] / row["inspected"]
        row["allowed"] = plant["bearing_types"][code]["allowed_rate"]
        types.append(row)
    total = sum(by_defect.values())
    pareto = []
    cumulative = 0
    for code, count in sorted(by_defect.items(),
                              key=lambda kv: (-kv[1], kv[0])):
        share_before = cumulative / total
        cumulative += count
        pareto.append({
            "defect": code, "name": plant["defect_types"][code],
            "count": count, "share": count / total,
            "cumulative": cumulative / total,
            "class": "A" if share_before < pareto_level else "B",
        })
    return {"types": types, "pareto": pareto, "defective": total}


# ------------------------------------------------------------------
# Демонстрационный сценарий
# ------------------------------------------------------------------

def build_demo():
    """Создаёт демонстрационное состояние с типами и дефектами."""
    plant = create_plant()
    add_bearing_type(plant, "205", "Шариковый радиальный однорядный 205",
                     4000, 0.010)
    add_bearing_type(plant, "305", "Шариковый радиальный однорядный 305",
                     3000, 0.010)
    add_bearing_type(plant, "7206", "Роликовый конический 7206",
                     2000, 0.015)
    for code, name in (("D01", "Отклонение диаметра отверстия"),
                       ("D02", "Повышенное радиальное биение"),
                       ("D03", "Прижоги и трещины после шлифования"),
                       ("D04", "Повышенный уровень вибрации"),
                       ("D05", "Коррозия и забоины на поверхности")):
        add_defect_type(plant, code, name)
    return plant


def main():
    """Выполняет демонстрационный сценарий и печатает результаты."""
    plant = build_demo()
    day0 = date(2026, 11, 2)
    items = register_order(plant, "З-1001", "ООО «Агромаш»",
                           date(2026, 11, 6), [("205", 10000),
                                               ("7206", 3000)])
    lots_205 = plan_lots(plant, items[0], "Л1", 8000, day0)
    lots_7206 = plan_lots(plant, items[1], "Л2", 2500, day0)
    print("А1:", [(plant["lots"][i]["size"], plant["lots"][i]["date"])
                  for i in lots_205 + lots_7206])
    print("А2:", sampling_plan(3334), sampling_plan(1500))
    results = {}
    data = [(lots_205[0], {"D01": 1, "D02": 1}),
            (lots_205[1], {"D02": 2, "D04": 2, "D01": 1}),
            (lots_205[2], {"D01": 1, "D03": 1}),
            (lots_7206[0], {"D04": 1}),
            (lots_7206[1], {"D03": 3, "D04": 2, "D01": 1})]
    for lot_id, defects in data:
        mark_produced(plant, lot_id)
        n = sampling_plan(plant["lots"][lot_id]["size"])[1]
        lot_date = plant["lots"][lot_id]["date"]
        rec = register_inspection(plant, lot_id, "Петрова О. В.",
                                  lot_date, n, defects)
        results[lot_id] = (round(rec["rate"] * 100, 2),
                           decide_lot(plant, rec))
    print("А3/А4:", results)
    rework_lot = lots_205[1]
    rec = register_inspection(plant, rework_lot, "Петрова О. В.",
                              date(2026, 11, 4),
                              plant["lots"][rework_lot]["size"],
                              {"D02": 14, "D04": 9, "D01": 4})
    print("А3/А4 после разбраковки:", round(rec["rate"] * 100, 2),
          decide_lot(plant, rec), plant["lots"][rework_lot]["accepted"],
          plant["orders"]["З-1001"]["status"])
    period = (date(2026, 11, 1), date(2026, 11, 30))
    print("А5:", [(r["lot"], round(r["excess"], 2))
                  for r in find_problem_lots(plant, *period)])
    report = quality_report(plant, *period)
    for row in report["types"]:
        print("А6:", row["type"], row["inspected"], row["defective"],
              f"{row['rate']:.2%}")
    for row in report["pareto"]:
        print("А6 Парето:", row["defect"], row["count"],
              f"{row['cumulative']:.1%}", row["class"])


if __name__ == "__main__":
    main()
