-- Nobody can take the name of somebody else by changing its capitals. If two users
-- already have names like that, this fails and nothing changes: rename one first.
CREATE UNIQUE INDEX uq_app_users_username_any_case ON app_users (lower(username));

-- A web session belongs to a version. Changing the password starts another one, so
-- the sessions that were open stop working. The ones from before this column are 0.
ALTER TABLE app_users ADD COLUMN session_version INTEGER NOT NULL DEFAULT 0;
