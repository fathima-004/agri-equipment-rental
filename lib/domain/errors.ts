// Shared keys for the Hindi and English error maps. Never display raw database messages.
export const ERROR_CODES = [
  "active_custody", "asset_offered", "asset_required", "clock_must_advance",
  "demo_disabled", "field_area_exceeded", "field_required", "forbidden", "frozen_group",
  "frozen_terms", "future_date_required", "inspection_pending", "intake_disabled",
  "invalid_claim_start", "invalid_claim_transition", "invalid_event", "invalid_field_rate",
  "invalid_initial_state", "invalid_job_readings", "invalid_job_state", "invalid_resources",
  "invalid_tool_rate", "invalid_transition", "kyc_complete", "ledger_append_only",
  "machine_required", "move_unavailable", "no_remaining_acres", "offer_still_open",
  "open_offer", "open_offer_per_booking", "overpayment", "past_booking", "past_deadline",
  "payment_key_reused", "primary_phone", "quarantined_tool_required", "quote_required",
  "repair_pending", "resource_overlap", "resource_type_mismatch", "return_required",
  "select_farmer", "service_due", "unauthorized", "unbalanced_entry", "valid_terms",
  "invalid_job_otp", "job_otp_required", "pause_approval_required",
] as const;

export type ErrorCode = typeof ERROR_CODES[number];

export function errorCode(error: unknown): ErrorCode | undefined {
  if (!error || typeof error !== "object") return;
  const constraint = "constraint" in error ? error.constraint : undefined;
  const message = error instanceof Error ? error.message : "";
  return ERROR_CODES.find(code => code === constraint || new RegExp(`\\b${code}\\b`).test(message));
}
