-- DDI migration 0001: core vertical slice (spec Sections 8, 32.2-32.5, 32.7)
-- Expand-only / additive (Section 32.8). No DROP, no destructive ALTER.
-- Rollback: roll-forward preferred; in a pre-production empty DB this file may be
-- reverted by dropping schema public objects created here. Never roll back in prod
-- without a verified backup point and an ADR (32.8 rule 7).
-- Money: numeric(19,4) per Section 32.2 (Section 8.1 said numeric(20,4); Part II
-- value adopted, discrepancy flagged for ADR-009 approval). Never float for money.
-- IDs: uuid, app-generated UUIDv7 recommended (32.1); gen_random_uuid() default is a
-- safety net only. Timestamps: timestamptz UTC. Statuses: constrained text (32.2).
-- Tenant scoping: tenant_id on every tenant-owned table (32.2/30.4); repositories
-- must require a tenant context AND RLS below is defense-in-depth, not a substitute
-- for application authorization (Section 7). App DB role must be non-superuser and
-- must NOT have BYPASSRLS; break-glass uses a separate audited role (30.4).
-- Per-request session settings expected from the API (set LOCAL inside the txn):
--   SET LOCAL app.tenant_id = '<uuid>';  SET LOCAL app.user_id = '<uuid>';
-- Missing app.tenant_id => tenant policies match no rows (fail closed).

BEGIN;

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS btree_gist; -- driver_availability exclusion constraint

-- ---------- shared functions ----------
CREATE OR REPLACE FUNCTION ddi_set_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN NEW.updated_at := now(); RETURN NEW; END $$;

CREATE OR REPLACE FUNCTION ddi_reject_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'append-only table %: % rejected', TG_TABLE_NAME, TG_OP
  USING ERRCODE = 'raise_exception'; END $$;

-- Monthly range partitions for tracking/audit (32.7). Automated by ops job in prod;
-- a missing future partition must page (32.7). Default partition is a safety net:
-- rows landing there indicate the partition job failed and must be moved out before
-- old partitions can be detached/archived.
CREATE OR REPLACE FUNCTION ddi_ensure_monthly_partitions(p_table text, p_from date, p_months int)
RETURNS void LANGUAGE plpgsql AS $$
DECLARE d date := date_trunc('month', p_from)::date; i int; part text;
BEGIN
  FOR i IN 0 .. p_months - 1 LOOP
    part := format('%s_%s', p_table, to_char(d + (i || ' months')::interval, 'YYYY_MM'));
    EXECUTE format('CREATE TABLE IF NOT EXISTS %I PARTITION OF %I FOR VALUES FROM (%L) TO (%L)',
      part, p_table, d + (i || ' months')::interval, d + ((i + 1) || ' months')::interval);
  END LOOP;
END $$;

-- ---------- tenancy & identity ----------
CREATE TABLE tenants (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  slug text NOT NULL UNIQUE CHECK (slug ~ '^[a-z0-9][a-z0-9-]{1,62}$'),
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','CLOSED')),
  market_code text, data_region text,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE users (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email text, phone text,
  email_verified_at timestamptz, phone_verified_at timestamptz,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','DELETION_PENDING','DELETED')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
-- Unique only for verified identifiers (8.4); normalization done by app (lower/trim, E.164).
CREATE UNIQUE INDEX users_email_verified_uq ON users (lower(email)) WHERE email IS NOT NULL AND email_verified_at IS NOT NULL;
CREATE UNIQUE INDEX users_phone_verified_uq ON users (phone) WHERE phone IS NOT NULL AND phone_verified_at IS NOT NULL;
CREATE TABLE user_profiles (
  user_id uuid PRIMARY KEY REFERENCES users(id),
  display_name text, locale text NOT NULL DEFAULT 'en', timezone text NOT NULL DEFAULT 'UTC',
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE auth_identities (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES users(id), provider text NOT NULL, subject text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider, subject)
);
CREATE TABLE sessions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES users(id), device_id uuid, -- FK added in 0002 (devices)
  refresh_token_hash text NOT NULL, family_id uuid NOT NULL DEFAULT gen_random_uuid(),
  expires_at timestamptz NOT NULL, revoked_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX sessions_user_idx ON sessions (user_id, expires_at DESC);
CREATE TABLE organizations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL UNIQUE REFERENCES tenants(id),
  type text NOT NULL CHECK (type IN ('PROVIDER','CUSTOMER','PLATFORM','PARTNER')),
  legal_name text NOT NULL, display_name text NOT NULL,
  status text NOT NULL DEFAULT 'PENDING_VERIFICATION'
    CHECK (status IN ('PENDING_VERIFICATION','ACTIVE','SUSPENDED','CLOSED')),
  country_code char(2) NOT NULL, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (id, tenant_id)
);
CREATE TABLE branches (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  organization_id uuid NOT NULL, parent_branch_id uuid,
  name text NOT NULL, status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','CLOSED')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (id, organization_id),
  FOREIGN KEY (organization_id, tenant_id) REFERENCES organizations(id, tenant_id),
  -- parent must belong to same organization (8.2)
  FOREIGN KEY (parent_branch_id, organization_id) REFERENCES branches(id, organization_id)
);
CREATE TABLE addresses (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), -- null = individual customer's own address
  owner_user_id uuid REFERENCES users(id), organization_id uuid REFERENCES organizations(id),
  country_code char(2) NOT NULL, formatted_address text NOT NULL,
  geo_point geography(Point,4326), created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (owner_user_id IS NOT NULL OR organization_id IS NOT NULL)
);
CREATE INDEX addresses_geo_gist ON addresses USING gist (geo_point);
CREATE TABLE contacts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), owner_user_id uuid REFERENCES users(id),
  organization_id uuid REFERENCES organizations(id),
  name text NOT NULL, phone text, email text, contact_type text NOT NULL DEFAULT 'GENERAL',
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE operational_locations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), organization_id uuid NOT NULL,
  branch_id uuid, address_id uuid REFERENCES addresses(id),
  geo_point geography(Point,4326), name text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (organization_id, tenant_id) REFERENCES organizations(id, tenant_id)
);
CREATE TABLE organization_memberships (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), organization_id uuid NOT NULL,
  user_id uuid NOT NULL REFERENCES users(id),
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('INVITED','ACTIVE','SUSPENDED','REMOVED')),
  joined_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (organization_id, tenant_id) REFERENCES organizations(id, tenant_id)
);
CREATE UNIQUE INDEX memberships_active_uq ON organization_memberships (organization_id, user_id)
  WHERE status IN ('INVITED','ACTIVE'); -- 8.4
