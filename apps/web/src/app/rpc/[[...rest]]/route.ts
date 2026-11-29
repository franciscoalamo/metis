import { onError } from "@orpc/server";
import { RPCHandler } from "@orpc/server/fetch";

import { maintenanceResponse } from "@/maintenance/response";
import { router } from "@/server/routes";

const EVENT_KEEP_ALIVE_MS = 20_000;

const handler = new RPCHandler(router, {
  eventIteratorKeepAliveInterval: EVENT_KEEP_ALIVE_MS,
  interceptors: [
    onError((error) => {
      console.error("[orpc]", error);
    }),
  ],
});

async function handleRequest(request: Request) {
  const closed = maintenanceResponse(false, request.url);
  if (closed) return closed;

  const { response } = await handler.handle(request, {
    prefix: "/rpc",
    context: {},
  });

  if (response?.headers.get("content-type")?.startsWith("text/event-stream")) {
    response.headers.set("cache-control", "no-cache, no-transform");
    response.headers.set("x-accel-buffering", "no");
  }

  return response ?? new Response("Not found", { status: 404 });
}

export const HEAD = handleRequest;
export const GET = handleRequest;
export const POST = handleRequest;
export const PUT = handleRequest;
export const PATCH = handleRequest;
export const DELETE = handleRequest;
