-- DDI cross-workspace increment (v1.1 + v1.2 Part III Sec. 41-44):
-- driver earnings, vehicle inspections, incidents, customer addresses /
-- support / reviews / refunds, promotions, merchant settlements.
-- Expand-only. Tenant scope on every tenant-owned table; RLS follows the
-- same fail-closed app.tenant_id contract as 0001 (see database/README.md).
-- Money is numeric(19,4); API exposes decimal strings.

CREATE TABLE IF NOT EXISTS driver_earnings (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  driver_id uuid NOT NULL, driver_user_id uuid NOT NULL,
  delivery_job_id uuid NOT NULL UNIQUE, assignment_id uuid, shipment_id uuid,
  gross_amount numeric(19,4) NOT NULL, rate_percent integer NOT NULL
    CHECK (rate_percent BETWEEN 0 AND 100),
  amount numeric(19,4) NOT NULL, currency_code char(3) NOT NULL,
  status text NOT NULL DEFAULT 'PENDING_PAYOUT'
    CHECK (status IN ('PENDING_PAYOUT','PAID','REVERSED')),
  payout_status text NOT NULL DEFAULT 'PENDING'
    CHECK (payout_status IN ('PENDING','PAID','FAILED')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS driver_earnings_driver_idx
  ON driver_earnings (driver_id, created_at DESC);

CREATE TABLE IF NOT EXISTS vehicle_inspections (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  driver_id uuid NOT NULL, vehicle_id uuid NOT NULL,
  checklist jsonb NOT NULL DEFAULT '{}'::jsonb,
  defects jsonb NOT NULL DEFAULT '[]'::jsonb,
  result text NOT NULL CHECK (result IN ('PASSED','PASSED_WITH_DEFECTS','FAILED')),
  odometer_km numeric(12,1),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS vehicle_inspections_vehicle_idx
  ON vehicle_inspections (vehicle_id, created_at DESC);
-- Critical-defect inspections set vehicles.status = 'BLOCKED' in the
-- application transaction; dispatch eligibility excludes BLOCKED vehicles.

CREATE TABLE IF NOT EXISTS incidents (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  assignment_id uuid NOT NULL, delivery_job_id uuid, driver_id uuid NOT NULL,
  type text NOT NULL, severity text NOT NULL DEFAULT 'MEDIUM'
    CHECK (severity IN ('LOW','MEDIUM','HIGH','CRITICAL')),
  description text NOT NULL,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS incidents_org_idx ON incidents (organization_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS saved_addresses (
  id uuid PRIMARY KEY, customer_user_id uuid NOT NULL,
  label text NOT NULL DEFAULT 'Home', line text NOT NULL, city text NOT NULL,
  country_code char(2) NOT NULL DEFAULT 'DZ', is_default boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS saved_addresses_one_default_idx
  ON saved_addresses (customer_user_id) WHERE is_default;

CREATE TABLE IF NOT EXISTS support_cases (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid,
  customer_user_id uuid NOT NULL, order_id uuid NOT NULL,
  order_kind text NOT NULL CHECK (order_kind IN ('COMMERCE','LOGISTICS')),
  subject text NOT NULL, message text NOT NULL,
  status text NOT NULL DEFAULT 'OPEN'
    CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
  version integer NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS support_cases_customer_idx
  ON support_cases (customer_user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS reviews (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid,
  customer_user_id uuid NOT NULL, order_id uuid NOT NULL,
  rating integer NOT NULL CHECK (rating BETWEEN 1 AND 5),
  comment text NOT NULL DEFAULT '',
  status text NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('PUBLISHED','HIDDEN','REMOVED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (customer_user_id, order_id)
);

CREATE TABLE IF NOT EXISTS refund_requests (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  order_id uuid NOT NULL, customer_user_id uuid NOT NULL,
  amount numeric(19,4) NOT NULL CHECK (amount > 0), currency_code char(3) NOT NULL,
  reason text NOT NULL DEFAULT '',
  status text NOT NULL DEFAULT 'REQUESTED'
    CHECK (status IN ('REQUESTED','APPROVED','REJECTED')),
  order_status_before text, decided_by uuid, decided_at timestamptz,
  version integer NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS refund_requests_one_open_idx
  ON refund_requests (order_id) WHERE status = 'REQUESTED';
CREATE INDEX IF NOT EXISTS refund_requests_org_idx
  ON refund_requests (organization_id, status, created_at DESC);

-- Immutable ledger-style corrections (Sec. 42.7); provider moves the money.
CREATE TABLE IF NOT EXISTS ledger_adjustments (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  type text NOT NULL CHECK (type IN ('REFUND','FEE','PAYOUT','CORRECTION')),
  order_id uuid, refund_request_id uuid REFERENCES refund_requests(id),
  customer_user_id uuid, amount numeric(19,4) NOT NULL, currency_code char(3) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS coupons (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  code text NOT NULL, percent_off integer NOT NULL CHECK (percent_off BETWEEN 1 AND 90),
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','PAUSED','EXPIRED')),
  redemptions integer NOT NULL DEFAULT 0, max_redemptions integer,
  expires_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (organization_id, code)
);

-- Commerce order discount columns recorded at checkout (Sec. 42.1/43.6).
ALTER TABLE commerce_orders ADD COLUMN IF NOT EXISTS subtotal_amount numeric(19,4);
ALTER TABLE commerce_orders ADD COLUMN IF NOT EXISTS discount_amount numeric(19,4) NOT NULL DEFAULT 0;
ALTER TABLE commerce_orders ADD COLUMN IF NOT EXISTS coupon_id uuid REFERENCES coupons(id);
ALTER TABLE commerce_orders ADD COLUMN IF NOT EXISTS coupon_code text;

-- Merchant settlement projection: fulfilled/delivered orders, 10% platform
-- fee. Production fee rate is contract/market configuration (Sec. 42.7).
CREATE OR REPLACE VIEW merchant_settlements AS
SELECT o.organization_id, o.id AS order_id, o.status,
       o.total_amount AS gross_amount,
       round(o.total_amount * 0.10, 4) AS platform_fee,
       o.total_amount - round(o.total_amount * 0.10, 4) AS net_amount,
       o.currency_code, o.created_at
FROM commerce_orders o
WHERE o.status IN ('HANDED_TO_CARRIER', 'DELIVERED');
