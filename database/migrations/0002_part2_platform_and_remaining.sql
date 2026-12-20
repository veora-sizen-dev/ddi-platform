-- DDI migration 0002: Part II tables (Sections 30.5-30.9, 32.4) + platform-owner
-- development-environment support tables + remaining spec entities.
-- Expand-only/additive (32.8). Apply after 0001. Roll-forward preferred.
BEGIN;

-- ---------- subscriptions / entitlements (30.5, 32.4) ----------
CREATE TABLE subscription_plans (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), key text NOT NULL, tier text NOT NULL,
  period text NOT NULL CHECK (period IN ('MONTHLY','YEARLY','CONTRACT')),
  version int NOT NULL DEFAULT 1, is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE (key, version)
);
CREATE TABLE plan_prices (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), plan_id uuid NOT NULL REFERENCES subscription_plans(id),
  market_code text NOT NULL, currency_code char(3) NOT NULL,
  amount numeric(19,4) NOT NULL CHECK (amount >= 0), store_product_id text,
  UNIQUE (plan_id, market_code)
);
CREATE TABLE plan_entitlements (
  plan_id uuid NOT NULL REFERENCES subscription_plans(id), feature_key text NOT NULL,
  limit_value bigint, -- null = boolean/unlimited per feature definition
  PRIMARY KEY (plan_id, feature_key)
);
CREATE TABLE subscriptions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  plan_id uuid NOT NULL REFERENCES subscription_plans(id),
  source text NOT NULL CHECK (source IN ('GOOGLE_PLAY','WEB_PROVIDER','CONTRACT')),
  status text NOT NULL CHECK (status IN ('TRIAL','ACTIVE','GRACE','ON_HOLD','PAUSED','CANCELLED','EXPIRED','REFUNDED')),
  started_at timestamptz NOT NULL DEFAULT now(), current_period_end timestamptz,
  external_ref text, version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX subscriptions_one_active_per_tenant_uq ON subscriptions (tenant_id)
  WHERE status IN ('TRIAL','ACTIVE','GRACE'); -- 32.5
CREATE TABLE subscription_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  subscription_id uuid REFERENCES subscriptions(id), event_type text NOT NULL,
  provider_event_id text NOT NULL, payload_json jsonb NOT NULL DEFAULT '{}',
  received_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider_event_id) -- RTDN/webhook idempotency (30.5.2)
);
CREATE TABLE entitlements (
  tenant_id uuid NOT NULL REFERENCES tenants(id), feature_key text NOT NULL,
  limit_value bigint, source_subscription_id uuid REFERENCES subscriptions(id),
  computed_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (tenant_id, feature_key)
);
CREATE TABLE purchase_tokens (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  token_hash text NOT NULL UNIQUE, token_ciphertext bytea, -- raw only if needed, envelope-encrypted (32.10)
  product_id text NOT NULL, state text NOT NULL DEFAULT 'PENDING'
    CHECK (state IN ('PENDING','ACKNOWLEDGED','CONSUMED','REVOKED')),
  acknowledged_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);

-- ---------- devices / push / notifications (30.6, 30.8) ----------
CREATE TABLE devices (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  user_id uuid NOT NULL REFERENCES users(id), client_device_id text NOT NULL,
  platform text NOT NULL CHECK (platform IN ('ANDROID','IOS','WEB')),
  app_version text, os_version text,
  registered_at timestamptz NOT NULL DEFAULT now(), last_seen_at timestamptz NOT NULL DEFAULT now(),
  revoked_at timestamptz, UNIQUE (user_id, client_device_id)
);
CREATE INDEX devices_user_idx ON devices (user_id) WHERE revoked_at IS NULL;
CREATE INDEX devices_last_seen_idx ON devices (last_seen_at);
ALTER TABLE sessions ADD CONSTRAINT sessions_device_fk FOREIGN KEY (device_id) REFERENCES devices(id);
ALTER TABLE sync_operations ADD CONSTRAINT sync_device_fk FOREIGN KEY (device_id) REFERENCES devices(id);
CREATE TABLE push_tokens (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), device_id uuid NOT NULL REFERENCES devices(id),
  token_ciphertext bytea NOT NULL, token_hash text NOT NULL UNIQUE,
  provider text NOT NULL DEFAULT 'FCM', updated_at timestamptz NOT NULL DEFAULT now(), invalid_at timestamptz
);
CREATE TABLE notification_preferences (
  user_id uuid NOT NULL REFERENCES users(id), category text NOT NULL, channel text NOT NULL
    CHECK (channel IN ('PUSH','EMAIL','SMS','IN_APP')),
  enabled boolean NOT NULL DEFAULT true, quiet_start time, quiet_end time, timezone text,
  PRIMARY KEY (user_id, category, channel)
);
CREATE TABLE notification_deliveries (
  id uuid NOT NULL DEFAULT gen_random_uuid(), tenant_id uuid,
  notification_id uuid NOT NULL, channel text NOT NULL,
  status text NOT NULL CHECK (status IN ('QUEUED','SENT','DELIVERED','FAILED','SUPPRESSED')),
  attempted_at timestamptz NOT NULL DEFAULT now(), error_code text,
  PRIMARY KEY (id, attempted_at)
) PARTITION BY RANGE (attempted_at); -- monthly (32.7)
CREATE TABLE notification_deliveries_default PARTITION OF notification_deliveries DEFAULT;
SELECT ddi_ensure_monthly_partitions('notification_deliveries', date_trunc('month', now())::date, 3);

