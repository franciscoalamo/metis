PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('e8c35e50-ea81-414e-8840-0fd17e221de4','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','drive-chat','openai-compatible','metis/demo',26272,1144,27416,0,0,0,6,'stop','9d8c5212-6b30-48d4-a382-2fdec1be8e6f',1796169338511);
COMMIT;
