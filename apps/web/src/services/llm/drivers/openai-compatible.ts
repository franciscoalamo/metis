import "server-only";
import { createOpenAICompatible } from "@ai-sdk/openai-compatible";

import type { OpenAICompatibleLLMConfig } from "@/config/schema";

import { withEmptyToolInput } from "../empty-tool-input";
import type { LlmDriver } from "../types";

export function createOpenAiCompatibleDriver(cfg: OpenAICompatibleLLMConfig): LlmDriver {
  const provider = createOpenAICompatible({
    name: cfg.name ?? "openai-compatible",
    baseURL: cfg.baseUrl,
    apiKey: cfg.apiKey,
    supportsStructuredOutputs: cfg.structuredOutputs,
  });
  return {
    chat: withEmptyToolInput(provider(cfg.chatModel)),
    smartReply: withEmptyToolInput(provider(cfg.smartReplyModel)),
    classifier: withEmptyToolInput(provider(cfg.classifierModel)),
    summary: withEmptyToolInput(provider(cfg.summaryModel)),
  };
}
