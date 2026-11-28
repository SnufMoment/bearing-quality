"""Модульные тесты процедурной реализации (unittest)."""

import unittest
from datetime import date

import bearing_quality as bq

DAY = date(2026, 11, 2)


def plant_with_order(quantity=10000, code="205", due=date(2026, 11, 6)):
    """Состояние с одним заказом из одной позиции."""
    plant = bq.build_demo()
    items = bq.register_order(plant, "З-1", "ООО «Тест»", due,
                              [(code, quantity)])
    return plant, items[0]


def produced_lot(size=1000, code="205"):
    """Состояние с одной выпущенной партией заданного размера."""
    plant, item = plant_with_order(size, code)
    lot_id = bq.plan_lots(plant, item, "Л1", 10000, DAY)[0]
    bq.mark_produced(plant, lot_id)
    return plant, lot_id


class SplitAndPlanTest(unittest.TestCase):
    """А1: формирование и планирование партий."""

    def test_split_equal_sizes(self):
        self.assertEqual(bq.split_quantity(10000, 4000),
                         [3334, 3333, 3333])

    def test_split_single_lot(self):
        self.assertEqual(bq.split_quantity(500, 4000), [500])

    def test_split_exact_multiple(self):
        self.assertEqual(bq.split_quantity(8000, 4000), [4000, 4000])

    def test_plan_respects_capacity(self):
        plant, item = plant_with_order()
        lots = bq.plan_lots(plant, item, "Л1", 8000, DAY)
        days = [plant["lots"][i]["date"] for i in lots]
        self.assertEqual(days, [DAY, DAY, date(2026, 11, 3)])
        self.assertLessEqual(plant["line_load"][("Л1", DAY)], 8000)

    def test_plan_marks_late_lot(self):
        plant, item = plant_with_order(due=DAY)
        lots = bq.plan_lots(plant, item, "Л1", 4000, DAY)
        self.assertEqual([plant["lots"][i]["late"] for i in lots],
                         [False, True, True])

    def test_plan_twice_is_error(self):
        plant, item = plant_with_order()
        bq.plan_lots(plant, item, "Л1", 8000, DAY)
        with self.assertRaises(bq.QualityError):
            bq.plan_lots(plant, item, "Л1", 8000, DAY)

    def test_lot_larger_than_capacity(self):
        plant, item = plant_with_order()
        with self.assertRaises(bq.QualityError):
            bq.plan_lots(plant, item, "Л1", 3000, DAY)

    def test_order_validation(self):
        plant = bq.build_demo()
        with self.assertRaises(bq.QualityError):
            bq.register_order(plant, "З-2", "А", DAY, [("999", 10)])
        with self.assertRaises(bq.QualityError):
            bq.register_order(plant, "З-2", "А", DAY, [("205", 0)])
        self.assertNotIn("З-2", plant["orders"])


class SamplingPlanTest(unittest.TestCase):
    """А2: объём выборки по ГОСТ Р ИСО 2859-1."""

    def test_boundaries(self):
        self.assertEqual(bq.sampling_plan(500), ("H", 50, False))
        self.assertEqual(bq.sampling_plan(501), ("J", 80, False))
        self.assertEqual(bq.sampling_plan(3200), ("K", 125, False))
        self.assertEqual(bq.sampling_plan(3201), ("L", 200, False))

    def test_small_lot_full_inspection(self):
        self.assertEqual(bq.sampling_plan(2), ("A", 2, True))
        self.assertEqual(bq.sampling_plan(5), ("A", 2, False))
        self.assertEqual(bq.sampling_plan(20), ("C", 5, False))

    def test_very_large_lot(self):
        self.assertEqual(bq.sampling_plan(600000), ("Q", 1250, False))

    def test_invalid_size(self):
        with self.assertRaises(bq.QualityError):
            bq.sampling_plan(1)


class InspectionTest(unittest.TestCase):
    """А3: регистрация проверки."""

    def test_rate_and_good(self):
        plant, lot_id = produced_lot(1000)
        rec = bq.register_inspection(plant, lot_id, "К", DAY, 80,
                                     {"D01": 1, "D02": 0})
        self.assertEqual(rec["defective"], 1)
        self.assertEqual(rec["good"], 79)
        self.assertAlmostEqual(rec["rate"], 0.0125)
        self.assertEqual(rec["defects"], {"D01": 1})

    def test_sample_too_small(self):
        plant, lot_id = produced_lot(1000)
        with self.assertRaises(bq.QualityError):
            bq.register_inspection(plant, lot_id, "К", DAY, 79, {})

    def test_defective_more_than_inspected(self):
        plant, lot_id = produced_lot(10)
        with self.assertRaises(bq.QualityError):
            bq.register_inspection(plant, lot_id, "К", DAY, 10,
                                   {"D01": 6, "D02": 5})

    def test_unknown_defect(self):
        plant, lot_id = produced_lot(1000)
        with self.assertRaises(bq.QualityError):
            bq.register_inspection(plant, lot_id, "К", DAY, 80,
                                   {"X99": 1})

    def test_planned_lot_not_inspected(self):
        plant, item = plant_with_order(1000)
        lot_id = bq.plan_lots(plant, item, "Л1", 8000, DAY)[0]
        with self.assertRaises(bq.QualityError):
            bq.register_inspection(plant, lot_id, "К", DAY, 80, {})

    def test_more_than_lot_size(self):
        plant, lot_id = produced_lot(1000)
        with self.assertRaises(bq.QualityError):
            bq.register_inspection(plant, lot_id, "К", DAY, 1001, {})


