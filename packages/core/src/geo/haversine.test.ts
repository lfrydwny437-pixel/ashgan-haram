import { describe, expect, it } from "vitest";
import { haversineMeters } from "./haversine";

describe("haversineMeters", () => {
  it("returns zero for identical coordinates", () => {
    expect(haversineMeters({ latitude: 32.6, longitude: 44.0 }, { latitude: 32.6, longitude: 44.0 })).toBe(0);
  });

  it("calculates an approximate one-degree equatorial longitude distance", () => {
    expect(haversineMeters({ latitude: 0, longitude: 0 }, { latitude: 0, longitude: 1 })).toBeCloseTo(111_195, -1);
  });

  it("rejects invalid coordinates", () => {
    expect(() => haversineMeters({ latitude: 91, longitude: 0 }, { latitude: 0, longitude: 0 })).toThrow(RangeError);
  });
});
