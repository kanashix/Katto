CREATE TABLE app_email_owners (
  client_id TEXT NOT NULL,
  email_hash TEXT NOT NULL,
  owner_id TEXT NOT NULL,
  PRIMARY KEY(client_id,email_hash),
  FOREIGN KEY(client_id,owner_id) REFERENCES app_owners(client_id,id)
);

CREATE TABLE app_email_login_sessions (
  client_id TEXT NOT NULL,
  id TEXT NOT NULL,
  code_challenge TEXT NOT NULL,
  state_hash TEXT NOT NULL,
  device_name TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  owner_id TEXT,
  email_hash TEXT,
  code_hash TEXT,
  code_expires_at INTEGER,
  claimed_device_id TEXT,
  PRIMARY KEY(client_id,id),
  UNIQUE(client_id,code_hash),
  FOREIGN KEY(client_id,owner_id) REFERENCES app_owners(client_id,id)
);
CREATE INDEX app_email_login_expiry ON app_email_login_sessions(expires_at);
