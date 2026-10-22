# ArenaX Android: Supabase Backend Integration Plan (Final Verified Revision)

Comprehensive, production-ready technical blueprint for connecting the existing ArenaX Android application to Supabase. This plan establishes PostgreSQL and Supabase Auth as the authoritative backend while preserving the existing Jetpack Compose UI, ViewModel contracts, and Room database as an offline read cache.

---

## 1. Executive Summary & Verification Findings

This revision completes the pre-implementation verification of the database migration, SDK toolchain compatibility, and security architecture:

1.  **Exact SQL Migration Matching**: The migration file `supabase/migrations/20261014_arenax_production_schema.sql` is identical in schema and function definitions to `.aistudio/artifacts/brain/2720398c-be43-4e5f-8d92-0eafdd699740/arenax_production_schema_hardened.sql` (Revision 4: Fully Audited, Hardened, and Verified).
2.  **Player-Facing RPC Contracts Verified**:
    *   `public.submit_manual_deposit`: Inserts a `PENDING` record; **cannot credit coins** before administrative approval.
    *   `public.request_withdrawal`: Atomically reserves funds (`available_balance` -> `pending_balance`) exactly once; locks rows with `FOR UPDATE`; validates UPI format and withdrawal limits; enforces idempotency.
    *   `public.deduct_tournament_entry_fee`: Deducts fee atomically; checks registration status and slot capacity; returns existing registration if already joined; prevents double-billing.
    *   `public.get_tournament_room_access`: Validates caller is a confirmed registered player (or admin) and that `room_released = true`; masks credentials otherwise.
3.  **Strict Security Boundary**:
    *   The Supabase `anon` key is public and acts as an API gateway identifier, not an authorization mechanism.
    *   All authorization and data protection are enforced by PostgreSQL Row Level Security (RLS) and server-side `SECURITY DEFINER` checks.
    *   The privileged `service_role` key and database passwords are **never packaged in the Android APK or repository**.
4.  **Admin RPC Isolation**:
    *   All administrative functions (`admin_approve_deposit`, `admin_reject_deposit`, `admin_complete_withdrawal`, `admin_reject_withdrawal`, `admin_assign_role`, `credit_tournament_reward`, `admin_process_refund_request`) require `public.is_admin()`.
    *   Trigger `trg_protect_user_fields` prevents client role elevation. Normal users cannot execute administrative operations.
5.  **Phase 1 Isolation**:
    *   Phase 1 is strictly restricted to adding SDK dependencies, configuring environment variables, initializing the client provider, and verifying clean compilation. No existing repository, ViewModel, or UI files will be modified in Phase 1.

---

## 2. Verified Toolchain Compatibility Matrix

The project environment was directly verified using `gradle -version` and inspection of `gradle/libs.versions.toml`:

| Component | Verified Version | Compatibility & Integration Details |
| :--- | :--- | :--- |
| **Gradle** | `9.3.1` | Project runtime on Linux JVM 21; configuration cache ready |
| **Android Gradle Plugin (AGP)** | `9.1.1` | `agp = "9.1.1"` in Version Catalog |
| **Kotlin** | `2.2.10` | Standard project Kotlin language level |
| **Kotlin Compose Plugin** | `2.2.10` | Built-in Compose compiler plugin aligned with Kotlin 2.2.10 |
| **KSP** | `2.3.5` | Used by Room Compiler `2.7.0` and Moshi `1.15.2` |
| **Supabase Kotlin SDK** | `3.1.4` | `io.github.jan-tennert.supabase:bom:3.1.4` (Kotlin 2.2 / Ktor 3.x compatible) |
| **Ktor Client Engine** | `3.1.1` | `io.ktor:ktor-client-okhttp:3.1.1` (leverages existing OkHttp `4.10.0`) |
| **Kotlin Serialization Plugin** | `2.2.10` | `org.jetbrains.kotlin.plugin.serialization:2.2.10` (must match Kotlin version) |
| **Kotlinx Serialization JSON** | `1.8.0` | `org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0` |
| **Secrets Gradle Plugin** | `2.0.1` | Injects `.env` secrets into `BuildConfig` safely |

*Potential risk flagged & resolved*: In Kotlin 2.2.10, the serialization plugin version must match the Kotlin version (`2.2.10`) exactly to prevent compiler classpath mismatch. Using `version.ref = "kotlin"` ensures 100% alignment.

---

## 3. Detailed Verification of Player-Facing RPCs

All four player-facing RPCs have been inspected line-by-line from `supabase/migrations/20261014_arenax_production_schema.sql`:

### 3.1 `public.submit_manual_deposit`
*   **Exact Signature**:
    ```sql
    public.submit_manual_deposit(
        p_amount_inr_paise BIGINT,
        p_utr_number TEXT,
        p_payer_upi_id TEXT DEFAULT '',
        p_screenshot_uri TEXT DEFAULT NULL,
        p_idempotency_key TEXT DEFAULT NULL
    ) RETURNS JSONB
    ```
