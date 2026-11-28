-- Сценарии проверки ограничений и бизнес-правил базы данных.
-- Каждый негативный сценарий должен завершиться ожидаемой ошибкой.
SET search_path TO bearing;
\set ON_ERROR_STOP off
\echo 'С1. Результаты алгоритмов А4-А6 на демонстрационных данных'
SELECT lot_no, lot_size, status, accepted_qty FROM production_lot ORDER BY lot_id;
SELECT order_no, status FROM sales_order;
SELECT * FROM v_problem_lots ORDER BY excess DESC;
SELECT * FROM quality_by_type('2026-11-01', '2026-11-30');
SELECT * FROM defect_pareto('2026-11-01', '2026-11-30');

\echo 'С2. Брак больше проверенного (ожидается ошибка CHECK)'
INSERT INTO inspection_defect VALUES (4, 'D01', 200);

\echo 'С3. Выборка меньше требуемой по ГОСТ Р ИСО 2859-1 (ожидается ошибка)'
INSERT INTO production_lot (lot_no, item_id, line_code, plan_date, lot_size, status)
    VALUES ('П-0101', 1, 'Л1', '2026-11-10', 1000, 'planned');
UPDATE production_lot SET status = 'produced' WHERE lot_no = 'П-0101';
INSERT INTO inspection (lot_id, inspector_id, inspected_on, kind, inspected_qty)
    SELECT lot_id, 1, '2026-11-10', 'sample', 79 FROM production_lot WHERE lot_no = 'П-0101';

\echo 'С4. Проверка забракованной партии (ожидается ошибка)'
INSERT INTO inspection (lot_id, inspector_id, inspected_on, kind, inspected_qty)
    VALUES (5, 1, '2026-11-05', 'full', 1500);

\echo 'С5. Недопустимый переход статуса rejected -> shipped (ожидается ошибка)'
UPDATE production_lot SET status = 'shipped' WHERE lot_id = 5;

\echo 'С6. Превышение мощности участка Л1 (ожидается ошибка)'
INSERT INTO production_lot (lot_no, item_id, line_code, plan_date, lot_size)
    VALUES ('П-0102', 1, 'Л1', '2026-11-02', 2000);

\echo 'С7. Проверку вносит сотрудник, не являющийся контролёром (ожидается ошибка)'
INSERT INTO inspection (lot_id, inspector_id, inspected_on, kind, inspected_qty)
    SELECT lot_id, 2, '2026-11-10', 'sample', 80 FROM production_lot WHERE lot_no = 'П-0101';

\echo 'С8. Отгрузка заказа с забракованной партией (ожидается ошибка)'
INSERT INTO shipment (order_id, shipped_on, waybill_no) VALUES (1, '2026-11-06', 'ТН-1');

\echo 'С9. Повторное решение по проверке (ожидается ошибка)'
SELECT decide_lot(1);

\echo 'С10. Позитивный сценарий: заказ из одной принятой партии отгружается'
INSERT INTO sales_order (order_no, customer_id, order_date, due_date)
    VALUES ('З-1002', 1, '2026-11-09', '2026-11-20');
INSERT INTO order_item (order_id, bearing_code, quantity) VALUES (2, '305', 1000);
INSERT INTO production_lot (lot_no, item_id, line_code, plan_date, lot_size)
    VALUES ('П-0201', 3, 'Л1', '2026-11-11', 1000);
UPDATE production_lot SET status = 'produced' WHERE lot_no = 'П-0201';
INSERT INTO inspection (lot_id, inspector_id, inspected_on, kind, inspected_qty)
    SELECT lot_id, 1, '2026-11-11', 'sample', 80 FROM production_lot WHERE lot_no = 'П-0201';
SELECT decide_lot(max(inspection_id)) FROM inspection;
INSERT INTO shipment (order_id, shipped_on, waybill_no) VALUES (2, '2026-11-12', 'ТН-2');
SELECT so.order_no, so.status, pl.lot_no, pl.status, pl.accepted_qty
  FROM sales_order so JOIN order_item oi USING (order_id) JOIN production_lot pl USING (item_id)
 WHERE so.order_no = 'З-1002';
