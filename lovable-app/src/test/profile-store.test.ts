import { describe, expect, it } from "vitest";
import { cleanHandle, LOCAL_KEYS } from "@/lib/store";

describe("profile handle", () => {
  it("strips invalid characters and lowercases", () => {
    expect(cleanHandle("Ali Fa@!r_1")).toBe("alifar_1");
  });
  it("caps handle at 20 chars", () => {
    expect(cleanHandle("a".repeat(30))).toHaveLength(20);
  });
  it("wipe covers profile and settings", () => {
    expect(LOCAL_KEYS).toEqual(expect.arrayContaining(["ah.profile", "ah.settings", "ah.saved"]));
  });
});