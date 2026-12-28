ALTER TABLE pagamento
    ADD COLUMN usuario_id       BIGINT,
    ADD COLUMN forma            VARCHAR(10),
    ADD COLUMN mp_ordem_id      VARCHAR(64),
    ADD COLUMN mp_pagamento_id  VARCHAR(64),
    ADD COLUMN status_detalhe   VARCHAR(100),
    ADD COLUMN parcelas         INTEGER,
    ADD COLUMN valor_parcela    NUMERIC(10, 2),
    ADD COLUMN valor_pago       NUMERIC(10, 2),
    ADD COLUMN pix_copia_e_cola TEXT,
    ADD COLUMN pix_qr_base64    TEXT,
    ADD COLUMN pix_link         TEXT,
    ADD COLUMN expira_em        TIMESTAMP WITH TIME ZONE,
    ADD COLUMN evento_pendente  TEXT,
    ADD COLUMN versao           BIGINT NOT NULL DEFAULT 0;

CREATE INDEX ix_pagamento_status ON pagamento (status);
