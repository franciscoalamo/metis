import { isRateLimitError } from "@/lib/errors/sanitize-error";

const MAX_CONCURRENT = 6;
const ATTEMPTS = 4;
const RETRY_BASE_MS = 400;

interface Lane {
  active: number;
  waiting: (() => void)[];
}

const lanes = new Map<string, Lane>();

async function enter(account: string): Promise<Lane> {
  let lane = lanes.get(account);
  if (!lane) {
    lane = { active: 0, waiting: [] };
    lanes.set(account, lane);
  }
  if (lane.active >= MAX_CONCURRENT) {
    const queue = lane.waiting;
    await new Promise<void>((resolve) => {
      queue.push(resolve);
    });
  } else {
    lane.active += 1;
  }
  return lane;
}

function leave(account: string, lane: Lane): void {
  const next = lane.waiting.shift();
  if (next) {
    next();
    return;
  }
  lane.active -= 1;
  if (lane.active === 0 && lanes.get(account) === lane) lanes.delete(account);
}

function pause(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

export async function gmailCall<T>(account: string, run: () => Promise<T>): Promise<T> {
  /* oxlint-disable eslint/no-await-in-loop -- one attempt at a time, each retry after its wait */
  for (let attempt = 1; ; attempt += 1) {
    const lane = await enter(account);
    try {
      return await run();
    } catch (err) {
      if (attempt >= ATTEMPTS || !isRateLimitError(err)) throw err;
    } finally {
      leave(account, lane);
    }
    const wait = Math.round(RETRY_BASE_MS * 2 ** (attempt - 1) * (0.5 + Math.random()));
    console.warn(`[gmail] rate limited, retry ${attempt} of ${ATTEMPTS - 1} in ${wait} ms`);
    await pause(wait);
  }
  /* oxlint-enable eslint/no-await-in-loop */
}
