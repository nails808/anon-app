-- Account profile fields used by the website account page.
-- Existing app accounts get plan 'free' and a null name until set.
ALTER TABLE users ADD COLUMN name TEXT;
ALTER TABLE users ADD COLUMN plan TEXT NOT NULL DEFAULT 'free';
