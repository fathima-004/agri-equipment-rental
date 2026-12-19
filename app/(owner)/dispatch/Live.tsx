"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";

export function Live() {
  const router = useRouter();
  useEffect(() => {
    const stream = new EventSource("/api/dispatch/stream");
    stream.onmessage = () => router.refresh();
    return () => stream.close();
  }, [router]);
  return null;
}
