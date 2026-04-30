interface JwtPayload {
  sub?: string;
  email?: string;
  exp?: number;
}

export function parseJwt(token: string): JwtPayload {
  try {
    const payloadSegment = token.split(".")[1];
    if (!payloadSegment) {
      return {};
    }

    const base64 = payloadSegment.replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), "=");
    const decoded = atob(padded);

    return JSON.parse(decoded) as JwtPayload;
  } catch {
    return {};
  }
}

