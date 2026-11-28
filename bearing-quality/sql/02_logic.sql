-- Бизнес-правила на уровне СУБД: функции, триггеры, представления.
SET search_path TO bearing;

-- Допустимые переходы статуса партии (тот же автомат, что в Python и Java)
CREATE FUNCTION lot_transition_allowed(old_s lot_status, new_s lot_status)
RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
    SELECT (old_s, new_s) IN (
        ('planned'::lot_status, 'produced'::lot_status),
        ('produced', 'accepted'), ('produced', 'rework'), ('produced', 'rejected'),
        ('rework', 'accepted'), ('rework', 'rejected'),
        ('accepted', 'shipped'))
$$;

CREATE FUNCTION trg_lot_status() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status <> OLD.status AND NOT lot_transition_allowed(OLD.status, NEW.status) THEN
        RAISE EXCEPTION 'Переход % -> % недопустим для партии %',
            OLD.status, NEW.status, OLD.lot_no USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER lot_status_check BEFORE UPDATE OF status ON production_lot
    FOR EACH ROW EXECUTE FUNCTION trg_lot_status();

-- Мощность участка в день не превышается (алгоритм А1)
CREATE FUNCTION trg_line_capacity() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    used integer;
    cap  integer;
BEGIN
    SELECT capacity_day INTO cap FROM production_line WHERE line_code = NEW.line_code;
    SELECT COALESCE(SUM(lot_size), 0) INTO used FROM production_lot
     WHERE line_code = NEW.line_code AND plan_date = NEW.plan_date AND lot_id <> NEW.lot_id;
    IF used + NEW.lot_size > cap THEN
        RAISE EXCEPTION 'Мощность участка % на % превышена: % + % > %',
            NEW.line_code, NEW.plan_date, used, NEW.lot_size, cap
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER lot_capacity_check BEFORE INSERT OR UPDATE OF lot_size, plan_date, line_code
    ON production_lot FOR EACH ROW EXECUTE FUNCTION trg_line_capacity();

-- Объём выборки по ГОСТ Р ИСО 2859-1 (алгоритм А2)
CREATE FUNCTION required_sample(p_lot_size integer)
RETURNS integer LANGUAGE sql STABLE AS $$
    SELECT LEAST(sample_size, p_lot_size) FROM sampling_plan
     WHERE p_lot_size >= lot_from AND (lot_to IS NULL OR p_lot_size <= lot_to)
$$;

-- Проверка допустима только для выпущенной партии или партии на доработке;
-- объём контроля не меньше требуемого (алгоритм А3)
CREATE FUNCTION trg_inspection_check() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    lot  production_lot%ROWTYPE;
    need integer;
BEGIN
    SELECT * INTO lot FROM production_lot WHERE lot_id = NEW.lot_id;
    IF lot.status NOT IN ('produced', 'rework') THEN
        RAISE EXCEPTION 'Партия % в статусе % не проверяется', lot.lot_no, lot.status
            USING ERRCODE = 'check_violation';
    END IF;
    IF NOT (SELECT is_inspector FROM employee WHERE employee_id = NEW.inspector_id) THEN
        RAISE EXCEPTION 'Сотрудник % не является контролёром ОТК', NEW.inspector_id
            USING ERRCODE = 'check_violation';
    END IF;
    NEW.kind := CASE WHEN lot.status = 'rework' THEN 'full' ELSE 'sample' END;
    IF NEW.inspected_qty > lot.lot_size THEN
        RAISE EXCEPTION 'Проверено % шт. при объёме партии %', NEW.inspected_qty, lot.lot_size
            USING ERRCODE = 'check_violation';
    END IF;
    need := CASE NEW.kind WHEN 'full' THEN lot.lot_size
                          ELSE required_sample(lot.lot_size) END;
    IF NEW.inspected_qty < need THEN
        RAISE EXCEPTION 'Проверено % шт., требуется не менее %', NEW.inspected_qty, need
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER inspection_check BEFORE INSERT ON inspection
    FOR EACH ROW EXECUTE FUNCTION trg_inspection_check();

-- Число дефектных изделий проверки = сумма по видам дефектов
CREATE FUNCTION trg_defect_total() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    insp_id integer := COALESCE(NEW.inspection_id, OLD.inspection_id);
    total   integer;
BEGIN
    SELECT COALESCE(SUM(defect_qty), 0) INTO total
      FROM inspection_defect WHERE inspection_id = insp_id;
    UPDATE inspection SET defective_qty = total WHERE inspection_id = insp_id;
    RETURN NULL;
END $$;
CREATE TRIGGER defect_total AFTER INSERT OR UPDATE OR DELETE ON inspection_defect
    FOR EACH ROW EXECUTE FUNCTION trg_defect_total();

-- Решение по партии (алгоритм А4); REWORK_FACTOR = 3
CREATE FUNCTION decide_lot(p_inspection_id integer)
RETURNS lot_status LANGUAGE plpgsql AS $$
DECLARE
    ins  inspection%ROWTYPE;
    norm numeric;
    res  lot_status;
    ord  integer;
