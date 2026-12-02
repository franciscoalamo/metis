PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('24a35993-f6f7-4bb3-98ac-9df08598ccae','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','drive-chat','openai-compatible','metis/demo',42010,3238,45248,0,0,0,9,'stop','fdf491f4-0df1-41c6-aa63-437fd67ea082',1796249888519);
COMMIT;
