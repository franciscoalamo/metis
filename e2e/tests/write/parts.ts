export type WritePart = "1" | "2";

export const WRITE_PART: WritePart | undefined =
  process.env.E2E_WRITE_PART === "1" || process.env.E2E_WRITE_PART === "2"
    ? process.env.E2E_WRITE_PART
    : undefined;

export function inPart(part: WritePart) {
  return WRITE_PART === undefined || WRITE_PART === part;
}
