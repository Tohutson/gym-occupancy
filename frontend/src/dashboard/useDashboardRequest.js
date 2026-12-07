import { useEffect, useState } from "react";

export const REFRESH_INTERVAL_MS = 5 * 60 * 1000;

export function useDashboardRequest(request, refreshInterval) {
  const [result, setResult] = useState({ data: null, failed: false });
  const [retryCount, setRetryCount] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    let inFlight = false;

    async function load() {
      if (inFlight) return;
      inFlight = true;
      try {
        const data = await request(controller.signal);
        if (!controller.signal.aborted) setResult({ data, failed: false });
      } catch {
        // Keep the last successful response available when a refresh fails.
        if (!controller.signal.aborted) setResult((previous) => ({ ...previous, failed: true }));
      } finally {
        inFlight = false;
      }
    }

    load();
    const timer = refreshInterval ? window.setInterval(load, refreshInterval) : undefined;
    return () => {
      controller.abort();
      window.clearInterval(timer);
    };
  }, [retryCount, refreshInterval, request]);

  return { ...result, retry: () => setRetryCount((previous) => previous + 1) };
}