CREATE TABLE roles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), organization_id uuid REFERENCES organizations(id),
  key text NOT NULL, name text NOT NULL, is_system boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (is_system OR organization_id IS NOT NULL)
);
CREATE UNIQUE INDEX roles_system_key_uq ON roles (key) WHERE is_system;
CREATE UNIQUE INDEX roles_org_key_uq ON roles (organization_id, key) WHERE organization_id IS NOT NULL;
CREATE TABLE permissions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), key text NOT NULL UNIQUE, description text NOT NULL DEFAULT ''
);
CREATE TABLE role_permissions (
  role_id uuid NOT NULL REFERENCES roles(id), permission_id uuid NOT NULL REFERENCES permissions(id),
  PRIMARY KEY (role_id, permission_id)
);
CREATE TABLE membership_roles (
  membership_id uuid NOT NULL REFERENCES organization_memberships(id),
  role_id uuid NOT NULL REFERENCES roles(id),
  scope_type text NOT NULL DEFAULT 'ORGANIZATION' CHECK (scope_type IN ('ORGANIZATION','BRANCH','TEAM')),
  scope_id uuid
);
CREATE UNIQUE INDEX membership_roles_uq ON membership_roles
  (membership_id, role_id, scope_type, coalesce(scope_id, '00000000-0000-0000-0000-000000000000'::uuid));
CREATE TABLE invitations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), organization_id uuid NOT NULL,
  email text NOT NULL, role_id uuid REFERENCES roles(id), token_hash text NOT NULL,
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','EXPIRED','REVOKED')),
  expires_at timestamptz NOT NULL, accepted_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (organization_id, tenant_id) REFERENCES organizations(id, tenant_id)
);
CREATE UNIQUE INDEX invitations_pending_uq ON invitations (organization_id, lower(email))
  WHERE status = 'PENDING'; -- DBR-004

-- ---------- documents (needed by cargo/driver/vehicle links) ----------
CREATE TABLE documents (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id),
  owner_user_id uuid REFERENCES users(id), organization_id uuid REFERENCES organizations(id),
  storage_key text NOT NULL, mime_type text NOT NULL, size_bytes bigint NOT NULL CHECK (size_bytes >= 0),
  checksum_sha256 text NOT NULL,
  status text NOT NULL DEFAULT 'UPLOADED'
    CHECK (status IN ('UPLOAD_PENDING','UPLOADED','SCANNING','AVAILABLE','QUARANTINED','REJECTED','EXPIRED')),
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (storage_key)
);
CREATE INDEX documents_owner_status_idx ON documents (organization_id, status);
CREATE INDEX documents_checksum_idx ON documents (checksum_sha256);
CREATE TABLE document_reviews (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), document_id uuid NOT NULL REFERENCES documents(id),
  reviewer_id uuid REFERENCES users(id), decision text NOT NULL CHECK (decision IN ('APPROVED','REJECTED','CHANGES_REQUESTED')),
  reason text, reviewed_at timestamptz NOT NULL DEFAULT now()
);

