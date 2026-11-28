import { describe, expect, it } from "vitest";
import { findPedestrianPath } from "./a-star";
import type { PedestrianGraph } from "./a-star";

const graph: PedestrianGraph = {
  nodes: [
    { id: "start", latitude: 0, longitude: 0 },
    { id: "middle", latitude: 0, longitude: 0.01 },
    { id: "goal", latitude: 0, longitude: 0.02 },
  ],
  edges: [
    { from: "start", to: "goal", weightMeters: 3_000 },
    { from: "start", to: "middle", weightMeters: 1_120 },
    { from: "middle", to: "goal", weightMeters: 1_120 },
  ],
};

describe("findPedestrianPath", () => {
  it("chooses the lower-cost verified graph path", () => {
    const result = findPedestrianPath(graph, "start", "goal");
    expect(result?.nodeIds).toEqual(["start", "middle", "goal"]);
    expect(result?.costMeters).toBe(2_240);
    expect(result?.algorithm).toBe("astar");
  });

  it("returns null when no path exists", () => {
    const result = findPedestrianPath({ nodes: graph.nodes, edges: [] }, "start", "goal");
    expect(result).toBeNull();
  });

  it("falls back to Dijkstra when an edge cost invalidates the distance heuristic", () => {
    const result = findPedestrianPath({
      nodes: graph.nodes,
      edges: [{ from: "start", to: "goal", weightMeters: 100 }],
    }, "start", "goal");
    expect(result?.algorithm).toBe("dijkstra");
  });

  it("rejects an edge with an unknown endpoint", () => {
    expect(() => findPedestrianPath({
      nodes: graph.nodes,
      edges: [{ from: "start", to: "missing", weightMeters: 10 }],
    }, "start", "goal")).toThrow();
  });
});
