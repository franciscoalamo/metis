"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";

import { route } from "@/lib/route";

declare global {
  interface Window {
    metisOpen?: (path: string) => void;
  }
}

export function NativeOpen() {
  const router = useRouter();

  useEffect(() => {
    const open = (path: string) => {
      if (
        typeof path !== "string" ||
        !path.startsWith("/") ||
        path.startsWith("//") ||
        path.includes("\\")
      )
        return;
      const target = new URL(path, window.location.origin);
      if (target.origin !== window.location.origin) return;
      router.push(route(`${target.pathname}${target.search}${target.hash}`));
    };
    window.metisOpen = open;
    return () => {
      if (window.metisOpen === open) delete window.metisOpen;
    };
  }, [router]);

  return null;
}
