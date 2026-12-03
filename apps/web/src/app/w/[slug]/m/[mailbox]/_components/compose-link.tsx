"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useEffectEvent } from "react";

import { route } from "@/lib/route";
import { useComposeStore } from "@/store/compose-store";

export function ComposeLink() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const compose = searchParams.get("compose");
  const open = useComposeStore((s) => s.open);

  const consume = useEffectEvent(() => {
    const rest = new URLSearchParams(searchParams);
    rest.delete("compose");
    const query = rest.toString();
    router.replace(route(query ? `${pathname}?${query}` : pathname), { scroll: false });
    open("new");
  });

  useEffect(() => {
    if (compose === "new") consume();
  }, [compose]);

  return null;
}