*   **Permissions**: `GRANT EXECUTE ... TO authenticated, service_role`. Revoked from `PUBLIC` and `anon`.
*   **Security & Invariant Verification**:
    *   Requires `auth.uid() IS NOT NULL` and existing user profile in `public.users`.
    *   Verifies `wallet_settings.is_deposit_enabled = true`.
    *   Enforces `min_deposit_inr` and `max_deposit_inr`.
    *   Enforces UTR length (min 8 characters).
    *   Enforces idempotency: if `idempotency_key` already exists, returns existing deposit record without creating a duplicate.
    *   Checks for duplicate UTR among existing `PENDING` and `APPROVED` deposits across all users.
    *   **Balance Safety**: Inserts record into `public.wallet_deposits` with status `'PENDING'`. **Zero balance is credited to wallet_accounts or users table**. Coins are credited ONLY when an authorized administrator calls `admin_approve_deposit`.

### 3.2 `public.request_withdrawal`
*   **Exact Signature**:
    ```sql
    public.request_withdrawal(
        p_coin_amount INT,
        p_upi_id TEXT,
        p_idempotency_key TEXT DEFAULT NULL
    ) RETURNS JSONB
    ```
*   **Permissions**: `GRANT EXECUTE ... TO authenticated, service_role`. Revoked from `PUBLIC` and `anon`.
*   **Security & Invariant Verification**:
    *   Requires `auth.uid() IS NOT NULL`.
    *   Verifies `wallet_settings.is_withdrawal_enabled = true`.
    *   Enforces `min_withdrawal_ac` and `max_withdrawal_ac`.
    *   Enforces valid UPI ID format (`%@%` and min 5 characters).
    *   Enforces idempotency: returns existing withdrawal record if already requested under this key.
    *   Locks `public.wallet_accounts` row `FOR UPDATE`.
    *   Checks `available_balance >= p_coin_amount`. Fails with exception if coins are insufficient.
    *   **Single Reservation Guarantee**: Decreases `available_balance` and increases `pending_balance` by `p_coin_amount`.
    *   Updates cached `public.users.wallet_balance` via internal `arenax.financial_operation` session flag.
    *   Inserts record into `public.wallet_withdrawals` with status `'PENDING'`.
    *   Inserts immutable audit entry into `public.wallet_ledger` with `transaction_type = 'WITHDRAWAL_REQUEST'` and `direction = 'LOCK'`.

### 3.3 `public.deduct_tournament_entry_fee`
*   **Exact Signature**:
    ```sql
    public.deduct_tournament_entry_fee(
        p_tournament_id UUID,
        p_ign TEXT,
        p_game_uid TEXT,
        p_team_name TEXT DEFAULT '',
        p_contact_phone TEXT DEFAULT '',
        p_idempotency_key TEXT DEFAULT NULL
    ) RETURNS JSONB
    ```
*   **Permissions**: `GRANT EXECUTE ... TO authenticated, service_role`. Revoked from `PUBLIC` and `anon`.
*   **Security & Invariant Verification**:
    *   Requires `auth.uid() IS NOT NULL`.
    *   Idempotency check: If user is already registered for this tournament, returns existing `registration_id` and slot without charging again.
    *   Locks `public.tournaments` row `FOR UPDATE`.
    *   Validates tournament `status = 'REGISTRATION_OPEN'`.
    *   Validates `registered_slots < max_slots`.
    *   If entry fee > 0: locks `public.wallet_accounts` row `FOR UPDATE`, checks `available_balance >= v_fee_ac`, deducts fee from available balance, updates user balance cache, and appends a `DEBIT` entry to `public.wallet_ledger`.
    *   Inserts registration into `public.registrations`.
    *   Increments `tournaments.registered_slots = registered_slots + 1`.

### 3.4 `public.get_tournament_room_access`
*   **Exact Signature**:
    ```sql
    public.get_tournament_room_access(
        p_tournament_id UUID
    ) RETURNS JSONB
    ```
*   **Permissions**: `GRANT EXECUTE ... TO authenticated, service_role`. Revoked from `PUBLIC` and `anon`.
*   **Security & Invariant Verification**:
    *   Admin bypass: Returns room ID and password if `public.is_admin()` evaluates to true.
    *   Participant verification: Checks if `auth.uid()` has a record in `public.registrations` with `status = 'CONFIRMED'`. If not registered, returns `authorized: false` with explanatory message.
    *   Release schedule verification: Checks `tournaments.room_released = true`. If unreleased, returns `authorized: false` and masks credentials.
    *   Only returns credentials when the player is confirmed and the room has been officially released.

---

## 4. Administrative RPC Isolation & Privilege Separation

The following administrative functions are strictly blocked from ordinary users:
*   `public.admin_assign_role(p_user_id UUID, p_new_role TEXT)`
*   `public.admin_approve_deposit(p_deposit_id UUID)`
*   `public.admin_reject_deposit(p_deposit_id UUID, p_reason TEXT)`
*   `public.admin_complete_withdrawal(p_withdrawal_id UUID, p_payout_reference TEXT)`
*   `public.admin_reject_withdrawal(p_withdrawal_id UUID, p_reason TEXT)`
*   `public.credit_tournament_reward(...)`
*   `public.admin_process_refund_request(...)`
*   `public.bootstrap_initial_admin(p_email TEXT)` (restricted to `postgres` superuser and `service_role` only)