class DecisionTest(unittest.TestCase):
    """А4: решение по партии и статус заказа."""

    def test_classify_boundaries(self):
        self.assertEqual(bq.classify(0.010, 0.010), bq.ACCEPTED)
        self.assertEqual(bq.classify(0.011, 0.010), bq.REWORK)
        self.assertEqual(bq.classify(0.030, 0.010), bq.REWORK)
        self.assertEqual(bq.classify(0.031, 0.010), bq.REJECTED)
        self.assertEqual(bq.classify(0.030, 0.010, True), bq.ACCEPTED)
        self.assertEqual(bq.classify(0.031, 0.010, True), bq.REJECTED)

    def test_rework_then_accept_and_ship(self):
        plant, lot_id = produced_lot(1000)
        rec = bq.register_inspection(plant, lot_id, "К", DAY, 80,
                                     {"D02": 2})
        self.assertEqual(bq.decide_lot(plant, rec), bq.REWORK)
        rec = bq.register_inspection(plant, lot_id, "К", DAY, 1000,
                                     {"D02": 12})
        self.assertEqual(bq.decide_lot(plant, rec), bq.ACCEPTED)
        self.assertEqual(plant["lots"][lot_id]["accepted"], 988)
        self.assertEqual(plant["orders"]["З-1"]["status"], "ready")
        bq.ship_order(plant, "З-1")
        self.assertEqual(plant["lots"][lot_id]["status"], bq.SHIPPED)

    def test_rework_requires_full_inspection(self):
        plant, lot_id = produced_lot(1000)
        rec = bq.register_inspection(plant, lot_id, "К", DAY, 80,
                                     {"D02": 2})
        bq.decide_lot(plant, rec)
        with self.assertRaises(bq.QualityError):
            bq.register_inspection(plant, lot_id, "К", DAY, 80, {})

    def test_rejected_lot_replans_order(self):
        plant, lot_id = produced_lot(1000)
        rec = bq.register_inspection(plant, lot_id, "К", DAY, 80,
                                     {"D03": 3})
        self.assertEqual(bq.decide_lot(plant, rec), bq.REJECTED)
        self.assertEqual(plant["orders"]["З-1"]["status"], "replan")
        with self.assertRaises(bq.QualityError):
            bq.ship_order(plant, "З-1")

    def test_invalid_transition(self):
        plant, lot_id = produced_lot(1000)
        with self.assertRaises(bq.QualityError):
            bq.change_status(plant, lot_id, bq.SHIPPED)


class ReportsTest(unittest.TestCase):
    """А5 и А6: поиск проблемных партий и отчёт по качеству."""

    def setUp(self):
        self.plant = bq.build_demo()
        items = bq.register_order(self.plant, "З-1", "А",
                                  date(2026, 11, 30),
                                  [("205", 3000), ("7206", 1000)])
        self.lots = []
        for item, defects in ((items[0], {"D01": 3, "D02": 1}),
                              (items[1], {"D04": 1})):
            lot_id = bq.plan_lots(self.plant, item, "Л1", 10000, DAY)[0]
            bq.mark_produced(self.plant, lot_id)
            n = bq.sampling_plan(self.plant["lots"][lot_id]["size"])[1]
            rec = bq.register_inspection(self.plant, lot_id, "К", DAY,
                                         n, defects)
            bq.decide_lot(self.plant, rec)
            self.lots.append(lot_id)

    def test_problem_lots_sorted(self):
        rows = bq.find_problem_lots(self.plant, DAY, DAY)
        self.assertEqual([r["lot"] for r in rows], [self.lots[0]])
        self.assertAlmostEqual(rows[0]["excess"], 3.2)

    def test_problem_lots_period_filter(self):
        rows = bq.find_problem_lots(self.plant, date(2026, 12, 1),
                                    date(2026, 12, 31))
        self.assertEqual(rows, [])

    def test_problem_lots_top(self):
        rows = bq.find_problem_lots(self.plant, DAY, DAY, top=1)
        self.assertEqual(len(rows), 1)

    def test_report_totals_and_pareto(self):
        report = bq.quality_report(self.plant, DAY, DAY)
        self.assertEqual([(r["type"], r["inspected"], r["defective"])
                          for r in report["types"]],
                         [("205", 125, 4), ("7206", 80, 1)])
        self.assertEqual([(p["defect"], p["count"], p["class"])
                          for p in report["pareto"]],
                         [("D01", 3, "A"), ("D02", 1, "A"),
                          ("D04", 1, "B")])
        self.assertAlmostEqual(report["pareto"][-1]["cumulative"], 1.0)


if __name__ == "__main__":
    unittest.main(verbosity=2)
