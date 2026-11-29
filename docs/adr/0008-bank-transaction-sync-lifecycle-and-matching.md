# Bank transaction sync lifecycle and matching

Status: accepted

Bank Transaction Sync is an on-demand retrieval for one eligible Bank Account through its linked Bank profile and FinTS. The bank's complete response defines available history; Fintrax does not choose a fixed date window. Each fetched transaction is validated and reconciled against transactions for the same account before the sync is recorded as successful.

For reconciliation, a meaningful source checksum is the strongest identity: equal normalized checksums are preferred. `NONREF` is a placeholder, not an identity; absent or unequal checksums use a field fallback. The fallback requires equal booking date, amount, normalized original payee, and purpose (compared without whitespace). E2E ID, mandate ID, and creditor ID veto a fallback match only when both sides provide conflicting values; a value missing from one source does not veto it. `payeeDisplay` is presentation data, not identity. Select a candidate only when the preferred set contains exactly one result. If multiple candidates remain, import the fetched transaction as new and warn rather than updating an arbitrary candidate.

Update a unique matching transaction from bank-provided non-empty fields while retaining Fintrax-owned data such as category, note, labels, and display payee; otherwise create a new transaction. Remove unmatched pending transactions and update the account balance only after all fetched transactions are processed successfully. Per-transaction writes are not rolled back if a later item fails or sync is cancelled; the sync log records the resulting failed or partial state. See ADR-0006 for FinTS response completeness and pending-transaction cleanup, and ADR-0004 for Hibiscus-import-specific deduplication.
