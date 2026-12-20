-- Preserve existing order evidence while adding profile and catalog image categories.
ALTER TABLE media DROP CONSTRAINT IF EXISTS media_category_check;
ALTER TABLE media ADD CONSTRAINT media_category_check
  CHECK (category IN ('SCALE','HANDOVER','COMPLAINT','AVATAR','COVER','PRODUCT'));
