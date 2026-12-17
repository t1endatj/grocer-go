-- Same bytes uploaded under different URLs must still compare as the same proof.
ALTER TABLE media ADD COLUMN IF NOT EXISTS sha256 varchar(64);