-- ---------- provider & marketplace ----------
CREATE TABLE provider_profiles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id),
  organization_id uuid REFERENCES organizations(id), user_id uuid REFERENCES users(id),
  provider_type text NOT NULL CHECK (provider_type IN ('ORGANIZATION','INDEPENDENT')),
  verification_status text NOT NULL DEFAULT 'UNVERIFIED'
    CHECK (verification_status IN ('UNVERIFIED','PENDING','VERIFIED','REJECTED','SUSPENDED')),
  display_name text NOT NULL, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((organization_id IS NULL) <> (user_id IS NULL)) -- DBR-002
);
CREATE TABLE service_categories (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), code text NOT NULL UNIQUE, name text NOT NULL,
  parent_id uuid REFERENCES service_categories(id), is_active boolean NOT NULL DEFAULT true
);
CREATE TABLE cargo_categories (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), code text NOT NULL UNIQUE, name text NOT NULL,
  parent_id uuid REFERENCES cargo_categories(id), is_active boolean NOT NULL DEFAULT true
);
CREATE TABLE vehicle_types (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), code text NOT NULL UNIQUE, name text NOT NULL, category text NOT NULL
);
CREATE TABLE services (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  provider_profile_id uuid NOT NULL REFERENCES provider_profiles(id),
  category_id uuid REFERENCES service_categories(id),
  name text NOT NULL, description text,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED','PAUSED','ARCHIVED')),
  quote_mode text NOT NULL DEFAULT 'MANUAL' CHECK (quote_mode IN ('MANUAL','AUTOMATIC','HYBRID')),
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX services_tenant_status_idx ON services (tenant_id, status, created_at DESC);
CREATE INDEX services_published_idx ON services (status, category_id) WHERE status = 'PUBLISHED';
CREATE TABLE service_coverage_areas (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), service_id uuid NOT NULL REFERENCES services(id),
  country_code char(2) NOT NULL, area_geometry geography(Polygon,4326),
  origin_rules_json jsonb NOT NULL DEFAULT '{}', destination_rules_json jsonb NOT NULL DEFAULT '{}',
  version int NOT NULL DEFAULT 1, effective_from timestamptz NOT NULL DEFAULT now(), effective_until timestamptz
);
CREATE INDEX coverage_geo_gist ON service_coverage_areas USING gist (area_geometry);
CREATE TABLE service_schedules (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), service_id uuid NOT NULL REFERENCES services(id),
  weekday smallint NOT NULL CHECK (weekday BETWEEN 0 AND 6),
  start_time time NOT NULL, end_time time NOT NULL, timezone text NOT NULL,
  CHECK (end_time > start_time)
);
CREATE TABLE service_cargo_rules (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), service_id uuid NOT NULL REFERENCES services(id),
  cargo_category_id uuid NOT NULL REFERENCES cargo_categories(id),
  eligibility text NOT NULL CHECK (eligibility IN ('ACCEPTED','CONDITIONAL','REJECTED')),
  rule_version int NOT NULL DEFAULT 1, rule_json jsonb NOT NULL DEFAULT '{}',
  UNIQUE (service_id, cargo_category_id, rule_version)
);
CREATE TABLE service_vehicle_requirements (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), service_id uuid NOT NULL REFERENCES services(id),
  vehicle_type_id uuid NOT NULL REFERENCES vehicle_types(id), requirement_json jsonb NOT NULL DEFAULT '{}'
);
CREATE TABLE provider_verification_cases (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), provider_profile_id uuid NOT NULL REFERENCES provider_profiles(id),
  status text NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED','IN_REVIEW','APPROVED','REJECTED')),
  reviewer_id uuid REFERENCES users(id), decision_reason text,
  submitted_at timestamptz NOT NULL DEFAULT now(), decided_at timestamptz
);

-- ---------- customer, cargo, orders, quotes ----------
CREATE TABLE customer_profiles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  user_id uuid REFERENCES users(id), organization_id uuid REFERENCES organizations(id),
  customer_type text NOT NULL CHECK (customer_type IN ('INDIVIDUAL','BUSINESS')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((user_id IS NULL) <> (organization_id IS NULL))
);
CREATE TABLE cargo_profiles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), -- null until a provider tenant is engaged
  owner_user_id uuid REFERENCES users(id), customer_profile_id uuid REFERENCES customer_profiles(id),
  category_id uuid REFERENCES cargo_categories(id), description text NOT NULL,
  declared_value numeric(19,4) CHECK (declared_value IS NULL OR declared_value >= 0), currency_code char(3),
  pickup_address_id uuid REFERENCES addresses(id), destination_address_id uuid REFERENCES addresses(id),
  pickup_contact_id uuid REFERENCES contacts(id), destination_contact_id uuid REFERENCES contacts(id),
  pickup_from timestamptz, pickup_until timestamptz, delivery_deadline timestamptz,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','VALIDATED','REJECTED','ARCHIVED')),
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (pickup_until IS NULL OR pickup_from IS NULL OR pickup_until > pickup_from)
);
CREATE TABLE cargo_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  cargo_profile_id uuid NOT NULL REFERENCES cargo_profiles(id), description text NOT NULL,
  quantity int NOT NULL CHECK (quantity > 0), weight_kg numeric(12,3) CHECK (weight_kg >= 0),
  length_cm numeric(12,3), width_cm numeric(12,3), height_cm numeric(12,3), packaging_code text
);
CREATE TABLE cargo_requirements (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  cargo_profile_id uuid NOT NULL REFERENCES cargo_profiles(id),
  requirement_type text NOT NULL, value_json jsonb NOT NULL
);
CREATE TABLE cargo_documents (
  cargo_profile_id uuid NOT NULL REFERENCES cargo_profiles(id),
  document_id uuid NOT NULL REFERENCES documents(id), document_type text NOT NULL,
  PRIMARY KEY (cargo_profile_id, document_id, document_type)
);
CREATE TABLE cargo_eligibility_assessments (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  cargo_profile_id uuid NOT NULL REFERENCES cargo_profiles(id),
  service_id uuid REFERENCES services(id), vehicle_id uuid, -- FK after vehicles (below, same migration)
  result text NOT NULL CHECK (result IN ('ELIGIBLE','CONDITIONAL','INELIGIBLE')),
  rule_version int NOT NULL, reasons_json jsonb NOT NULL DEFAULT '[]',
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE orders (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid REFERENCES tenants(id), -- provider tenant once assigned; null in open marketplace phase
  customer_profile_id uuid NOT NULL REFERENCES customer_profiles(id),
  provider_profile_id uuid REFERENCES provider_profiles(id),
  cargo_profile_id uuid REFERENCES cargo_profiles(id),
  order_type text NOT NULL DEFAULT 'LOGISTICS', status text NOT NULL DEFAULT 'REQUESTED'
    CHECK (status IN ('REQUESTED','QUOTED','BOOKED','IN_PROGRESS','COMPLETED','CANCELLED','EXPIRED')),
  currency_code char(3) NOT NULL, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX orders_customer_idx ON orders (customer_profile_id, created_at DESC);
CREATE INDEX orders_provider_status_idx ON orders (provider_profile_id, status);
CREATE INDEX orders_tenant_status_idx ON orders (tenant_id, status, created_at DESC);
CREATE TABLE order_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  order_id uuid NOT NULL REFERENCES orders(id), item_type text NOT NULL,
  reference_id uuid, description text NOT NULL, quantity numeric(19,4) NOT NULL DEFAULT 1 CHECK (quantity > 0)
);
CREATE TABLE quotes (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL REFERENCES tenants(id), order_id uuid NOT NULL REFERENCES orders(id),
  provider_profile_id uuid NOT NULL REFERENCES provider_profiles(id),
  version int NOT NULL CHECK (version > 0),
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','ISSUED','ACCEPTED','REJECTED','EXPIRED','WITHDRAWN')),
  currency_code char(3) NOT NULL, total_amount numeric(19,4) NOT NULL CHECK (total_amount >= 0),
  tax_amount numeric(19,4) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0),
  valid_until timestamptz, assumptions_json jsonb NOT NULL DEFAULT '[]', exclusions_json jsonb NOT NULL DEFAULT '[]',
  issued_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (order_id, provider_profile_id, version) -- 8.4
);
CREATE INDEX quotes_order_version_idx ON quotes (order_id, version DESC);
CREATE INDEX quotes_expiry_idx ON quotes (valid_until) WHERE status = 'ISSUED';
CREATE TABLE quote_lines (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  quote_id uuid NOT NULL REFERENCES quotes(id), code text NOT NULL, description text NOT NULL,
  quantity numeric(19,4) NOT NULL CHECK (quantity > 0), unit_amount numeric(19,4) NOT NULL,
  tax_amount numeric(19,4) NOT NULL DEFAULT 0, line_total numeric(19,4) NOT NULL
);
CREATE TABLE bookings (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  order_id uuid NOT NULL REFERENCES orders(id), quote_id uuid NOT NULL UNIQUE REFERENCES quotes(id),
  status text NOT NULL DEFAULT 'CONFIRMED' CHECK (status IN ('CONFIRMED','CANCELLED','COMPLETED')),
  confirmed_at timestamptz NOT NULL DEFAULT now(), cancelled_at timestamptz, cancellation_reason text,
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);

