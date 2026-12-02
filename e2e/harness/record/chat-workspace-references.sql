PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('29b08bc5-8f5f-4f1d-9ce5-4418ad7bb542','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','workspace-chat','openai-compatible','metis/demo',23848,1159,25007,0,0,0,3,'stop','ea2379af-f61c-4247-9802-d88a34f911d4',1796245058667);
COMMIT;
