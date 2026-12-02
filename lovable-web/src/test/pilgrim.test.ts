import { describe, expect, it } from "vitest";
import {
  createLocalMessage,
  normalizeAddress,
  emptyMawkib,
  saveMawkib,
  validateMawkib,
  type Mawkib,
} from "@/lib/pilgrim";
import { LOCAL_KEYS } from "@/lib/store";

const draft: Mawkib = {
  ...emptyMawkib(),
  id: "local-1",
  name: "موکب زائر",
  handle: "zaer",
  address: "کربلا",
  hours: "",
  description: "",
  services: ["آب"],
  local: true,
};
describe("local Mawkibs", () => {
  it("creates and updates a local Mawkib without duplicating it", () => {
    const created = saveMawkib([], draft);
    expect(created).toEqual([draft]);
    expect(saveMawkib(created, { ...draft, name: "موکب ویرایش‌شده" })).toEqual([
      { ...draft, name: "موکب ویرایش‌شده" },
    ]);
  });
  it("does not edit sample Mawkibs", () => {
    expect(saveMawkib([], { ...draft, local: false })).toEqual([]);
  });
  it("requires an address and at least one service", () => {
    expect(validateMawkib({ ...draft, address: " " })).not.toBeNull();
    expect(validateMawkib({ ...draft, services: [] })).not.toBeNull();
    expect(validateMawkib(draft)).toBeNull();
  });
});
describe("addressed offline messages", () => {
  it("normalizes handles without silently changing invalid recipients", () => {
    expect(normalizeAddress(" @ALI.1 ")).toBe("ali.1");
    expect(normalizeAddress("ali someone")).toBeNull();
    expect(normalizeAddress("a".repeat(21))).toBeNull();
  });
  it("stores messages only locally and never claims delivery", () => {
    const message = createLocalMessage("@Ali", " سلام ");
    expect(message?.address).toBe("ali");
    expect(message?.body).toBe("سلام");
    expect(message?.status).toBe("local");
  });
  it("rejects empty messages", () => {
    expect(createLocalMessage("ali", "  ")).toBeNull();
  });
  it("includes all new local data in device erasure", () => {
    expect(LOCAL_KEYS).toEqual(
      expect.arrayContaining(["ah.mawkibs", "ah.mawkibSaved", "ah.messages", "ah.messageDrafts"]),
    );
  });
});