PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('14d331f6-cffc-4063-b77a-eb6bda61f201','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','workspace-chat','openai-compatible','metis/demo',10841,582,11423,0,0,0,2,'stop','64f3cb51-527e-46a7-a55d-fd69f80ee0b7',1796245077577);
COMMIT;
