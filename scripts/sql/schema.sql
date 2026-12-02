-- Script de referência do schema e carga inicial do banco PostgreSQL (Cloud SQL)
-- As tabelas também são sincronizadas automaticamente pelo Hibernate (ddl-auto=update)
-- e o estoque-service popula o catálogo inicial caso a tabela produtos esteja vazia.

CREATE TABLE IF NOT EXISTS produtos (
    id UUID PRIMARY KEY,
    item TEXT NOT NULL UNIQUE,
    quantidade INTEGER NOT NULL,
    preco DOUBLE PRECISION NOT NULL DEFAULT 299.90
);

CREATE TABLE IF NOT EXISTS pedidos (
    id UUID PRIMARY KEY,
    item TEXT NOT NULL,
    quantidade INTEGER NOT NULL,
    status VARCHAR(255) NOT NULL,
    valor_total DOUBLE PRECISION NOT NULL DEFAULT 0.0
);

-- Exemplo de consultas de auditoria para o Cloud SQL Studio:
-- SELECT * FROM produtos ORDER BY item;
-- SELECT * FROM pedidos;