-- ---------- privacy operations (30.14) ----------
CREATE TABLE consents (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES users(id),
  tenant_id uuid REFERENCES tenants(id), consent_type text NOT NULL, version text NOT NULL,
  granted boolean NOT NULL, source text NOT NULL, recorded_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE deletion_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES users(id),
  status text NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED','GRACE','EXECUTING','COMPLETED','CANCELLED')),
  requested_at timestamptz NOT NULL DEFAULT now(), execute_after timestamptz, completed_at timestamptz
);
CREATE TABLE data_export_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES users(id),
  status text NOT NULL DEFAULT 'QUEUED' CHECK (status IN ('QUEUED','READY','EXPIRED','FAILED')),
  object_key text, expires_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);

-- ---------- feature flags / remote config / quotas / markets (30.9, 32.4) ----------
CREATE TABLE feature_flags (
  key text PRIMARY KEY, default_value jsonb NOT NULL DEFAULT 'false', description text NOT NULL DEFAULT '',
  kill_switch boolean NOT NULL DEFAULT false, updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by uuid REFERENCES users(id)
);
CREATE TABLE feature_flag_rules (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), flag_key text NOT NULL REFERENCES feature_flags(key),
  scope_type text NOT NULL CHECK (scope_type IN ('GLOBAL','TENANT','PLAN','MARKET','USER')),
  scope_id text, percentage smallint CHECK (percentage BETWEEN 0 AND 100),
  value jsonb NOT NULL, priority int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX flag_rules_lookup_idx ON feature_flag_rules (flag_key, scope_type, scope_id, priority DESC);