Every administrative function verifies:
```sql
IF NOT public.is_admin() THEN
    RAISE EXCEPTION 'Unauthorized: Administrator privileges required...';
END IF;
```
`public.is_admin()` checks superuser sessions, trusted service_role JWT claims, or verified `role = 'ADMIN'` in `public.users`.
The `trg_protect_user_fields` trigger raises an exception if any client attempts to update `role` on `public.users`. Therefore, standard client applications cannot escalate privileges or execute admin operations.

---

## 5. Phase 1 Implementation Plan & Rollback

### Phase 1 Scope & Boundary
Phase 1 is strictly restricted to build configuration, dependencies, and compilation verification. No existing authentication, repositories, DAOs, or UI composables will be modified.

### Exact Files Modified / Created in Phase 1

1.  **`gradle/libs.versions.toml`**:
    *   Add versions: `supabase = "3.1.4"`, `ktor = "3.1.1"`, `kotlinxSerialization = "1.8.0"`.
    *   Add libraries: `supabase-bom`, `supabase-postgrest`, `supabase-auth`, `supabase-realtime`, `ktor-client-okhttp`, `kotlinx-serialization-json`.
    *   Add plugin: `kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }`.
2.  **`build.gradle.kts` (Root)**:
    *   Add plugin alias: `alias(libs.plugins.kotlin.serialization) apply false`.
3.  **`app/build.gradle.kts`**:
    *   Apply plugin: `alias(libs.plugins.kotlin.serialization)`.
    *   Add implementation dependencies:
        ```kotlin
        implementation(platform(libs.supabase.bom))
        implementation(libs.supabase.postgrest)
        implementation(libs.supabase.auth)
        implementation(libs.supabase.realtime)
        implementation(libs.ktor.client.okhttp)
        implementation(libs.kotlinx.serialization.json)
        ```
4.  **`.env.example`**:
    *   Add placeholder properties:
        ```properties
        SUPABASE_URL=https://your-project-id.supabase.co
        SUPABASE_ANON_KEY=your-public-anon-key
        ```
5.  **`.env`**:
    *   Provide valid placeholder URLs and anon keys to ensure `BuildConfig` variables are generated without build errors.
6.  **`app/src/main/java/com/example/data/remote/SupabaseClientProvider.kt` (New Singleton File)**:
    *   Provides clean initialization of the Supabase client:
        ```kotlin
        package com.example.data.remote

        import com.example.BuildConfig
        import io.github.jan.supabase.SupabaseClient
        import io.github.jan.supabase.auth.Auth
        import io.github.jan.supabase.createSupabaseClient
        import io.github.jan.supabase.postgrest.Postgrest
        import io.github.jan.supabase.realtime.Realtime

        object SupabaseClientProvider {
            val client: SupabaseClient by lazy {
                createSupabaseClient(
                    supabaseUrl = BuildConfig.SUPABASE_URL.ifEmpty { "https://placeholder.supabase.co" },
                    supabaseKey = BuildConfig.SUPABASE_ANON_KEY.ifEmpty { "placeholder-anon-key" }
                ) {
                    install(Auth)
                    install(Postgrest)
                    install(Realtime)
                }
            }
        }
        ```

### Phase 1 Verification Steps
1.  Run `compile_applet` to execute the full Gradle compilation and verify:
    *   All dependencies resolve cleanly from Maven Central and Google repositories.
    *   The Kotlin serialization plugin applies correctly with Kotlin 2.2.10.
    *   `BuildConfig.SUPABASE_URL` and `BuildConfig.SUPABASE_ANON_KEY` are generated by Secrets Gradle Plugin.
    *   The app compiles without warnings or errors.

### Phase 1 Rollback Steps
If compilation or dependency resolution fails during Phase 1:
1.  Delete `app/src/main/java/com/example/data/remote/SupabaseClientProvider.kt`.
2.  Revert `app/build.gradle.kts`, `build.gradle.kts`, and `gradle/libs.versions.toml`.
3.  Revert `.env.example` and `.env`.
4.  Run `compile_applet` to confirm the application builds cleanly back in its pre-Phase 1 state.

---

## 6. Full 7-Phase Rollout Schedule

*   **Phase 1**: SDK dependencies, build configuration, `SupabaseClientProvider`, and build verification. *(Awaiting explicit approval)*
*   **Phase 2**: Supabase Auth integration (signup, login, logout, session persistence) while keeping tournaments and wallet on Room cache.
*   **Phase 3**: User profile and balance reading (`public.users`, `public.wallet_accounts`) synced to Room `UserEntity`.
*   **Phase 4**: Tournaments, registrations, and room credential retrieval via `deduct_tournament_entry_fee` and `get_tournament_room_access`.
*   **Phase 5**: Wallet workflows (manual deposits via `submit_manual_deposit`, withdrawals via `request_withdrawal`, ledger sync).
*   **Phase 6**: Scoped Realtime channels for in-match chat and room credential release events.
*   **Phase 7**: Cleanup of demo mock data, final security audits, and Robolectric/unit testing.
