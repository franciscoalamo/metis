PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('28e168b5-7e1d-45bb-90b1-1b887c3fbc8b','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','drive-chat','openai-compatible','metis/demo',18932,1463,20395,0,0,0,5,'stop','0e273b4e-e537-4b42-b899-7b9167a35879',1796249844459);
COMMIT;
