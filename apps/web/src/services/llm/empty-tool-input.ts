import type { LanguageModelV4, LanguageModelV4StreamPart } from "@ai-sdk/provider";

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

export function withEmptyToolInput(model: LanguageModelV4): LanguageModelV4 {
  const doGenerate: LanguageModelV4["doGenerate"] = async (options) => {
    const result = await model.doGenerate(options);
    return { ...result, content: result.content.map(withObjectInput) };
  };
  const doStream: LanguageModelV4["doStream"] = async (options) => {
    const result = await model.doStream(options);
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
  };
  return new Proxy(model, {
    get(target, property) {
      if (property === "doGenerate") return doGenerate;
      if (property === "doStream") return doStream;
      return Reflect.get(target, property);
    },
  });
}
