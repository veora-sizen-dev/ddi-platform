-- Reference seed: idempotent (ON CONFLICT DO NOTHING). No users, no secrets, no
-- invented launch market (Section 2.1 values are a Product decision).
BEGIN;
INSERT INTO permissions (key, description) VALUES
 ('organization.create','Create organization'),('organization.members.invite','Invite member'),
 ('organization.members.manage','Manage members'),('service.create','Create service'),
 ('service.update','Update service'),('service.publish','Publish service'),('service.pause','Pause service'),
 ('shipment.hold','Hold shipment'),('dispatch.job.create','Create delivery job'),
 ('dispatch.job.read','Read dispatch queue'),('dispatch.evaluate','Evaluate candidates'),
 ('dispatch.assignment.create','Create assignment'),('finance.refund.request','Request refund'),
 ('platform.config.manage','Platform owner: config'),('platform.flags.manage','Platform owner: feature flags'),
 ('platform.monitoring.read','Platform owner: monitoring'),('platform.lifecycle.manage','Platform owner: app lifecycle'),
 ('platform.tenants.manage','Platform owner: tenant admin')
ON CONFLICT (key) DO NOTHING;
INSERT INTO feature_flags (key, default_value, description, kill_switch) VALUES
 ('dispatch.auto','false','Automatic dispatch (ADR-008)',true),
 ('commerce.enabled','false','Optional commerce extension (ADR-003)',true),
 ('tracking.customer_live','false','Customer live tracking (ADR-010)',true),
 ('driver.otp_required','true','Require OTP POD',false),
 ('subscriptions.play_billing','false','Google Play Billing subscriptions',true),
 ('app.min_version','0','Minimum supported Android versionCode',false),
 ('app.force_update','false','Force update gate',true)
ON CONFLICT (key) DO NOTHING;
INSERT INTO retention_policies (data_class, retention_days, legal_basis, action) VALUES
 ('live_location', NULL, 'TO BE SET BY LEGAL/PRIVACY PER MARKET (OQ-009)', 'DELETE'),
 ('ledger', NULL, 'STATUTORY FINANCIAL RETENTION - TO BE SET', 'RETAIN'),
 ('audit_logs', NULL, 'SECURITY/LEGAL POLICY - TO BE SET', 'ARCHIVE'),
 ('pod_evidence', NULL, 'DISPUTE WINDOW + LEGAL POLICY - TO BE SET', 'ARCHIVE')
ON CONFLICT (data_class) DO NOTHING;
COMMIT;
