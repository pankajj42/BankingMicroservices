import { create } from "zustand";

interface IdempotencyState {
  keys: Record<string, string>;
  ensureKey: (formId: string) => string;
  clearKey: (formId: string) => void;
}

export const useIdempotencyStore = create<IdempotencyState>((set, get) => ({
  keys: {},
  ensureKey: (formId) => {
    const existing = get().keys[formId];
    if (existing) {
      return existing;
    }

    const key = crypto.randomUUID();
    set((state) => ({ keys: { ...state.keys, [formId]: key } }));
    return key;
  },
  clearKey: (formId) => {
    set((state) => {
      const next = { ...state.keys };
      delete next[formId];
      return { keys: next };
    });
  },
}));

