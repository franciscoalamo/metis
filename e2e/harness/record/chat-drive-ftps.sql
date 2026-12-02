PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('caa3630b-1985-4ebb-98b7-6ebce89f9c7c','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','drive-chat','openai-compatible','metis/demo',37186,1623,38809,0,0,0,10,'stop','5db882ad-3d4f-45d3-9796-6f86a1c0e158',1796249869355);
COMMIT;
