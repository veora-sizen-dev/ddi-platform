-- DDI v1.2 Part III (Sections 39-46): Product Owners commerce,
-- Customer Buyers cart/checkout, cross-workspace order-to-delivery.
-- Expand-only. Tenant scope on every tenant-owned table; RLS follows the
-- same fail-closed app.tenant_id contract as 0001 (see database/README.md).

CREATE TABLE IF NOT EXISTS storefronts (
  id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
  name text NOT NULL, status text NOT NULL DEFAULT 'DRAFT'
    CHECK (status IN ('DRAFT','PUBLISHED','PAUSED','ARCHIVED')),
  currency_code char(3) NOT NULL, country_code char(2) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS catalog_items (
  id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
  storefront_id uuid REFERENCES storefronts(id),
  kind text NOT NULL DEFAULT 'PRODUCT' CHECK (kind IN ('PRODUCT','SERVICE')),
  name text NOT NULL, description text,
  status text NOT NULL DEFAULT 'DRAFT'
    CHECK (status IN ('DRAFT','PUBLISHED','PAUSED','ARCHIVED')),
  price numeric(19,4) NOT NULL CHECK (price >= 0), currency_code char(3) NOT NULL,
  version integer NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS catalog_items_discovery_idx
  ON catalog_items (status, organization_id) WHERE status = 'PUBLISHED';

CREATE TABLE IF NOT EXISTS inventory_items (
  catalog_item_id uuid PRIMARY KEY REFERENCES catalog_items(id),
  tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
  quantity_on_hand integer NOT NULL DEFAULT 0 CHECK (quantity_on_hand >= 0),
  quantity_reserved integer NOT NULL DEFAULT 0
    CHECK (quantity_reserved >= 0 AND quantity_reserved <= quantity_on_hand),
  low_stock_threshold integer NOT NULL DEFAULT 5,
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- Stock changes are movements, never silent overwrites (Sec. 42.6).
CREATE TABLE IF NOT EXISTS stock_movements (
  id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
  catalog_item_id uuid NOT NULL REFERENCES catalog_items(id),
  delta integer NOT NULL CHECK (delta <> 0), reason text NOT NULL,
  actor_id uuid, correlation_id uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS stock_movements_item_idx
  ON stock_movements (catalog_item_id, created_at DESC);

CREATE TABLE IF NOT EXISTS carts (
  id uuid PRIMARY KEY, customer_user_id uuid NOT NULL,
  status text NOT NULL DEFAULT 'CART_CREATED'
    CHECK (status IN ('CART_CREATED','CHECKOUT_STARTED','CONVERTED','ABANDONED')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS cart_items (
  id uuid PRIMARY KEY, cart_id uuid NOT NULL REFERENCES carts(id),
  catalog_item_id uuid NOT NULL REFERENCES catalog_items(id),
  organization_id uuid NOT NULL, quantity integer NOT NULL CHECK (quantity > 0),
  unit_price numeric(19,4) NOT NULL, currency_code char(3) NOT NULL,
  UNIQUE (cart_id, catalog_item_id)
);

-- Commerce order is distinct from shipment and delivery job (Sec. 42.2).
CREATE TABLE IF NOT EXISTS commerce_orders (
  id uuid PRIMARY KEY, tenant_id uuid, organization_id uuid NOT NULL,
  customer_user_id uuid NOT NULL,
  status text NOT NULL DEFAULT 'ORDER_PENDING' CHECK (status IN
    ('ORDER_PENDING','ACCEPTED','PREPARING','READY_FOR_HANDOFF','HANDED_TO_CARRIER',
     'DELIVERED','REJECTED','CANCELLED','PARTIALLY_FULFILLED','RETURN_REQUESTED',
     'REFUNDED','DISPUTED')),
  total_amount numeric(19,4) NOT NULL, currency_code char(3) NOT NULL,
  delivery_address text, shipment_id uuid,
  version integer NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS commerce_orders_merchant_idx
  ON commerce_orders (organization_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS commerce_orders_customer_idx
  ON commerce_orders (customer_user_id, created_at DESC);
CREATE TABLE IF NOT EXISTS commerce_order_items (
  id uuid PRIMARY KEY, commerce_order_id uuid NOT NULL REFERENCES commerce_orders(id),
  catalog_item_id uuid NOT NULL REFERENCES catalog_items(id),
  quantity integer NOT NULL CHECK (quantity > 0),
  unit_price numeric(19,4) NOT NULL, currency_code char(3) NOT NULL
);

-- Language policy (Sec. 39.3): market locales are configuration, but the
-- application layer must exclude Hebrew ('he'/'iw') from every selector.
COMMENT ON TABLE storefronts IS 'v1.2 Part III Product Owners storefront (Sec. 42)';
