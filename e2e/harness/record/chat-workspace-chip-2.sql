PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('60d6d4db-3997-4366-ac69-3ed4b9dc7538','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','workspace-chat','openai-compatible','metis/demo',25129,819,25948,0,0,0,3,'stop','4f8b7e0b-2146-426e-ad09-0787b050bd46',1796251694216);
COMMIT;
