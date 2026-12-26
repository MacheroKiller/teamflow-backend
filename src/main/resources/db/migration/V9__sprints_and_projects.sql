-- Everything added here has a default or can be null, so the previous version
-- of the backend can still insert rows if it has to be restored.

ALTER TABLE sprints
    ADD COLUMN goal VARCHAR(500),
    ADD COLUMN finished_at TIMESTAMPTZ;

-- What was left when a sprint finished. The stories go on somewhere else, so its
-- report needs to remember them as they were.
CREATE TABLE sprint_unfinished_stories (
    sprint_id BIGINT NOT NULL REFERENCES sprints(id) ON DELETE CASCADE,
    story_id BIGINT NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL,
    assignee_id BIGINT REFERENCES app_users(id) ON DELETE SET NULL,
    PRIMARY KEY (sprint_id, story_id)
);

CREATE INDEX idx_sprint_unfinished_stories_story_id ON sprint_unfinished_stories (story_id);

-- The changes of a project and of its sprints go in the same table, because its
-- ids tell an open board what it missed. Those have no story: they keep the name
-- of what changed, which can be deleted later.
ALTER TABLE story_changes
    ALTER COLUMN story_id DROP NOT NULL,
    ADD COLUMN subject VARCHAR(120),
    ADD CONSTRAINT chk_story_change_subject CHECK ((story_id IS NULL) = (subject IS NOT NULL));
