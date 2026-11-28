import { describe, expect, it } from "vitest";
import { buildMawkibNetwork } from "./build-mawkib-network";

describe("buildMawkibNetwork", () => {
  it("connects only nearby published Mawkibs that share a service", () => {
    const network = buildMawkibNetwork([
      { id: "a", name: "A", latitude: 32.6, longitude: 44, publicationStatus: "published", verificationStatus: "verified", serviceTags: ["water", "rest"] },
      { id: "b", name: "B", latitude: 32.601, longitude: 44, publicationStatus: "published", verificationStatus: "pending", serviceTags: ["water"] },
      { id: "c", name: "C", latitude: 32.63, longitude: 44, publicationStatus: "published", verificationStatus: "verified", serviceTags: ["water"] },
      { id: "draft", name: "Draft", latitude: 32.6005, longitude: 44, publicationStatus: "draft", verificationStatus: "pending", serviceTags: ["water"] },
    ]);

    expect(network.nodes.map((node) => node.id)).toEqual(["a", "b", "c"]);
    expect(network.edges).toHaveLength(1);
    expect(network.edges[0]?.sharedServices).toEqual(["water"]);
  });

  it("rejects invalid radius", () => {
    expect(() => buildMawkibNetwork([], 0)).toThrow(RangeError);
  });
});
