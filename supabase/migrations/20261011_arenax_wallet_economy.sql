-- ============================================================================
-- ARENAX ESPORTS PLATFORM — WALLET & VIRTUAL COIN ECONOMY MIGRATION
-- Database: Supabase PostgreSQL with Row Level Security (RLS)
-- Currency: ArenaX Coins (AC)
-- Fixed Base Conversion: 1 INR (₹1 = 100 paise) = 10 ArenaX Coins (AC)
-- ============================================================================

-- 1. Create Enums
DO $$ BEGIN
    CREATE TYPE wallet_tx_type AS ENUM (
        'DEPOSIT',
        'DEPOSIT_COIN_CREDIT',
        'TOURNAMENT_ENTRY',
        'TOURNAMENT_PRIZE',
        'PER_KILL_REWARD',
        'REFUND',
        'ADMIN_CREDIT',
        'ADMIN_DEBIT',
        'REVERSAL',
        'FAILED'
    );
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE wallet_tx_direction AS ENUM ('CREDIT', 'DEBIT');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE wallet_tx_status AS ENUM ('PENDING', 'COMPLETED', 'FAILED', 'REVERSED');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE deposit_status AS ENUM ('PENDING', 'PAID', 'FAILED', 'CANCELLED', 'REFUNDED');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE refund_status AS ENUM ('PENDING', 'APPROVED', 'REJECTED', 'REFUNDED');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

