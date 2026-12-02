import type {
  LanguageModelV4,
  LanguageModelV4Middleware,
  LanguageModelV4StreamPart,
} from "@ai-sdk/provider";
import { wrapLanguageModel } from "ai";

function hasEmptyInput(part: { type: string }): part is { type: "tool-call"; input: string } {
  return (
    part.type === "tool-call" &&
    "input" in part &&
    typeof part.input === "string" &&
    part.input.trim() === ""
  );
}

function withObjectInput<P extends { type: string }>(part: P): P {
  return hasEmptyInput(part) ? { ...part, input: "{}" } : part;
}

const emptyToolInput: LanguageModelV4Middleware = {
  specificationVersion: "v4",
  wrapGenerate: async ({ doGenerate }) => {
    const result = await doGenerate();
    return { ...result, content: result.content.map(withObjectInput) };
  },
  wrapStream: async ({ doStream }) => {
    const result = await doStream();
    return {
      ...result,
      stream: result.stream.pipeThrough(
        new TransformStream<LanguageModelV4StreamPart, LanguageModelV4StreamPart>({
          transform(part, controller) {
            controller.enqueue(withObjectInput(part));
          },
        }),
      ),
    };
  },
};

export function withEmptyToolInput(model: LanguageModelV4): LanguageModelV4 {
  return wrapLanguageModel({ model, middleware: emptyToolInput });
}
