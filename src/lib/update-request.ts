import { useSyncExternalStore } from "react";

import type { UpdateRequest } from "./native";

// Carries "show me the updates" from the notification (taken in __root.tsx) to UpdatePanel, which may be mounted
// already or only after the move to ./settings.

let current: UpdateRequest | null = null;
const listeners = new Set<() => void>();

const set = (next: UpdateRequest | null) => {
  current = next;
  listeners.forEach((l) => l());
};

export const setUpdateRequest = (request: UpdateRequest) => set(request);

/** The request, given out once: whoever takes it carries it out. */
export function claimUpdateRequest(): UpdateRequest | null {
  const request = current;
  if (request) set(null);
  return request;
}

export const subscribe = (listener: () => void) => {
  listeners.add(listener);
  return () => void listeners.delete(listener);
};

export const useUpdateRequest = () =>
  useSyncExternalStore(
    subscribe,
    () => current,
    () => null,
  );