-- 2. Wallet Settings Table
CREATE TABLE IF NOT EXISTS public.wallet_settings (
    id TEXT PRIMARY KEY DEFAULT 'default',
    conversion_rate INT NOT NULL DEFAULT 10 CHECK (conversion_rate > 0), -- 1 INR = 10 AC
    min_deposit_inr INT NOT NULL DEFAULT 10 CHECK (min_deposit_inr > 0),
    max_deposit_inr INT NOT NULL DEFAULT 5000 CHECK (max_deposit_inr >= min_deposit_inr),
    is_deposit_enabled BOOLEAN NOT NULL DEFAULT true,
    is_coin_entry_enabled BOOLEAN NOT NULL DEFAULT true,
    is_reward_credit_enabled BOOLEAN NOT NULL DEFAULT true,
    currency_name TEXT NOT NULL DEFAULT 'ArenaX Coins',
    currency_code TEXT NOT NULL DEFAULT 'AC',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

-- Seed default settings
INSERT INTO public.wallet_settings (id, conversion_rate, min_deposit_inr, max_deposit_inr)
VALUES ('default', 10, 10, 5000)
ON CONFLICT (id) DO NOTHING;

-- 3. Wallet Accounts Table
CREATE TABLE IF NOT EXISTS public.wallet_accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    currency_code TEXT NOT NULL DEFAULT 'AC',
    available_balance INT NOT NULL DEFAULT 0 CHECK (available_balance >= 0),
    pending_balance INT NOT NULL DEFAULT 0 CHECK (pending_balance >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_wallet_user_currency UNIQUE (user_id, currency_code)
);

CREATE INDEX IF NOT EXISTS idx_wallet_accounts_user ON public.wallet_accounts(user_id);

-- 4. Wallet Ledger Table (Immutable Financial Records)
CREATE TABLE IF NOT EXISTS public.wallet_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    wallet_account_id UUID NOT NULL REFERENCES public.wallet_accounts(id) ON DELETE CASCADE,
    transaction_type wallet_tx_type NOT NULL,
    direction wallet_tx_direction NOT NULL,
    amount INT NOT NULL CHECK (amount > 0),
    currency_code TEXT NOT NULL DEFAULT 'AC',
    status wallet_tx_status NOT NULL DEFAULT 'COMPLETED',
    idempotency_key TEXT NOT NULL,
    reference_type TEXT NOT NULL, -- 'DEPOSIT', 'REGISTRATION', 'TOURNAMENT_RESULT', 'REFUND', 'ADMIN'
    reference_id TEXT NOT NULL,
    description TEXT NOT NULL,
    metadata JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    processed_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_wallet_ledger_idempotency UNIQUE (idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_wallet_ledger_user ON public.wallet_ledger(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_wallet_ledger_ref ON public.wallet_ledger(reference_type, reference_id);

-- 5. Wallet Deposits Table (Gateway Orders & Webhook Tracking)
CREATE TABLE IF NOT EXISTS public.wallet_deposits (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    amount_inr_paise BIGINT NOT NULL CHECK (amount_inr_paise > 0), -- In paise (e.g. ₹50 = 5000 paise)
    coin_amount INT NOT NULL CHECK (coin_amount > 0),
    conversion_rate_snapshot INT NOT NULL,
    payment_provider TEXT NOT NULL DEFAULT 'RAZORPAY',
    provider_order_id TEXT NOT NULL,
    provider_payment_id TEXT,
    idempotency_key TEXT NOT NULL,
    status deposit_status NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_wallet_deposits_order UNIQUE (provider_order_id),
    CONSTRAINT uq_wallet_deposits_idempotency UNIQUE (idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_wallet_deposits_user ON public.wallet_deposits(user_id);

-- 6. Refund Requests Table
CREATE TABLE IF NOT EXISTS public.refund_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    tournament_id TEXT NOT NULL,
    registration_id TEXT NOT NULL,
    amount_ac INT NOT NULL CHECK (amount_ac > 0),
    reason TEXT NOT NULL,
    status refund_status NOT NULL DEFAULT 'PENDING',
    reviewed_by UUID REFERENCES auth.users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_refund_registration UNIQUE (registration_id)
);

-- 7. Financial Audit Logs
CREATE TABLE IF NOT EXISTS public.financial_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id UUID REFERENCES auth.users(id),
    action TEXT NOT NULL,
    target_user_id UUID NOT NULL,
    amount INT,
    reason TEXT NOT NULL,
    metadata JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

-- ============================================================================
-- ROW LEVEL SECURITY (RLS) POLICIES
-- ============================================================================

ALTER TABLE public.wallet_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_deposits ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.refund_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.financial_audit_logs ENABLE ROW LEVEL SECURITY;

-- Helper function to check if user has Admin role
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN AS $$
BEGIN
    RETURN EXISTS (
        SELECT 1 FROM public.users
        WHERE id = auth.uid()::text AND role = 'ADMIN'
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Wallet Settings RLS
CREATE POLICY "Anyone can view wallet settings"
    ON public.wallet_settings FOR SELECT
    USING (true);

CREATE POLICY "Only Admins can modify wallet settings"
    ON public.wallet_settings FOR ALL
    USING (public.is_admin());

-- Wallet Accounts RLS
CREATE POLICY "Users can view their own wallet account"
    ON public.wallet_accounts FOR SELECT
    USING (auth.uid() = user_id);

CREATE POLICY "Admins can view all wallet accounts"
    ON public.wallet_accounts FOR SELECT
    USING (public.is_admin());

-- Ledger RLS
CREATE POLICY "Users can view their own ledger transactions"
    ON public.wallet_ledger FOR SELECT
    USING (auth.uid() = user_id);

CREATE POLICY "Admins can view all ledger transactions"
    ON public.wallet_ledger FOR SELECT
    USING (public.is_admin());

-- Deposits RLS
CREATE POLICY "Users can view their own deposit orders"
    ON public.wallet_deposits FOR SELECT
    USING (auth.uid() = user_id);

CREATE POLICY "Users can initiate deposit order"
    ON public.wallet_deposits FOR INSERT
    WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Admins can view all deposits"
    ON public.wallet_deposits FOR SELECT
    USING (public.is_admin());

-- Refund Requests RLS
CREATE POLICY "Users can view and create their refund requests"
    ON public.refund_requests FOR SELECT
    USING (auth.uid() = user_id);

CREATE POLICY "Users can submit refund requests"
    ON public.refund_requests FOR INSERT
    WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Admins can manage refund requests"
    ON public.refund_requests FOR ALL
    USING (public.is_admin());

-- ============================================================================
-- ATOMIC SECURITY-DEFINER DATABASE FUNCTIONS
-- ============================================================================

-- Function 1: Ensure wallet account exists for user
CREATE OR REPLACE FUNCTION public.get_or_create_wallet_account(p_user_id UUID)
RETURNS UUID AS $$
DECLARE
    v_account_id UUID;
BEGIN
    SELECT id INTO v_account_id FROM public.wallet_accounts WHERE user_id = p_user_id AND currency_code = 'AC';
    IF v_account_id IS NULL THEN
        INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
        VALUES (p_user_id, 'AC', 0, 0)
        RETURNING id INTO v_account_id;
    END IF;
    RETURN v_account_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Function 2: Process verified deposit (Called by Edge Function on valid signature)
CREATE OR REPLACE FUNCTION public.process_verified_deposit(
    p_order_id TEXT,
    p_payment_id TEXT,
    p_idempotency_key TEXT
)
RETURNS JSONB AS $$
DECLARE
    v_deposit public.wallet_deposits%ROWTYPE;
    v_account_id UUID;
BEGIN
    -- Check idempotency
    IF EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = p_idempotency_key) THEN
        RETURN jsonb_build_object('success', true, 'message', 'Already processed (idempotent)');
    END IF;

    -- Fetch deposit record with lock
    SELECT * INTO v_deposit
    FROM public.wallet_deposits
    WHERE provider_order_id = p_order_id
    FOR UPDATE;

    IF v_deposit.id IS NULL THEN
        RAISE EXCEPTION 'Deposit order % not found', p_order_id;
    END IF;

    IF v_deposit.status = 'PAID' THEN
        RETURN jsonb_build_object('success', true, 'message', 'Order already marked as paid');
    END IF;

    -- Update deposit status
    UPDATE public.wallet_deposits
    SET status = 'PAID',
        provider_payment_id = p_payment_id,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_deposit.id;

    -- Get or create wallet
    v_account_id := public.get_or_create_wallet_account(v_deposit.user_id);

    -- Atomically increment balance
    UPDATE public.wallet_accounts
    SET available_balance = available_balance + v_deposit.coin_amount,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_account_id;

    -- Insert immutable ledger record
    INSERT INTO public.wallet_ledger (
        user_id,
        wallet_account_id,
        transaction_type,
        direction,
        amount,
        currency_code,
        status,
        idempotency_key,
        reference_type,
        reference_id,
        description,
        metadata
    ) VALUES (
        v_deposit.user_id,
        v_account_id,
        'DEPOSIT_COIN_CREDIT',
        'CREDIT',
        v_deposit.coin_amount,
        'AC',
        'COMPLETED',
        p_idempotency_key,
        'DEPOSIT',
        v_deposit.id::text,
        format('Verified Deposit (+%s AC) via %s', v_deposit.coin_amount, v_deposit.payment_provider),
        jsonb_build_object('order_id', p_order_id, 'payment_id', p_payment_id, 'paise', v_deposit.amount_inr_paise)
    );

    RETURN jsonb_build_object('success', true, 'coins_credited', v_deposit.coin_amount);
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Function 3: Atomic Tournament Entry Fee Deduction
CREATE OR REPLACE FUNCTION public.deduct_tournament_entry_fee(
    p_user_id UUID,
    p_tournament_id TEXT,
    p_fee_ac INT,
    p_idempotency_key TEXT
)
RETURNS JSONB AS $$
DECLARE
    v_account_id UUID;
    v_current_balance INT;
BEGIN
    -- Check idempotency
    IF EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = p_idempotency_key) THEN
        RETURN jsonb_build_object('success', true, 'message', 'Entry already paid (idempotent)');
    END IF;

    v_account_id := public.get_or_create_wallet_account(p_user_id);

    -- Select with row lock to avoid race conditions
    SELECT available_balance INTO v_current_balance
    FROM public.wallet_accounts
    WHERE id = v_account_id
    FOR UPDATE;

    IF v_current_balance < p_fee_ac THEN
        RETURN jsonb_build_object(
            'success', false,
            'error', 'INSUFFICIENT_BALANCE',
            'available_balance', v_current_balance,
            'required_ac', p_fee_ac
        );
    END IF;

    -- Deduct balance atomically
    UPDATE public.wallet_accounts
    SET available_balance = available_balance - p_fee_ac,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_account_id;

    -- Record ledger debit
    INSERT INTO public.wallet_ledger (
        user_id,
        wallet_account_id,
        transaction_type,
        direction,
        amount,
        currency_code,
        status,
        idempotency_key,
        reference_type,
        reference_id,
        description,
        metadata
    ) VALUES (
        p_user_id,
        v_account_id,
        'TOURNAMENT_ENTRY',
        'DEBIT',
        p_fee_ac,
        'AC',
        'COMPLETED',
        p_idempotency_key,
        'REGISTRATION',
        p_tournament_id,
        format('Tournament Entry Fee (-%s AC)', p_fee_ac),
        jsonb_build_object('tournament_id', p_tournament_id)
    );

    RETURN jsonb_build_object('success', true, 'remaining_balance', v_current_balance - p_fee_ac);
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Function 4: Credit Tournament Rewards (Prizes & Per-Kill)
CREATE OR REPLACE FUNCTION public.credit_tournament_reward(
    p_user_id UUID,
    p_tournament_id TEXT,
    p_amount_ac INT,
    p_tx_type wallet_tx_type,
    p_description TEXT,
    p_idempotency_key TEXT
)
RETURNS JSONB AS $$
DECLARE
    v_account_id UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = p_idempotency_key) THEN
        RETURN jsonb_build_object('success', true, 'message', 'Reward already credited (idempotent)');
    END IF;

    v_account_id := public.get_or_create_wallet_account(p_user_id);

    -- Credit balance
    UPDATE public.wallet_accounts
    SET available_balance = available_balance + p_amount_ac,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_account_id;

    -- Write ledger
    INSERT INTO public.wallet_ledger (
        user_id,
        wallet_account_id,
        transaction_type,
        direction,
        amount,
        currency_code,
        status,
        idempotency_key,
        reference_type,
        reference_id,
        description,
        metadata
    ) VALUES (
        p_user_id,
        v_account_id,
        p_tx_type,
        'CREDIT',
        p_amount_ac,
        'AC',
        'COMPLETED',
        p_idempotency_key,
        'TOURNAMENT_RESULT',
        p_tournament_id,
        p_description,
        jsonb_build_object('tournament_id', p_tournament_id, 'type', p_tx_type::text)
    );

    RETURN jsonb_build_object('success', true, 'credited_ac', p_amount_ac);
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;
