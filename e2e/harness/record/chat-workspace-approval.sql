PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('cd8aadbd-d4f4-44ff-ac93-0c2c81b50645','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','workspace-chat','openai-compatible','metis/demo',27068,1287,28355,0,0,0,6,'stop','14c466f1-7b49-4584-a69e-b90a13586328',1796247702123);
COMMIT;
