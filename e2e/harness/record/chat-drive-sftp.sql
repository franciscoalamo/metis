PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('f6dfc3f5-5520-40a1-a642-daefe125ced2','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','drive-chat','openai-compatible','metis/demo',26304,1078,27382,0,0,0,6,'stop','70cd5b7c-f6df-4b45-b55a-0c243bce4e2a',1796169370532);
COMMIT;
