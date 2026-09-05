-- Switch from OpenAI 1536-dim to Gemini 768-dim embeddings.
-- Drops existing embeddings; re-seed after running.

DROP INDEX IF EXISTS idx_chunks_embedding;
DELETE FROM document_chunks;
ALTER TABLE document_chunks ALTER COLUMN embedding TYPE vector(768);
CREATE INDEX idx_chunks_embedding ON document_chunks USING hnsw (embedding vector_cosine_ops);
