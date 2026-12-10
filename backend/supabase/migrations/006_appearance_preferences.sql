-- Non-destructive migration to persist cross-device WrappiZ appearance preferences
-- on the authenticated user's profile row (RLS already scoped to auth.uid() = id).

ALTER TABLE profiles
  ADD COLUMN IF NOT EXISTS appearance_preferences JSONB;
