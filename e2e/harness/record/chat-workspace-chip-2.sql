PRAGMA foreign_keys=OFF;
BEGIN;
INSERT INTO "ai_usage" ("id","user_id","workspace_id","feature","provider","model","input_tokens","output_tokens","total_tokens","cache_read_tokens","cache_write_tokens","reasoning_tokens","steps","finish_reason","run_id","created_at") VALUES ('8a5eb29a-4dcf-4ba6-89b5-154b22cd7ce5','f0c4be98-b2fd-59d7-b11e-c921e7d22615','39e2a274-68d1-5615-b91e-ed3087e0400f','workspace-chat','openai-compatible','metis/demo',25129,819,25948,0,0,0,3,'stop','faa9095f-066c-4ab9-bd7a-04c20d52c5a9',1796245102249);
COMMIT;
