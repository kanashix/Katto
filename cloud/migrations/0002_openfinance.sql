-- App authentication and ownership are separate from the webhook inbox.
CREATE TABLE app_owners (
  client_id TEXT NOT NULL, id TEXT NOT NULL, created_at INTEGER NOT NULL,
  PRIMARY KEY(client_id,id)
);
CREATE TABLE app_pair_codes (
  client_id TEXT NOT NULL, code_hash TEXT NOT NULL, owner_id TEXT NOT NULL,
  expires_at INTEGER NOT NULL, claimed_device_id TEXT,
  PRIMARY KEY(client_id,code_hash),
  FOREIGN KEY(client_id,owner_id) REFERENCES app_owners(client_id,id)
);
CREATE TABLE app_devices (
  client_id TEXT NOT NULL, id TEXT NOT NULL, owner_id TEXT NOT NULL,
  token_hash TEXT NOT NULL, device_name TEXT NOT NULL, created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL, revoked_at INTEGER,
  PRIMARY KEY(client_id,id), UNIQUE(client_id,token_hash),
  FOREIGN KEY(client_id,owner_id) REFERENCES app_owners(client_id,id)
);
CREATE TABLE app_connect_sessions (
  client_id TEXT NOT NULL, id TEXT NOT NULL, owner_id TEXT NOT NULL, device_id TEXT NOT NULL,
  ticket_hash TEXT NOT NULL, browser_hash TEXT, provider_user_id TEXT NOT NULL,
  connection_id TEXT, state TEXT NOT NULL DEFAULT 'pending'
    CHECK(state IN ('pending','starting','active','completed','cancelled','error')),
  created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL,
  PRIMARY KEY(client_id,id), UNIQUE(client_id,ticket_hash), UNIQUE(client_id,browser_hash),
  FOREIGN KEY(client_id,owner_id) REFERENCES app_owners(client_id,id),
  FOREIGN KEY(client_id,device_id) REFERENCES app_devices(client_id,id)
);
CREATE INDEX app_sessions_provider_user ON app_connect_sessions(client_id,provider_user_id);
CREATE TABLE app_connections (
  client_id TEXT NOT NULL, id TEXT NOT NULL, owner_id TEXT NOT NULL,
  provider_user_id TEXT NOT NULL, source_session TEXT NOT NULL,
  institution_name TEXT NOT NULL, status TEXT NOT NULL, execution_status TEXT,
  error_code TEXT, provider_updated_at TEXT, observed_at INTEGER NOT NULL, deleted_at INTEGER,
  PRIMARY KEY(client_id,id),
  FOREIGN KEY(client_id,owner_id) REFERENCES app_owners(client_id,id)
);
CREATE INDEX app_connections_owner ON app_connections(client_id,owner_id,deleted_at);
CREATE TABLE app_page_cursors (
  client_id TEXT NOT NULL, token_hash TEXT NOT NULL, owner_id TEXT NOT NULL,
  connection_id TEXT NOT NULL, account_id TEXT NOT NULL, upstream_after TEXT NOT NULL, provider_updated_at TEXT,
  expires_at INTEGER NOT NULL,
  PRIMARY KEY(client_id,token_hash)
);
CREATE TABLE app_rate_limits (
  client_id TEXT NOT NULL, limit_key TEXT NOT NULL, window_start INTEGER NOT NULL,
  used INTEGER NOT NULL, updated_at INTEGER NOT NULL,
  PRIMARY KEY(client_id,limit_key)
);
CREATE TABLE app_authorized_accounts (
  client_id TEXT NOT NULL, connection_id TEXT NOT NULL, account_id TEXT NOT NULL,
  owner_id TEXT NOT NULL, currency TEXT NOT NULL, verified_at INTEGER NOT NULL, provider_updated_at TEXT,
  PRIMARY KEY(client_id,connection_id,account_id)
);

CREATE INDEX app_pair_expiry ON app_pair_codes(expires_at);
CREATE INDEX app_session_expiry ON app_connect_sessions(expires_at);
CREATE INDEX app_cursor_expiry ON app_page_cursors(expires_at);
CREATE INDEX app_limit_age ON app_rate_limits(updated_at);
