-- Everything added here has a default or is filled by a trigger, so the previous
-- version of the backend can still insert rows if it has to be restored.

ALTER TABLE app_users ADD COLUMN display_name VARCHAR(120);

CREATE TABLE sprints (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id BIGINT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED',
    starts_on DATE,
    ends_on DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_sprint_status CHECK (status IN ('PLANNED', 'ACTIVE', 'CLOSED')),
    CONSTRAINT chk_sprint_dates CHECK (ends_on >= starts_on)
);

CREATE INDEX idx_sprints_project_id ON sprints (project_id);
CREATE UNIQUE INDEX uq_sprints_active_per_project ON sprints (project_id) WHERE status = 'ACTIVE';

ALTER TABLE projects ADD COLUMN last_story_ref INT NOT NULL DEFAULT 0;

ALTER TABLE stories
    ADD COLUMN sprint_id BIGINT REFERENCES sprints(id) ON DELETE SET NULL, -- null = backlog
    ADD COLUMN ref INT,
    ADD COLUMN position INT NOT NULL DEFAULT 0,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN archived_at TIMESTAMPTZ;

-- The current stories were all on the board: they go to a first sprint, without
-- dates, in the order they were created.
INSERT INTO sprints (project_id, name, status)
SELECT id, 'Sprint 1', 'ACTIVE' FROM projects;

UPDATE stories s
SET sprint_id = numbered.sprint_id, ref = numbered.ref, position = numbered.position
FROM (
    SELECT st.id,
           sp.id AS sprint_id,
           row_number() OVER (PARTITION BY st.project_id ORDER BY st.id) AS ref,
           row_number() OVER (PARTITION BY st.project_id, st.status ORDER BY st.id) - 1 AS position
    FROM stories st
    JOIN sprints sp ON sp.project_id = st.project_id
) numbered
WHERE numbered.id = s.id;

UPDATE projects p
SET last_story_ref = (SELECT COALESCE(max(s.ref), 0) FROM stories s WHERE s.project_id = p.id);

ALTER TABLE stories
    ALTER COLUMN ref SET NOT NULL,
    ADD CONSTRAINT uq_stories_project_ref UNIQUE (project_id, ref);

CREATE INDEX idx_stories_sprint_id ON stories (sprint_id);

-- The number people see (#42) counts per project. Updating the project row makes
-- two stories created at once wait for each other, so a number never repeats.
CREATE FUNCTION assign_story_ref() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE projects SET last_story_ref = last_story_ref + 1
    WHERE id = NEW.project_id
    RETURNING last_story_ref INTO NEW.ref;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_stories_assign_ref
BEFORE INSERT ON stories
FOR EACH ROW EXECUTE FUNCTION assign_story_ref();
