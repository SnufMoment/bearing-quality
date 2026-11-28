-- Справочники и демонстрационный сценарий (совпадает со сценарием Python и Java).
SET search_path TO bearing;

INSERT INTO bearing_type VALUES
    ('205', 'Шариковый радиальный однорядный 205', 25, 52, 15, 4000, 0.0100),
    ('305', 'Шариковый радиальный однорядный 305', 25, 62, 17, 3000, 0.0100),
    ('7206', 'Роликовый конический 7206', 30, 62, 17.25, 2000, 0.0150);
INSERT INTO defect_type VALUES
    ('D01', 'Отклонение диаметра отверстия', false),
    ('D02', 'Повышенное радиальное биение', false),
    ('D03', 'Прижоги и трещины после шлифования', true),
    ('D04', 'Повышенный уровень вибрации', false),
    ('D05', 'Коррозия и забоины на поверхности', false);
INSERT INTO sampling_plan VALUES
    ('A', 2, 8, 2), ('B', 9, 15, 3), ('C', 16, 25, 5), ('D', 26, 50, 8),
    ('E', 51, 90, 13), ('F', 91, 150, 20), ('G', 151, 280, 32), ('H', 281, 500, 50),
    ('J', 501, 1200, 80), ('K', 1201, 3200, 125), ('L', 3201, 10000, 200),
    ('M', 10001, 35000, 315), ('N', 35001, 150000, 500), ('P', 150001, 500000, 800),
    ('Q', 500001, NULL, 1250);
INSERT INTO production_line VALUES
    ('Л1', 'Линия сборки шариковых подшипников', 8000),
    ('Л2', 'Линия сборки роликовых подшипников', 2500);
INSERT INTO employee (full_name, position, is_inspector) VALUES
    ('Петрова Ольга Викторовна', 'Контролёр ОТК', true),
    ('Соколов Игорь Петрович', 'Мастер участка', false);
INSERT INTO customer (name, inn) VALUES ('ООО «Агромаш»', '7701234567');

INSERT INTO sales_order (order_no, customer_id, order_date, due_date)
    VALUES ('З-1001', 1, '2026-10-28', '2026-11-06');
INSERT INTO order_item (order_id, bearing_code, quantity) VALUES (1, '205', 10000), (1, '7206', 3000);
-- результат алгоритма А1
INSERT INTO production_lot (lot_no, item_id, line_code, plan_date, lot_size) VALUES
    ('П-0001', 1, 'Л1', '2026-11-02', 3334), ('П-0002', 1, 'Л1', '2026-11-02', 3333),
    ('П-0003', 1, 'Л1', '2026-11-03', 3333), ('П-0004', 2, 'Л2', '2026-11-02', 1500),
    ('П-0005', 2, 'Л2', '2026-11-03', 1500);
UPDATE production_lot SET status = 'produced';

-- результаты выборочного контроля (А2, А3) и решения (А4)
INSERT INTO inspection (lot_id, inspector_id, inspected_on, kind, inspected_qty) VALUES
    (1, 1, '2026-11-02', 'sample', 200), (2, 1, '2026-11-02', 'sample', 200),
    (3, 1, '2026-11-03', 'sample', 200), (4, 1, '2026-11-02', 'sample', 125),
    (5, 1, '2026-11-03', 'sample', 125);
INSERT INTO inspection_defect VALUES
    (1, 'D01', 1), (1, 'D02', 1),
    (2, 'D02', 2), (2, 'D04', 2), (2, 'D01', 1),
    (3, 'D01', 1), (3, 'D03', 1),
    (4, 'D04', 1),
    (5, 'D03', 3), (5, 'D04', 2), (5, 'D01', 1);
SELECT inspection_id, decide_lot(inspection_id) FROM inspection ORDER BY inspection_id;

-- сплошная разбраковка партии П-0002 после решения «на доработку»
INSERT INTO inspection (lot_id, inspector_id, inspected_on, kind, inspected_qty)
    VALUES (2, 1, '2026-11-04', 'full', 3333);
INSERT INTO inspection_defect VALUES (6, 'D02', 14), (6, 'D04', 9), (6, 'D01', 4);
SELECT decide_lot(6);
