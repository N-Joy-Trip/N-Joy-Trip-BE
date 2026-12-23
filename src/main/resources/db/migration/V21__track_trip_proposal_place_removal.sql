ALTER TABLE trip_proposal_place
    ADD COLUMN removal_requested BOOLEAN NOT NULL DEFAULT FALSE;
