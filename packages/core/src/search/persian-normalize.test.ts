import { describe, expect, it } from "vitest";
import { matchesPersianSearch, normalizePersianSearchText } from "./persian-normalize";

describe("normalizePersianSearchText", () => {
  it("normalizes Arabic Yeh/Kaf, marks and both Arabic digit forms", () => {
    expect(normalizePersianSearchText("كربلاء ۱۲٣")).toBe("کربلاء 123");
    expect(normalizePersianSearchText("مَوْكِب")).toBe("موکب");
  });

  it("treats zero-width non-joiners as searchable spaces", () => {
    expect(normalizePersianSearchText("خدمات‌رسانی")).toBe("خدمات رسانی");
  });

  it("supports partial search", () => {
    expect(matchesPersianSearch("موکب آب‌رسانی", "آب رسانی")).toBe(true);
  });
});
