import { useAuthStore } from "./authStore";

function buildJwt(payload: Record<string, unknown>) {
  const toBase64 = (value: string) => btoa(value).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
  return `${toBase64(JSON.stringify({ alg: "none", typ: "JWT" }))}.${toBase64(JSON.stringify(payload))}.`;
}

describe("authStore", () => {
  afterEach(() => {
    useAuthStore.getState().logout();
  });

  it("stores decoded user fields on login", () => {
    const token = buildJwt({ sub: "user-1", email: "test@example.com" });

    useAuthStore.getState().login(token);

    expect(useAuthStore.getState().token).toBe(token);
    expect(useAuthStore.getState().userId).toBe("user-1");
    expect(useAuthStore.getState().email).toBe("test@example.com");
  });
});

