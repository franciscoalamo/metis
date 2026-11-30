"use client";

import { useEffect, useState } from "react";

export function useSeenOnce(key: unknown, ready = true): [boolean, (node: Element | null) => void] {
  const [seenKey, setSeenKey] = useState<{ key: unknown } | null>(null);
  const [node, setNode] = useState<Element | null>(null);
  const seen = seenKey !== null && seenKey.key === key;

  useEffect(() => {
    if (!node || seen || !ready) return undefined;
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) setSeenKey({ key });
    });
    observer.observe(node);
    return () => observer.disconnect();
  }, [node, key, seen, ready]);

  return [seen, setNode];
}
