export const ITEM_EVENTS = ['item/created', 'item/updated', 'item/error'] as const;
export type ItemEventName = typeof ITEM_EVENTS[number];

/** Immutable signal only. No raw error, credentials or financial payload. */
export interface ItemEvent {
  clientId: string;
  eventId: string;
  event: ItemEventName;
  itemId: string;
}

export interface ClaimedItemEvent extends ItemEvent {
  attempts: number;
  leaseToken: string;
}

/** Internal lifecycle metadata, not a Katto user/Item ownership association. */
export interface ItemObservation {
  id: string;
  status: string;
  executionStatus: string | null;
  errorCode: string | null;
  providerUpdatedAt: string | null;
  observedAt: number;
}

export type FailureCode =
  | 'provider_unavailable'
  | 'invalid_provider_response'
  | 'provider_not_found'
  | 'processing_failed';
