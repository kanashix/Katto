CREATE TABLE webhook_events (
  client_id TEXT NOT NULL,
  event_id TEXT NOT NULL,
  event TEXT NOT NULL CHECK (event IN ('item/created','item/updated','item/error')),
  item_id TEXT NOT NULL,
  state TEXT NOT NULL DEFAULT 'pending' CHECK (state IN ('pending','processing','completed','dead')),
  attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
  available_at INTEGER NOT NULL,
  lease_token TEXT,
  lease_expires_at INTEGER,
  failure_code TEXT CHECK (failure_code IS NULL OR failure_code IN
    ('provider_unavailable','invalid_provider_response','provider_not_found','processing_failed')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (client_id,event_id),
  CHECK ((state='processing' AND lease_token IS NOT NULL AND lease_expires_at IS NOT NULL)
    OR (state<>'processing' AND lease_token IS NULL AND lease_expires_at IS NULL))
);
CREATE INDEX webhook_claimable ON webhook_events(client_id,state,available_at,created_at);
CREATE INDEX webhook_item_leases ON webhook_events(client_id,item_id,state,lease_expires_at);
CREATE TABLE item_observations (
  client_id TEXT NOT NULL,
  item_id TEXT NOT NULL,
  status TEXT NOT NULL,
  execution_status TEXT,
  error_code TEXT,
  provider_updated_at TEXT,
  observed_at INTEGER NOT NULL,
  PRIMARY KEY (client_id,item_id)
);
