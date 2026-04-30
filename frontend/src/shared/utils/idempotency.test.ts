import { useIdempotencyStore } from "./idempotency";

describe("idempotency store", () => {
  afterEach(() => {
    useIdempotencyStore.setState({ keys: {} });
  });

  it("keeps one key per form until cleared", () => {
    const first = useIdempotencyStore.getState().ensureKey("deposit");
    const second = useIdempotencyStore.getState().ensureKey("deposit");

    expect(first).toBe(second);

    useIdempotencyStore.getState().clearKey("deposit");

    const third = useIdempotencyStore.getState().ensureKey("deposit");
    expect(third).not.toBe(first);
  });
});

