CREATE TABLE IF NOT EXISTS ecp_certificate (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name TEXT NOT NULL,
    surname TEXT,
    given_name TEXT,
    email TEXT,
    snils TEXT,
    ogrn TEXT,
    organization TEXT,
    position TEXT,
    region TEXT,
    country TEXT,
    subject TEXT,
    issuer TEXT,
    serial_number TEXT,
    issue_date DATE NOT NULL,
    expiration_date DATE NOT NULL,
    private_key_path TEXT NOT NULL,
    public_key_path TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ecp_full_name ON ecp_certificate(full_name);
CREATE INDEX IF NOT EXISTS idx_ecp_expiration_date ON ecp_certificate(expiration_date);
