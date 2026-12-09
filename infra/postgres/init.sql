-- pgvector is available to future embedding columns and similarity indexes.
-- The current schema stores embeddings as text so H2-backed local development
-- shares the same migrations; switching the column to vector(...) is a migration,
-- not an application rewrite.
CREATE EXTENSION IF NOT EXISTS vector;
