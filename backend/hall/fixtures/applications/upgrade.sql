WITH seeded AS (
    SELECT track, definition
    FROM application_forms f
    WHERE version = 1 AND created_by IS NULL
      AND (track, md5(definition::text)) IN (
          ('northbound', 'e12ba17ad12c2f427e17f20b619ae272'),
          ('hearthbound', '23e1912bd69477372f76bd5060d45e63')
      )
      AND NOT EXISTS (SELECT FROM application_forms newer WHERE newer.track = f.track AND newer.version > 1)
      AND NOT EXISTS (SELECT FROM application_form_drafts draft WHERE draft.track = f.track)
      AND NOT EXISTS (SELECT FROM application_settings WHERE document #>> ARRAY['tracks', f.track, 'form_version'] IS NOT NULL)
), published AS (
    INSERT INTO application_forms (track, version, definition)
    SELECT track, 2,
        jsonb_set(jsonb_set(jsonb_set(definition,
            '{pages,1,questions,1,required}', 'true'),
            '{pages,1,questions,1,condition}', '{"question":"account","value":"alt"}'),
            '{pages,2,questions,4,label}', '"Know anyone in Odyssey? Anything else?"')
        #- '{pages,2,questions,3}'
        #- '{pages,1,questions,1,description}'
    FROM seeded
    ON CONFLICT DO NOTHING
    RETURNING track, version
)
INSERT INTO application_events (kind, data)
SELECT 'form_created', jsonb_build_object('track', track, 'version', version) FROM published;
INSERT INTO application_settings(document) VALUES ('{
    "channels":{"apply_channel":"12","review_channel":"13"},
    "tracks":{"northbound":{"open":true,"form_version":null,"role_set":"northbound","role_set_when":"joined"},
        "community":{"open":true,"form_version":1,"role_set":"community","role_set_when":"accepted"}}
}');
