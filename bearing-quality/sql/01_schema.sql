-- Физическая модель данных: учёт партий подшипников и контроль качества.
-- СУБД PostgreSQL 16. Скрипт идемпотентен: схема пересоздаётся целиком.
DROP SCHEMA IF EXISTS bearing CASCADE;
CREATE SCHEMA bearing;
SET search_path TO bearing;

CREATE TYPE lot_status AS ENUM
    ('planned', 'produced', 'accepted', 'rework', 'rejected', 'shipped');
CREATE TYPE order_status AS ENUM ('registered', 'ready', 'replan', 'shipped');
CREATE TYPE inspection_kind AS ENUM ('sample', 'full');

CREATE TABLE bearing_type (
    code          varchar(20)  PRIMARY KEY,           -- обозначение по ГОСТ 3189-89
    name          varchar(200) NOT NULL,
    bore_mm       numeric(6,2) NOT NULL CHECK (bore_mm > 0),
    outer_mm      numeric(6,2) NOT NULL CHECK (outer_mm > bore_mm),
    width_mm      numeric(6,2) NOT NULL CHECK (width_mm > 0),
    max_lot       integer      NOT NULL CHECK (max_lot > 0),
    allowed_rate  numeric(5,4) NOT NULL CHECK (allowed_rate > 0 AND allowed_rate < 1)
);

CREATE TABLE customer (
    customer_id   integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          varchar(200) NOT NULL,
    inn           char(10) NOT NULL UNIQUE CHECK (inn ~ '^[0-9]{10}$')
);

CREATE TABLE production_line (
    line_code     varchar(10) PRIMARY KEY,
    name          varchar(100) NOT NULL,
    capacity_day  integer NOT NULL CHECK (capacity_day > 0)
);

CREATE TABLE employee (
    employee_id   integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name     varchar(150) NOT NULL,
    position      varchar(100) NOT NULL,
    is_inspector  boolean NOT NULL DEFAULT false
);

CREATE TABLE defect_type (
    code          varchar(10) PRIMARY KEY,
    name          varchar(200) NOT NULL,
    is_critical   boolean NOT NULL DEFAULT false
);

CREATE TABLE sales_order (
    order_id      integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_no      varchar(20) NOT NULL UNIQUE,
    customer_id   integer NOT NULL REFERENCES customer,
    order_date    date NOT NULL,
    due_date      date NOT NULL,
    status        order_status NOT NULL DEFAULT 'registered',
    CHECK (due_date >= order_date)
);

CREATE TABLE order_item (
    item_id       integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id      integer NOT NULL REFERENCES sales_order ON DELETE CASCADE,
    bearing_code  varchar(20) NOT NULL REFERENCES bearing_type,
    quantity      integer NOT NULL CHECK (quantity > 0),
    UNIQUE (order_id, bearing_code)
);

CREATE TABLE production_lot (
    lot_id        integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_no        varchar(20) NOT NULL UNIQUE,
    item_id       integer NOT NULL REFERENCES order_item,
    line_code     varchar(10) NOT NULL REFERENCES production_line,
    plan_date     date NOT NULL,
    lot_size      integer NOT NULL CHECK (lot_size >= 2),
    status        lot_status NOT NULL DEFAULT 'planned',
    accepted_qty  integer CHECK (accepted_qty BETWEEN 0 AND lot_size)
);
CREATE INDEX production_lot_line_date_idx ON production_lot (line_code, plan_date);

-- Таблица 1 ГОСТ Р ИСО 2859-1-2007 (уровень II) и объём выборки (таблица 2-А)
CREATE TABLE sampling_plan (
    code_letter   char(1) PRIMARY KEY,
    lot_from      integer NOT NULL,
    lot_to        integer,
    sample_size   integer NOT NULL CHECK (sample_size > 0)
);

CREATE TABLE inspection (
    inspection_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        integer NOT NULL REFERENCES production_lot,
    inspector_id  integer NOT NULL REFERENCES employee,
    inspected_on  date NOT NULL,
    kind          inspection_kind NOT NULL,
    inspected_qty integer NOT NULL CHECK (inspected_qty > 0),
    defective_qty integer NOT NULL DEFAULT 0 CHECK (defective_qty >= 0),
    defect_rate   numeric(7,6) GENERATED ALWAYS AS
                  (defective_qty::numeric / inspected_qty) STORED,
    decision      lot_status CHECK (decision IN ('accepted', 'rework', 'rejected')),
    CHECK (defective_qty <= inspected_qty)
);
CREATE INDEX inspection_date_idx ON inspection (inspected_on);

CREATE TABLE inspection_defect (
    inspection_id integer NOT NULL REFERENCES inspection ON DELETE CASCADE,
    defect_code   varchar(10) NOT NULL REFERENCES defect_type,
    defect_qty    integer NOT NULL CHECK (defect_qty > 0),
    PRIMARY KEY (inspection_id, defect_code)
);

CREATE TABLE shipment (
    shipment_id   integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id      integer NOT NULL UNIQUE REFERENCES sales_order,
    shipped_on    date NOT NULL,
    waybill_no    varchar(30) NOT NULL UNIQUE
);