BEGIN
    SELECT * INTO ins FROM inspection WHERE inspection_id = p_inspection_id FOR UPDATE;
    IF ins.decision IS NOT NULL THEN
        RAISE EXCEPTION 'По проверке % решение уже принято', p_inspection_id;
    END IF;
    SELECT bt.allowed_rate, oi.order_id INTO norm, ord
      FROM production_lot pl JOIN order_item oi USING (item_id)
      JOIN bearing_type bt ON bt.code = oi.bearing_code
     WHERE pl.lot_id = ins.lot_id;
    res := CASE
        WHEN ins.kind = 'full' AND ins.defect_rate <= 3 * norm THEN 'accepted'
        WHEN ins.kind = 'full' THEN 'rejected'
        WHEN ins.defect_rate <= norm THEN 'accepted'
        WHEN ins.defect_rate <= 3 * norm THEN 'rework'
        ELSE 'rejected' END;
    UPDATE inspection SET decision = res WHERE inspection_id = p_inspection_id;
    UPDATE production_lot
       SET status = res,
           accepted_qty = CASE WHEN res = 'accepted' THEN lot_size - ins.defective_qty END
     WHERE lot_id = ins.lot_id;
    UPDATE sales_order so SET status = CASE
        WHEN bool_and_all THEN 'ready'::order_status
        WHEN any_rejected THEN 'replan'::order_status ELSE so.status END
      FROM (SELECT bool_and(pl.status = 'accepted') AS bool_and_all,
                   bool_or(pl.status = 'rejected') AS any_rejected
              FROM production_lot pl JOIN order_item oi USING (item_id)
             WHERE oi.order_id = ord) s
     WHERE so.order_id = ord;
    RETURN res;
END $$;

-- Отгрузка возможна только для заказа со статусом ready
CREATE FUNCTION trg_shipment_check() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (SELECT status FROM sales_order WHERE order_id = NEW.order_id) <> 'ready' THEN
        RAISE EXCEPTION 'Заказ % не готов к отгрузке', NEW.order_id
            USING ERRCODE = 'check_violation';
    END IF;
    UPDATE production_lot SET status = 'shipped'
     WHERE item_id IN (SELECT item_id FROM order_item WHERE order_id = NEW.order_id);
    UPDATE sales_order SET status = 'shipped' WHERE order_id = NEW.order_id;
    RETURN NEW;
END $$;
CREATE TRIGGER shipment_check BEFORE INSERT ON shipment
    FOR EACH ROW EXECUTE FUNCTION trg_shipment_check();

-- А5: проверки с долей брака выше нормы
CREATE VIEW v_problem_lots AS
SELECT i.inspection_id, pl.lot_no, oi.bearing_code, i.inspected_on,
       round(i.defect_rate * 100, 2) AS rate_pct,
       round(i.defect_rate / bt.allowed_rate, 2) AS excess
  FROM inspection i
  JOIN production_lot pl USING (lot_id)
  JOIN order_item oi USING (item_id)
  JOIN bearing_type bt ON bt.code = oi.bearing_code
 WHERE i.defect_rate > bt.allowed_rate;

-- А6: итоги по типам подшипников и таблица Парето за период
CREATE FUNCTION quality_by_type(p_from date, p_to date)
RETURNS TABLE (bearing_code varchar, inspections bigint, inspected bigint,
               defective bigint, rate_pct numeric, allowed_pct numeric)
LANGUAGE sql STABLE AS $$
    SELECT oi.bearing_code, count(*), sum(i.inspected_qty), sum(i.defective_qty),
           round(100.0 * sum(i.defective_qty) / sum(i.inspected_qty), 2),
           round(100 * bt.allowed_rate, 2)
      FROM inspection i JOIN production_lot pl USING (lot_id)
      JOIN order_item oi USING (item_id) JOIN bearing_type bt ON bt.code = oi.bearing_code
     WHERE i.inspected_on BETWEEN p_from AND p_to
     GROUP BY oi.bearing_code, bt.allowed_rate ORDER BY oi.bearing_code
$$;

CREATE FUNCTION defect_pareto(p_from date, p_to date, p_level numeric DEFAULT 0.8)
RETURNS TABLE (defect_code varchar, defect_name varchar, qty bigint,
               cumulative_pct numeric, pareto_class char)
LANGUAGE sql STABLE AS $$
    WITH d AS (
        SELECT idf.defect_code, dt.name, sum(idf.defect_qty) AS qty
          FROM inspection_defect idf
          JOIN inspection i USING (inspection_id)
          JOIN defect_type dt ON dt.code = idf.defect_code
         WHERE i.inspected_on BETWEEN p_from AND p_to
         GROUP BY idf.defect_code, dt.name),
    c AS (
        SELECT d.*, sum(qty) OVER (ORDER BY qty DESC, defect_code) AS cum,
               sum(qty) OVER () AS total FROM d)
    SELECT defect_code, name, qty, round(100.0 * cum / total, 1),
           CASE WHEN (cum - qty)::numeric / total < p_level THEN 'A' ELSE 'B' END
      FROM c ORDER BY qty DESC, defect_code
$$;
