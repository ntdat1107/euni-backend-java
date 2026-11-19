-- ============================================================================
-- V6__Add_Library_Materials_RAG.sql
-- Tích hợp cơ sở dữ liệu Vector và lưu trữ học liệu phục vụ RAG (Bước 5 - Đề cương chi tiết học phần)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS library_materials (
    id BIGSERIAL PRIMARY KEY,
    book_code VARCHAR(50) UNIQUE,
    title VARCHAR(500) NOT NULL,
    author VARCHAR(300),
    publisher VARCHAR(300),
    publish_year VARCHAR(20),
    quantity VARCHAR(20),
    price VARCHAR(50),
    major VARCHAR(200),
    specialization VARCHAR(200),
    shelf_code VARCHAR(100),
    ddc_code VARCHAR(50),
    description TEXT,
    subjects JSONB,
    table_of_contents JSONB,
    content_to_embed TEXT NOT NULL,
    embedding vector(768),
    language VARCHAR(10) DEFAULT 'vi',
    has_online_enrichment BOOLEAN DEFAULT FALSE,
    online_source VARCHAR(100),
    is_deleted BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_lib_mat_shelf ON library_materials(shelf_code);
CREATE INDEX IF NOT EXISTS idx_lib_mat_ddc ON library_materials(ddc_code);
CREATE INDEX IF NOT EXISTS idx_lib_mat_major ON library_materials(major);
CREATE INDEX IF NOT EXISTS idx_lib_mat_language ON library_materials(language);

CREATE INDEX IF NOT EXISTS idx_lib_mat_fts ON library_materials USING gin(
    to_tsvector('simple', title || ' ' || coalesce(author, '') || ' ' || coalesce(description, '') || ' ' || coalesce(content_to_embed, ''))
);

CREATE INDEX IF NOT EXISTS idx_lib_mat_embedding ON library_materials USING hnsw (embedding vector_cosine_ops);
