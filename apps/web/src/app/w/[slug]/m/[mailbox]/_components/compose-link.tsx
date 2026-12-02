"use client";

import { useSearchParams } from "next/navigation";
import { useEffect } from "react";

import { useComposeStore } from "@/store/compose-store";

export function ComposeLink() {
  const compose = useSearchParams().get("compose");
  const open = useComposeStore((s) => s.open);

  useEffect(() => {
    if (compose !== "new") return;
    const url = new URL(window.location.href);
    url.searchParams.delete("compose");
    window.history.replaceState(null, "", `${url.pathname}${url.search}${url.hash}`);
    open("new");
  }, [compose, open]);

  return null;
}