-- ---------- fleet & driver (before shipments: assignments reference them) ----------
CREATE TABLE driver_profiles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  user_id uuid NOT NULL UNIQUE REFERENCES users(id), -- one per user (8.2)
  organization_id uuid REFERENCES organizations(id),
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','INACTIVE')),
  verification_status text NOT NULL DEFAULT 'UNVERIFIED'
    CHECK (verification_status IN ('UNVERIFIED','PENDING','VERIFIED','REJECTED','SUSPENDED')),
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE driver_qualifications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  driver_id uuid NOT NULL REFERENCES driver_profiles(id), qualification_type text NOT NULL, code text NOT NULL,
  valid_from date, valid_until date, CHECK (valid_until IS NULL OR valid_from IS NULL OR valid_until >= valid_from)
);
CREATE TABLE driver_documents (
  driver_id uuid NOT NULL REFERENCES driver_profiles(id), document_id uuid NOT NULL REFERENCES documents(id),
  document_type text NOT NULL, status text NOT NULL DEFAULT 'PENDING',
  valid_until date, PRIMARY KEY (driver_id, document_id, document_type)
);
CREATE TABLE driver_availability (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  driver_id uuid NOT NULL REFERENCES driver_profiles(id),
  status text NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE','UNAVAILABLE','ON_TRIP')),
  starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL, zone_id uuid,
  CHECK (ends_at > starts_at),
  EXCLUDE USING gist (driver_id WITH =, tstzrange(starts_at, ends_at) WITH &&) WHERE (status = 'AVAILABLE')
);
CREATE TABLE vehicles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  organization_id uuid REFERENCES organizations(id),
  owner_provider_id uuid REFERENCES provider_profiles(id),
  vehicle_type_id uuid NOT NULL REFERENCES vehicle_types(id),
  registration text NOT NULL, status text NOT NULL DEFAULT 'ACTIVE'
    CHECK (status IN ('ACTIVE','MAINTENANCE','INACTIVE','RETIRED')),
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX vehicles_registration_tenant_uq ON vehicles (tenant_id, upper(registration)) WHERE tenant_id IS NOT NULL;
ALTER TABLE cargo_eligibility_assessments
  ADD CONSTRAINT cargo_elig_vehicle_fk FOREIGN KEY (vehicle_id) REFERENCES vehicles(id);
