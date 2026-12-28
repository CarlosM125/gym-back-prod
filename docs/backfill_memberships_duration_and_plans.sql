-- =============================================================================
-- Script seguro e idempotente para corregir duraciones de planes legacy
-- y completar plan_id / entries_used en membresías históricas SIN dañar
-- trazabilidad (no altera start_date, end_date, status, pagos ni accesos).
-- =============================================================================

-- 0. Diagnóstico previo (solo lectura)
SELECT id, name, duration_days, duration_months, duration_unit, max_entries, price_amount, is_active
FROM membership_plans
ORDER BY id;

SELECT
    COUNT(*) AS total_memberships,
    COUNT(plan_id) AS memberships_with_plan,
    COUNT(*) - COUNT(plan_id) AS memberships_missing_plan
FROM memberships;

BEGIN;

-- 1. Normalizar membership_plans históricos donde duration_unit o duration_months son NULL
--    a) Si ya tienen duration_months > 0 -> unit = 'MONTHS'
UPDATE membership_plans
SET
    duration_unit = 'MONTHS',
    duration_days = COALESCE(NULLIF(duration_days, 0), duration_months * 30)
WHERE duration_unit IS NULL
  AND duration_months IS NOT NULL
  AND duration_months > 0;

--    b) Si solo tienen duration_days múltiplo exacto de 30 (ej. 30, 60, 90, 180, 360) -> MONTHS
UPDATE membership_plans
SET
    duration_unit = 'MONTHS',
    duration_months = duration_days / 30
WHERE (duration_unit IS NULL OR duration_months IS NULL)
  AND duration_days IS NOT NULL
  AND duration_days > 0
  AND duration_days % 30 = 0;

--    c) Si tienen duration_days NO múltiplo de 30 (ej. 1 día, 7 días, 15 días, 365 días) -> DAYS
UPDATE membership_plans
SET
    duration_unit = 'DAYS',
    duration_months = GREATEST(1, ROUND(duration_days / 30.0)::int)
WHERE (duration_unit IS NULL OR duration_months IS NULL)
  AND duration_days IS NOT NULL
  AND duration_days > 0
  AND duration_days % 30 <> 0;

--    d) Resguardo final para cualquier fila sin días ni meses
UPDATE membership_plans
SET
    duration_unit = COALESCE(duration_unit, 'MONTHS'),
    duration_months = COALESCE(duration_months, 1),
    duration_days = COALESCE(NULLIF(duration_days, 0), 30)
WHERE duration_unit IS NULL OR duration_months IS NULL OR duration_days IS NULL;

-- 2. Completar entries_used = 0 en membresías antiguas que tengan NULL
UPDATE memberships
SET entries_used = 0
WHERE entries_used IS NULL;

-- 3. Vincular memberships.plan_id SOLO donde esté NULL usando la transacción más cercana
--    en fecha del mismo cliente (preserva intactos start_date, end_date, status y transacciones).
UPDATE memberships m
SET plan_id = matched.plan_id
FROM (
    SELECT DISTINCT ON (m2.id)
        m2.id AS membership_id,
        t.plan_id
    FROM memberships m2
    JOIN membership_transactions t
      ON t.customer_id = m2.customer_id
     AND t.plan_id IS NOT NULL
    WHERE m2.plan_id IS NULL
    ORDER BY m2.id,
             ABS(COALESCE(t.transaction_date::date, CURRENT_DATE) - COALESCE(m2.start_date, CURRENT_DATE)),
             t.transaction_date DESC
) matched
WHERE m.id = matched.membership_id
  AND m.plan_id IS NULL;

COMMIT;

-- 4. Verificación posterior (solo lectura)
SELECT id, name, duration_days, duration_months, duration_unit, max_entries, price_amount, is_active
FROM membership_plans
ORDER BY id;

SELECT
    COUNT(*) AS total_memberships,
    COUNT(plan_id) AS memberships_with_plan,
    COUNT(*) - COUNT(plan_id) AS memberships_missing_plan
FROM memberships;
