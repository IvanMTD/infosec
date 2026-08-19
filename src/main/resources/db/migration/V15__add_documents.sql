CREATE TABLE IF NOT EXISTS document_node (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL,
    parent_id UUID REFERENCES document_node(id) ON DELETE CASCADE,
    department_role VARCHAR(16) NOT NULL,
    visibility VARCHAR(16) NOT NULL,
    creator_id INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS document_file (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL,
    object_name TEXT NOT NULL,
    description TEXT,
    node_id UUID NOT NULL REFERENCES document_node(id) ON DELETE CASCADE,
    department_role VARCHAR(16) NOT NULL,
    mime_type VARCHAR(128),
    size BIGINT NOT NULL,
    creator_id INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_document_node_parent ON document_node(parent_id);
CREATE INDEX IF NOT EXISTS idx_document_node_department ON document_node(department_role);
CREATE INDEX IF NOT EXISTS idx_document_file_node ON document_file(node_id);
CREATE INDEX IF NOT EXISTS idx_document_file_department ON document_file(department_role);
