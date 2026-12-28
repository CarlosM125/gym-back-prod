-- =============================================================================
-- LOPDP Ecuador (Art. 37 y 40) — Habilitar Row Level Security (RLS) en Supabase
-- Incluye TODAS las tablas base + Fases 1 a 5 del ERP (35 tablas).
-- =============================================================================
-- QUÉ HACE ESTE SCRIPT:
--   1. Activa Row Level Security (RLS) en todas las tablas de negocio en `public`.
--   2. Al NO crear políticas permisivas para los roles `anon` ni `authenticated`,
--      bloquea cualquier lectura/escritura directa a través de la API REST
--      pública (PostgREST) de Supabase usando la `anon key`.
--   3. NO afecta a producción (Spring Boot en Render): el backend conecta
--      directamente a PostgreSQL como usuario `postgres` (que hace bypass de RLS).
--   4. NOTA para `Agente/agente_gimnasio.py`: una vez activado RLS, el agente
--      local debe usar `SUPABASE_KEY=<service_role_key>` (nunca `anon key`).
--
-- CÓMO EJECUTARLO:
--   Copia y pega este script en Supabase Dashboard -> SQL Editor -> Run
--   DESPUÉS de desplegar el backend para que las tablas nuevas ya existan.
--   Es 100% idempotente y seguro de ejecutar en producción sin tiempo de inactividad.
-- =============================================================================

DO $$
DECLARE
    tbl TEXT;
    target_tables TEXT[] := ARRAY[
        -- Núcleo original
        'access_logs',
        'branches',
        'cash_close_reports',
        'customers',
        'devices',
        'kiosk_devices',
        'membership_plans',
        'membership_transactions',
        'memberships',
        'product_sales',
        'products',
        'propuestas_marketing',
        'system_accounts',
        'system_audit_logs',
        'users',
        -- Fase 1 y 4: Finanzas, Egresos, Consumos y Patrimonio del Propietario
        'expense_categories',
        'expenses',
        'recurring_expenses',
        'product_consumptions',
        'owner_equity_movements',
        -- Fase 2: Proveedores, Compras e Inventario Kardex
        'suppliers',
        'purchases',
        'purchase_items',
        'inventory_movements',
        -- Fase 3 y 3.5: Nómina, Beneficios, Préstamos, Permisos y Honorarios SRI
        'employees',
        'payroll_advances',
        'payroll_employee_loans',
        'payroll_payments',
        'payroll_settings',
        'employee_vacations',
        'payroll_employee_leaves',
        'payroll_professional_providers',
        'payroll_professional_invoices',
        -- Fase 5: Data Warehouse y Bitácora de Respaldos
        'dw_monthly_snapshots',
        'dw_backup_runs'
    ];
BEGIN
    FOREACH tbl IN ARRAY target_tables LOOP
        IF EXISTS (
            SELECT 1
            FROM information_schema.tables
            WHERE table_schema = 'public'
              AND table_name = tbl
        ) THEN
            EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY;', tbl);
            RAISE NOTICE 'RLS activado en public.%', tbl;
        END IF;
    END LOOP;
END $$;

-- Verificación: todas las tablas de negocio en `public` deben mostrar rowsecurity = true
SELECT tablename, rowsecurity
FROM pg_tables
WHERE schemaname = 'public'
ORDER BY tablename;