CREATE TABLE vehicle_capabilities (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  vehicle_id uuid NOT NULL REFERENCES vehicles(id), capability_key text NOT NULL,
  numeric_value numeric(19,4), text_value text, metadata_json jsonb NOT NULL DEFAULT '{}',
  UNIQUE (vehicle_id, capability_key)
);
CREATE TABLE vehicle_documents (
  vehicle_id uuid NOT NULL REFERENCES vehicles(id), document_id uuid NOT NULL REFERENCES documents(id),
  document_type text NOT NULL, valid_until date, PRIMARY KEY (vehicle_id, document_id, document_type)
);
CREATE TABLE vehicle_inspections (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  vehicle_id uuid NOT NULL REFERENCES vehicles(id), driver_id uuid REFERENCES driver_profiles(id),
  status text NOT NULL CHECK (status IN ('PASSED','FAILED','PENDING')),
  checklist_json jsonb NOT NULL DEFAULT '{}', submitted_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE vehicle_maintenance_records (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  vehicle_id uuid NOT NULL REFERENCES vehicles(id), maintenance_type text NOT NULL,
  status text NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED','IN_PROGRESS','COMPLETED','OVERDUE')),
  due_at timestamptz, completed_at timestamptz
);
CREATE TABLE driver_vehicle_links (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  driver_id uuid NOT NULL REFERENCES driver_profiles(id), vehicle_id uuid NOT NULL REFERENCES vehicles(id),
  valid_from timestamptz NOT NULL DEFAULT now(), valid_until timestamptz,
  CHECK (valid_until IS NULL OR valid_until > valid_from)
);

-- ---------- shipment & execution ----------
CREATE TABLE shipments (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  order_id uuid NOT NULL REFERENCES orders(id), booking_id uuid REFERENCES bookings(id),
  provider_profile_id uuid NOT NULL REFERENCES provider_profiles(id),
  status text NOT NULL DEFAULT 'CREATED' CHECK (status IN
    ('CREATED','ASSIGNED','PICKED_UP','IN_TRANSIT','OUT_FOR_DELIVERY','DELIVERED','FAILED','RETURNING','RETURNED','ON_HOLD','CANCELLED')),
  origin_address_id uuid REFERENCES addresses(id), destination_address_id uuid REFERENCES addresses(id),
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX shipments_tenant_status_idx ON shipments (tenant_id, status, updated_at DESC);
CREATE INDEX shipments_order_idx ON shipments (order_id);
CREATE TABLE shipment_items (
  shipment_id uuid NOT NULL REFERENCES shipments(id), cargo_item_id uuid NOT NULL REFERENCES cargo_items(id),
  quantity int NOT NULL CHECK (quantity > 0), PRIMARY KEY (shipment_id, cargo_item_id)
);
CREATE TABLE shipment_legs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  shipment_id uuid NOT NULL REFERENCES shipments(id), sequence_no int NOT NULL CHECK (sequence_no > 0),
  origin_address_id uuid REFERENCES addresses(id), destination_address_id uuid REFERENCES addresses(id),
  status text NOT NULL DEFAULT 'PENDING', UNIQUE (shipment_id, sequence_no)
);
CREATE TABLE delivery_jobs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  shipment_id uuid NOT NULL REFERENCES shipments(id), shipment_leg_id uuid REFERENCES shipment_legs(id),
  job_type text NOT NULL DEFAULT 'DELIVERY' CHECK (job_type IN ('PICKUP','DELIVERY','RETURN','TRANSFER')),
  status text NOT NULL DEFAULT 'UNASSIGNED' CHECK (status IN
    ('UNASSIGNED','OFFERED','ASSIGNED','EN_ROUTE_PICKUP','ARRIVED','PICKED_UP','IN_TRANSIT','DELIVERED','FAILED','CANCELLED')),
  scheduled_from timestamptz, scheduled_until timestamptz, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (scheduled_until IS NULL OR scheduled_from IS NULL OR scheduled_until > scheduled_from)
);
CREATE INDEX delivery_jobs_queue_idx ON delivery_jobs (tenant_id, status, scheduled_from);
CREATE TABLE assignments (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  delivery_job_id uuid NOT NULL REFERENCES delivery_jobs(id),
  driver_id uuid NOT NULL REFERENCES driver_profiles(id), vehicle_id uuid REFERENCES vehicles(id),
  status text NOT NULL DEFAULT 'RESERVED'
    CHECK (status IN ('RESERVED','ACCEPTED','ACTIVE','REJECTED','EXPIRED','RELEASED','COMPLETED')),
  dispatch_mode text NOT NULL DEFAULT 'MANUAL' CHECK (dispatch_mode IN ('MANUAL','ASSISTED','AUTOMATIC')),
  decision_reason text, reservation_expires_at timestamptz, scheduled_start_at timestamptz,
  responded_at timestamptz, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
-- DBR-003 / 8.4: exactly one active/reserved assignment per job, even under concurrency.
CREATE UNIQUE INDEX assignments_one_active_per_job_uq ON assignments (delivery_job_id)
  WHERE status IN ('RESERVED','ACCEPTED','ACTIVE');
CREATE INDEX assignments_driver_status_idx ON assignments (driver_id, status);
CREATE TABLE trips (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  provider_profile_id uuid REFERENCES provider_profiles(id),
  driver_id uuid NOT NULL REFERENCES driver_profiles(id), vehicle_id uuid REFERENCES vehicles(id),
  status text NOT NULL DEFAULT 'PLANNED' CHECK (status IN ('PLANNED','ACTIVE','COMPLETED','CANCELLED')),
  started_at timestamptz, ended_at timestamptz, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE trip_stops (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  trip_id uuid NOT NULL REFERENCES trips(id), delivery_job_id uuid REFERENCES delivery_jobs(id),
  sequence_no int NOT NULL, stop_type text NOT NULL CHECK (stop_type IN ('PICKUP','DELIVERY','DEPOT','OTHER')),
  address_id uuid REFERENCES addresses(id), status text NOT NULL DEFAULT 'PENDING',
  planned_at timestamptz, arrived_at timestamptz, UNIQUE (trip_id, sequence_no)
);
CREATE TABLE tracking_events (
  id uuid NOT NULL DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL,
  shipment_id uuid NOT NULL, delivery_job_id uuid, driver_id uuid,
  event_type text NOT NULL CHECK (event_type IN ('LOCATION','MILESTONE','ARRIVAL','DEPARTURE','DELAY')),
  geo_point geography(Point,4326), accuracy_m numeric(10,2), speed_mps numeric(10,2),
  recorded_at timestamptz NOT NULL, received_at timestamptz NOT NULL DEFAULT now(),
  client_event_id text, metadata_json jsonb NOT NULL DEFAULT '{}',
  PRIMARY KEY (id, recorded_at)
) PARTITION BY RANGE (recorded_at);
-- No FKs from partitioned high-volume table to shipments: integrity enforced by app +
-- periodic reconciliation; keeps partition detach/archive cheap (32.7). Tenant FK omitted
-- for the same reason; RLS still applies via tenant_id column.
CREATE TABLE tracking_events_default PARTITION OF tracking_events DEFAULT;
SELECT ddi_ensure_monthly_partitions('tracking_events', date_trunc('month', now())::date, 3);
CREATE INDEX tracking_shipment_time_idx ON tracking_events (shipment_id, recorded_at DESC);
CREATE INDEX tracking_recorded_brin ON tracking_events USING brin (recorded_at);
CREATE INDEX tracking_geo_gist ON tracking_events USING gist (geo_point);
CREATE UNIQUE INDEX tracking_client_event_uq ON tracking_events (driver_id, client_event_id, recorded_at)
  WHERE client_event_id IS NOT NULL;
CREATE TABLE delivery_attempts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  delivery_job_id uuid NOT NULL REFERENCES delivery_jobs(id), attempt_no int NOT NULL CHECK (attempt_no > 0),
  outcome text NOT NULL CHECK (outcome IN ('DELIVERED','FAILED','REFUSED','UNAVAILABLE','ADDRESS_ISSUE')),
  reason_code text, attempted_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (delivery_job_id, attempt_no)
);
CREATE TABLE otp_challenges (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  delivery_job_id uuid REFERENCES delivery_jobs(id), code_hash text NOT NULL,
  expires_at timestamptz NOT NULL, verified_at timestamptz, attempts int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE proofs_of_delivery (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  delivery_job_id uuid NOT NULL REFERENCES delivery_jobs(id),
  status text NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED','ACCEPTED','REJECTED')),
  recipient_name text, verification_method text CHECK (verification_method IN ('OTP','SIGNATURE','PHOTO','PIN','NONE')),
  otp_challenge_id uuid REFERENCES otp_challenges(id), condition_code text, notes text,
  evidence_document_ids uuid[] NOT NULL DEFAULT '{}',
  client_recorded_at timestamptz, submitted_at timestamptz NOT NULL DEFAULT now(),
  reviewed_at timestamptz, reviewer_id uuid REFERENCES users(id)
);
CREATE INDEX pod_job_idx ON proofs_of_delivery (delivery_job_id, submitted_at DESC);
CREATE TABLE incidents (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  shipment_id uuid REFERENCES shipments(id), delivery_job_id uuid REFERENCES delivery_jobs(id),
  reporter_id uuid REFERENCES users(id), category text NOT NULL,
  severity text NOT NULL DEFAULT 'MEDIUM' CHECK (severity IN ('LOW','MEDIUM','HIGH','CRITICAL')),
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_REVIEW','RESOLVED','CLOSED')),
  description text, created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE returns (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  shipment_id uuid NOT NULL REFERENCES shipments(id), reason_code text NOT NULL,
  status text NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED','IN_TRANSIT','RECEIVED','CANCELLED')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);

-- ---------- finance ----------
CREATE TABLE payment_intents (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  order_id uuid REFERENCES orders(id), provider_key text NOT NULL, provider_reference text,
  status text NOT NULL DEFAULT 'CREATED' CHECK (status IN
    ('CREATED','AUTHORIZED','CAPTURED','FAILED','VOIDED','REFUND_PENDING','REFUNDED','PARTIALLY_REFUNDED')),
  amount numeric(19,4) NOT NULL CHECK (amount >= 0), currency_code char(3) NOT NULL,
  version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX payment_intents_provider_ref_uq ON payment_intents (provider_key, provider_reference)
  WHERE provider_reference IS NOT NULL;
CREATE TABLE payment_transactions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  payment_intent_id uuid NOT NULL REFERENCES payment_intents(id),
  transaction_type text NOT NULL CHECK (transaction_type IN ('AUTHORIZE','CAPTURE','VOID','REFUND')),
  provider_reference text, provider_event_id text,
  status text NOT NULL, amount numeric(19,4) NOT NULL CHECK (amount >= 0), currency_code char(3) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX payment_txn_provider_event_uq ON payment_transactions (provider_event_id)
  WHERE provider_event_id IS NOT NULL; -- webhook idempotency (30.5.4)
CREATE TABLE ledger_accounts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  account_code text NOT NULL, currency_code char(3) NOT NULL,
  account_type text NOT NULL CHECK (account_type IN ('ASSET','LIABILITY','REVENUE','EXPENSE','EQUITY')),
  UNIQUE (tenant_id, account_code, currency_code)
);
CREATE TABLE ledger_entries (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  transaction_group_id uuid NOT NULL, account_id uuid NOT NULL REFERENCES ledger_accounts(id),
  debit numeric(19,4) NOT NULL DEFAULT 0 CHECK (debit >= 0),
  credit numeric(19,4) NOT NULL DEFAULT 0 CHECK (credit >= 0),
  currency_code char(3) NOT NULL, memo text, posted_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((debit > 0) <> (credit > 0))
);
CREATE INDEX ledger_account_posted_idx ON ledger_entries (account_id, posted_at);
CREATE INDEX ledger_group_idx ON ledger_entries (transaction_group_id);
-- DBR-005: balanced per group, checked at COMMIT so multi-row inserts work.
CREATE OR REPLACE FUNCTION ddi_ledger_balanced() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE d numeric; c numeric;
BEGIN
  SELECT coalesce(sum(debit),0), coalesce(sum(credit),0) INTO d, c
    FROM ledger_entries WHERE transaction_group_id = NEW.transaction_group_id;
  IF d <> c THEN RAISE EXCEPTION 'unbalanced ledger group %: debit % credit %',
    NEW.transaction_group_id, d, c; END IF;
  RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER ledger_balanced_trg AFTER INSERT ON ledger_entries
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION ddi_ledger_balanced();
CREATE TABLE invoices (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  order_id uuid REFERENCES orders(id), invoice_number text NOT NULL,
  status text NOT NULL DEFAULT 'ISSUED' CHECK (status IN ('DRAFT','ISSUED','PAID','VOID','OVERDUE')),
  total_amount numeric(19,4) NOT NULL, tax_amount numeric(19,4) NOT NULL DEFAULT 0,
  currency_code char(3) NOT NULL, issued_at timestamptz, due_at timestamptz,
  UNIQUE (tenant_id, invoice_number)
);
CREATE TABLE settlements (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  provider_profile_id uuid NOT NULL REFERENCES provider_profiles(id),
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','FINALIZED','PAID','FAILED')),
  period_start timestamptz NOT NULL, period_end timestamptz NOT NULL,
  total_amount numeric(19,4) NOT NULL DEFAULT 0, currency_code char(3) NOT NULL,
  CHECK (period_end > period_start)
);
CREATE TABLE payouts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  settlement_id uuid REFERENCES settlements(id),
  recipient_type text NOT NULL CHECK (recipient_type IN ('PROVIDER','DRIVER')),
  recipient_id uuid NOT NULL, status text NOT NULL DEFAULT 'PENDING'
    CHECK (status IN ('PENDING','PROCESSING','PAID','FAILED','REVERSED')),
  amount numeric(19,4) NOT NULL CHECK (amount >= 0), currency_code char(3) NOT NULL,
  -- payout destination details are field-encrypted (32.10); store ciphertext ref only
  destination_ciphertext bytea, created_at timestamptz NOT NULL DEFAULT now()
);

-- ---------- communication & governance ----------
CREATE TABLE conversations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  context_type text NOT NULL, context_id uuid NOT NULL,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','CLOSED')),
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE (context_type, context_id)
);
CREATE TABLE conversation_participants (
  conversation_id uuid NOT NULL REFERENCES conversations(id), user_id uuid NOT NULL REFERENCES users(id),
  PRIMARY KEY (conversation_id, user_id)
);
CREATE TABLE messages (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  conversation_id uuid NOT NULL REFERENCES conversations(id), sender_id uuid NOT NULL REFERENCES users(id),
  body text NOT NULL, sent_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX messages_conversation_idx ON messages (conversation_id, sent_at DESC);
CREATE TABLE notifications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  user_id uuid NOT NULL REFERENCES users(id), category text NOT NULL,
  resource_type text, resource_id uuid, title_key text, body_params_json jsonb NOT NULL DEFAULT '{}',
  read_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user_idx ON notifications (user_id, created_at DESC) WHERE read_at IS NULL;
CREATE TABLE support_tickets (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  requester_id uuid NOT NULL REFERENCES users(id), category text NOT NULL,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
  priority text NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('LOW','NORMAL','HIGH','URGENT')),
  subject text NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE disputes (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  order_id uuid REFERENCES orders(id), shipment_id uuid REFERENCES shipments(id),
  payment_id uuid REFERENCES payment_intents(id),
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_REVIEW','RESOLVED','REJECTED','CLOSED')),
  reason_code text NOT NULL, opened_by uuid REFERENCES users(id),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (num_nonnulls(order_id, shipment_id, payment_id) >= 1) -- DBR-001
);
CREATE TABLE reviews (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  reviewer_id uuid NOT NULL REFERENCES users(id), reviewee_type text NOT NULL, reviewee_id uuid NOT NULL,
  order_id uuid REFERENCES orders(id), rating smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
  body text, created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (reviewer_id, order_id, reviewee_type, reviewee_id)
);

-- ---------- audit, outbox, idempotency (partitioned / append-only) ----------
CREATE TABLE audit_logs (
  id uuid NOT NULL DEFAULT gen_random_uuid(), tenant_id uuid,
  actor_id uuid, actor_type text NOT NULL DEFAULT 'USER',
  action text NOT NULL, resource_type text NOT NULL, resource_id uuid,
  occurred_at timestamptz NOT NULL DEFAULT now(), correlation_id uuid,
  metadata_json jsonb NOT NULL DEFAULT '{}', -- PII-minimized (14.4/30.11)
  PRIMARY KEY (id, occurred_at)
) PARTITION BY RANGE (occurred_at);
CREATE TABLE audit_logs_default PARTITION OF audit_logs DEFAULT;
SELECT ddi_ensure_monthly_partitions('audit_logs', date_trunc('month', now())::date, 3);
CREATE INDEX audit_tenant_time_idx ON audit_logs (tenant_id, occurred_at DESC);
CREATE INDEX audit_resource_idx ON audit_logs (resource_type, resource_id);
CREATE TABLE outbox_events (
  id uuid NOT NULL DEFAULT gen_random_uuid(), tenant_id uuid, organization_id uuid,
  aggregate_type text NOT NULL, aggregate_id uuid NOT NULL,
  event_type text NOT NULL, event_version int NOT NULL DEFAULT 1, producer text NOT NULL,
  payload_json jsonb NOT NULL, correlation_id uuid, causation_id uuid,
  actor_type text, actor_id uuid,
  occurred_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz,
  attempts int NOT NULL DEFAULT 0, last_error text,
  PRIMARY KEY (id, occurred_at)
) PARTITION BY RANGE (occurred_at); -- daily partitions at volume (32.7); monthly until then
CREATE TABLE outbox_events_default PARTITION OF outbox_events DEFAULT;
SELECT ddi_ensure_monthly_partitions('outbox_events', date_trunc('month', now())::date, 3);
CREATE INDEX outbox_unpublished_idx ON outbox_events (occurred_at) WHERE published_at IS NULL;
CREATE TABLE idempotency_records (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  actor_id uuid NOT NULL, operation_scope text NOT NULL, key text NOT NULL,
  request_hash text NOT NULL, response_status int, response_reference text,
  response_body_json jsonb, created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL,
  UNIQUE (actor_id, operation_scope, key) -- 8.4 / DBR-006
);
CREATE INDEX idempotency_expiry_idx ON idempotency_records (expires_at);
CREATE TABLE processed_events ( -- consumer dedupe (10.4)
  consumer text NOT NULL, event_id uuid NOT NULL, processed_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (consumer, event_id)
);
CREATE TABLE sync_operations ( -- offline queue receipts (Section 13)
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  device_id uuid, user_id uuid NOT NULL REFERENCES users(id),
  client_operation_id text NOT NULL, operation_type text NOT NULL,
  status text NOT NULL CHECK (status IN ('APPLIED','DUPLICATE','CONFLICT','REJECTED')),
  result_json jsonb NOT NULL DEFAULT '{}', received_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, client_operation_id)
);

-- ---------- immutability guards (DBR-007/008) ----------
CREATE TRIGGER ledger_entries_immutable BEFORE UPDATE OR DELETE ON ledger_entries
  FOR EACH ROW EXECUTE FUNCTION ddi_reject_mutation();
CREATE TRIGGER audit_logs_immutable BEFORE UPDATE OR DELETE ON audit_logs
  FOR EACH ROW EXECUTE FUNCTION ddi_reject_mutation();
CREATE TRIGGER document_reviews_immutable BEFORE UPDATE OR DELETE ON document_reviews
  FOR EACH ROW EXECUTE FUNCTION ddi_reject_mutation();
CREATE OR REPLACE FUNCTION ddi_quote_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.status <> 'DRAFT' THEN RAISE EXCEPTION 'issued quote % cannot be deleted', OLD.id; END IF;
    RETURN OLD;
  END IF;
  IF OLD.status <> 'DRAFT' AND (NEW.total_amount, NEW.tax_amount, NEW.currency_code, NEW.version)
       IS DISTINCT FROM (OLD.total_amount, OLD.tax_amount, OLD.currency_code, OLD.version) THEN
    RAISE EXCEPTION 'issued quote % is immutable; issue a new version', OLD.id;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER quotes_immutable BEFORE UPDATE OR DELETE ON quotes
  FOR EACH ROW EXECUTE FUNCTION ddi_quote_immutable();
CREATE OR REPLACE FUNCTION ddi_pod_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN RAISE EXCEPTION 'proof_of_delivery % cannot be deleted', OLD.id; END IF;
  -- evidence columns immutable; only review status fields may change
  IF (NEW.delivery_job_id, NEW.recipient_name, NEW.verification_method, NEW.condition_code,
      NEW.evidence_document_ids, NEW.submitted_at)
     IS DISTINCT FROM (OLD.delivery_job_id, OLD.recipient_name, OLD.verification_method,
      OLD.condition_code, OLD.evidence_document_ids, OLD.submitted_at) THEN
    RAISE EXCEPTION 'proof_of_delivery % evidence is immutable', OLD.id;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER pod_immutable BEFORE UPDATE OR DELETE ON proofs_of_delivery
  FOR EACH ROW EXECUTE FUNCTION ddi_pod_immutable();

-- updated_at maintenance for mutable core tables
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['tenants','users','user_profiles','organizations','branches','addresses',
    'contacts','operational_locations','organization_memberships','documents','provider_profiles',
    'services','customer_profiles','cargo_profiles','orders','quotes','bookings','driver_profiles',
    'vehicles','shipments','delivery_jobs','assignments','trips','incidents','returns',
    'payment_intents','support_tickets','disputes']
  LOOP
    EXECUTE format('CREATE TRIGGER %I_set_updated_at BEFORE UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION ddi_set_updated_at()', t, t);
  END LOOP;
END $$;

-- ---------- Row-Level Security: defense in depth (30.4, DB-AC-01) ----------
-- Policy: row visible/writable only when its tenant_id equals app.tenant_id.
-- Cross-tenant disclosure paths (published service, shipment participant, recipient
-- flow) are served by application-level scoped queries / dedicated views, NOT by
-- loosening these policies. Tables with nullable tenant_id (customer-owned rows)
-- additionally allow owner access via app.user_id where listed in 0003 notes;
-- until then they are reachable only through tenant context or service role paths
-- that set tenant context explicitly. FORCE so table owner is also constrained.
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['organizations','branches','operational_locations','organization_memberships',
    'invitations','documents','provider_profiles','services','service_coverage_areas','service_schedules',
    'service_cargo_rules','service_vehicle_requirements','provider_verification_cases','customer_profiles',
    'cargo_profiles','orders','quotes','quote_lines','bookings','driver_profiles','vehicles','shipments',
    'shipment_legs','delivery_jobs','assignments','trips','trip_stops','tracking_events',
    'delivery_attempts','proofs_of_delivery','incidents','returns','payment_intents','ledger_accounts',
    'ledger_entries','invoices','settlements','payouts','conversations','messages','notifications',
    'support_tickets','disputes','audit_logs','outbox_events','idempotency_records',
    'addresses','contacts','cargo_items','cargo_requirements','cargo_eligibility_assessments',
    'order_items','driver_qualifications','driver_availability','vehicle_capabilities',
    'vehicle_inspections','vehicle_maintenance_records','driver_vehicle_links',
    'payment_transactions','otp_challenges','sync_operations']
  LOOP
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
    EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t);
    EXECUTE format($p$CREATE POLICY %I_tenant_isolation ON %I
      USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
      WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)$p$, t, t);
  END LOOP;
END $$;
-- NOTE: migrations/seed jobs run as owner with an explicit tenant context per tenant,
-- or via the audited break-glass role. Grant examples (run by DBA, roles not created here):
--   GRANT SELECT,INSERT,UPDATE,DELETE ON ALL TABLES IN SCHEMA public TO ddi_app;
--   REVOKE UPDATE,DELETE ON ledger_entries, audit_logs, proofs_of_delivery,
--          document_reviews FROM ddi_app;  -- append-only at permission layer too (8.4)

COMMIT;
