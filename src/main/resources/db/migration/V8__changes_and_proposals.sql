-- Everything added here has a default or can be null, so the previous version
-- of the backend can still insert rows if it has to be restored.

ALTER TABLE personal_access_tokens
    ADD COLUMN kind VARCHAR(20) NOT NULL DEFAULT 'PROGRAM',
    ADD CONSTRAINT chk_personal_access_token_kind CHECK (kind IN ('PROGRAM', 'ASSISTANT'));

-- Both are set while a story is a proposal of an assistant.
ALTER TABLE stories
    ADD COLUMN proposed_by_token_id BIGINT REFERENCES personal_access_tokens(id),
    ADD COLUMN proposed_batch_id UUID,
    ADD CONSTRAINT chk_story_proposal
        CHECK ((proposed_by_token_id IS NULL) = (proposed_batch_id IS NULL));

CREATE INDEX idx_stories_proposed_batch_id ON stories (proposed_batch_id)
    WHERE proposed_batch_id IS NOT NULL;

-- Who changed what and when. Its ids only grow inside a project, because every
-- change waits for the previous one: they also tell an open board what it missed.
CREATE TABLE story_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id BIGINT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    story_id BIGINT NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
    author_id BIGINT NOT NULL REFERENCES app_users(id),
    token_id BIGINT REFERENCES personal_access_tokens(id), -- null = from the web
    batch_id UUID, -- everything that one request of a token did
    type VARCHAR(20) NOT NULL,
    fields JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    undone_at TIMESTAMPTZ
);

CREATE INDEX idx_story_changes_project_id ON story_changes (project_id, id);
CREATE INDEX idx_story_changes_story_id ON story_changes (story_id, id);
CREATE INDEX idx_story_changes_batch_id ON story_changes (batch_id) WHERE batch_id IS NOT NULL;