CREATE TABLE tenant_quotas (
  tenant_id uuid NOT NULL REFERENCES tenants(id), quota_key text NOT NULL,
  limit_value bigint NOT NULL CHECK (limit_value >= 0), period text NOT NULL DEFAULT 'MONTHLY',
  PRIMARY KEY (tenant_id, quota_key, period)
);
CREATE TABLE tenant_usage (
  tenant_id uuid NOT NULL REFERENCES tenants(id), quota_key text NOT NULL,
  period_start timestamptz NOT NULL, used bigint NOT NULL DEFAULT 0 CHECK (used >= 0),
  PRIMARY KEY (tenant_id, quota_key, period_start)
);
CREATE TABLE market_configs (
  market_code text PRIMARY KEY, country_code char(2) NOT NULL,
  currencies_json jsonb NOT NULL DEFAULT '[]', languages_json jsonb NOT NULL DEFAULT '[]',
  tax_profile_json jsonb NOT NULL DEFAULT '{}', feature_overrides_json jsonb NOT NULL DEFAULT '{}',
  residency_region text, is_active boolean NOT NULL DEFAULT false,
  version int NOT NULL DEFAULT 1, updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by uuid REFERENCES users(id)
);
CREATE TABLE retention_policies (
  data_class text PRIMARY KEY, retention_days int CHECK (retention_days IS NULL OR retention_days >= 0),
  legal_basis text, action text NOT NULL CHECK (action IN ('DELETE','ANONYMIZE','ARCHIVE','RETAIN')),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE legal_holds (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  scope_type text NOT NULL, scope_id uuid NOT NULL, reason text NOT NULL,
  created_by uuid REFERENCES users(id), created_at timestamptz NOT NULL DEFAULT now(), released_at timestamptz
);

-- ---------- platform-owner development environment (admin/config/monitoring/lifecycle) ----------
-- All mutations here MUST also write audit_logs and emit outbox events (10.x);
-- access is platform-role only at API layer; RLS intentionally not tenant-scoped.
CREATE TABLE platform_settings (
  key text PRIMARY KEY, value_json jsonb NOT NULL, description text NOT NULL DEFAULT '',
  version int NOT NULL DEFAULT 1, updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by uuid REFERENCES users(id)
);
CREATE TABLE platform_config_versions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), config_key text NOT NULL,
  version int NOT NULL, value_json jsonb NOT NULL, change_reason text NOT NULL,
  created_by uuid REFERENCES users(id), created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (config_key, version)
);
CREATE TABLE app_releases (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), platform text NOT NULL DEFAULT 'ANDROID',
  version_name text NOT NULL, version_code bigint NOT NULL, channel text NOT NULL
    CHECK (channel IN ('INTERNAL','CLOSED','PRODUCTION')),
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','ROLLOUT','HALTED','COMPLETED','SUPERSEDED')),
  rollout_percentage smallint NOT NULL DEFAULT 0 CHECK (rollout_percentage BETWEEN 0 AND 100),
  min_supported_version_code bigint, release_notes text,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (platform, version_code)
);
CREATE TABLE background_jobs ( -- operational visibility; queue itself may be BullMQ/Redis (ADR-007)
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid REFERENCES tenants(id),
  job_type text NOT NULL, status text NOT NULL DEFAULT 'QUEUED'
    CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','FAILED','DEAD_LETTER')),
  correlation_id uuid, attempts int NOT NULL DEFAULT 0, last_error text,
  scheduled_at timestamptz NOT NULL DEFAULT now(), started_at timestamptz, finished_at timestamptz,
  payload_ref text -- reference only; no secrets/PII payloads
);
CREATE INDEX background_jobs_status_idx ON background_jobs (status, scheduled_at);
CREATE TABLE webhook_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), provider_key text NOT NULL,
  provider_event_id text NOT NULL, signature_verified boolean NOT NULL DEFAULT false,
  status text NOT NULL DEFAULT 'RECEIVED' CHECK (status IN ('RECEIVED','PROCESSED','REJECTED','FAILED')),
  received_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider_key, provider_event_id)
);
CREATE TABLE pricing_rules ( -- remaining entity: rate rules behind quotes (9.5 pricing domain)
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id uuid NOT NULL REFERENCES tenants(id),
  service_id uuid REFERENCES services(id), code text NOT NULL, rule_json jsonb NOT NULL DEFAULT '{}',
  currency_code char(3) NOT NULL, effective_from timestamptz NOT NULL DEFAULT now(), effective_until timestamptz,
  version int NOT NULL DEFAULT 1
);

-- append-only guards
CREATE TRIGGER subscription_events_immutable BEFORE UPDATE OR DELETE ON subscription_events
  FOR EACH ROW EXECUTE FUNCTION ddi_reject_mutation();
CREATE TRIGGER consents_immutable BEFORE UPDATE OR DELETE ON consents
  FOR EACH ROW EXECUTE FUNCTION ddi_reject_mutation();
CREATE TRIGGER platform_config_versions_immutable BEFORE UPDATE OR DELETE ON platform_config_versions
  FOR EACH ROW EXECUTE FUNCTION ddi_reject_mutation();
-- Processing state lives in processed_events/webhook_events, not on this append-only row.

DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['subscriptions','devices','market_configs','app_releases','feature_flag_rules']
  LOOP
    EXECUTE format('CREATE TRIGGER %I_set_updated_at BEFORE UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION ddi_set_updated_at()', t, t);
  END LOOP;
  FOREACH t IN ARRAY ARRAY['subscriptions','subscription_events','entitlements','purchase_tokens',
    'devices','tenant_quotas','tenant_usage','legal_holds','pricing_rules','notification_deliveries']
  LOOP
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
    EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t);
    EXECUTE format($p$CREATE POLICY %I_tenant_isolation ON %I
      USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
      WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)$p$, t, t);
  END LOOP;
END $$;
-- Global/platform tables (plans, flags, market_configs, platform_*, app_releases,
-- retention_policies) have no tenant RLS: reads are public/platform-scoped at the API
-- layer, writes are platform-owner only and audited. Do not grant ddi_app write access
-- to them except through the platform admin service role.

COMMIT;
