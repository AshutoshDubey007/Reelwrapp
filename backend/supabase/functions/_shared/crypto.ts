// Cryptographic helpers for Supabase Edge Functions (Deno Web Crypto API).
// Uses SHA-256 for single-use OAuth state storage and AES-256-GCM for server-side token encryption.

export function encodeBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

export function encodeJsonBase64Url(value: unknown): string {
  const bytes = new TextEncoder().encode(JSON.stringify(value));
  return encodeBase64Url(bytes);
}

export function randomStateToken(byteLength = 32): string {
  const buf = new Uint8Array(byteLength);
  crypto.getRandomValues(buf);
  return encodeBase64Url(buf);
}

export async function sha256Hex(input: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function deriveAesKey(rawSecret: string): Promise<CryptoKey> {
  const trimmed = rawSecret.trim();
  let keyBytes: Uint8Array;
  if (/^[0-9a-fA-F]{64}$/.test(trimmed)) {
    keyBytes = new Uint8Array(32);
    for (let i = 0; i < 32; i++) {
      keyBytes[i] = parseInt(trimmed.slice(i * 2, i * 2 + 2), 16);
    }
  } else {
    const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(trimmed));
    keyBytes = new Uint8Array(hash);
  }
  return crypto.subtle.importKey("raw", keyBytes, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
}

export async function encryptToken(
  plaintext: string,
  encryptionSecret: string
): Promise<{ ciphertextB64: string; ivB64: string }> {
  if (!encryptionSecret.trim()) {
    throw new Error("Missing TOKEN_ENCRYPTION_KEY environment secret");
  }
  const key = await deriveAesKey(encryptionSecret);
  const iv = new Uint8Array(12);
  crypto.getRandomValues(iv);
  const encrypted = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv },
    key,
    new TextEncoder().encode(plaintext)
  );
  return {
    ciphertextB64: encodeBase64Url(new Uint8Array(encrypted)),
    ivB64: encodeBase64Url(iv),
  };
}

export async function decryptToken(
  ciphertextB64: string,
  ivB64: string,
  encryptionSecret: string
): Promise<string> {
  if (!encryptionSecret.trim()) {
    throw new Error("Missing TOKEN_ENCRYPTION_KEY environment secret");
  }
  const key = await deriveAesKey(encryptionSecret);
  const decode = (b64u: string): Uint8Array => {
    const pad = b64u.length % 4 === 0 ? "" : "=".repeat(4 - (b64u.length % 4));
    const bin = atob(b64u.replace(/-/g, "+").replace(/_/g, "/") + pad);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  };
  const decrypted = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: decode(ivB64) },
    key,
    decode(ciphertextB64)
  );
  return new TextDecoder().decode(decrypted);
}
