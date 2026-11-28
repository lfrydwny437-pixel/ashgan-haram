import { haversineDistanceMeters } from "./geo.js";

class PriorityQueue {
  items = [];
  push(item) {
    const a = this.items; a.push(item); let i = a.length - 1;
    while (i > 0) { const p = Math.floor((i - 1) / 2); if (a[p].priority <= item.priority) break; a[i] = a[p]; i = p; }
    a[i] = item;
  }
  pop() {
    const a = this.items;
    if (!a.length) return null;
    const first = a[0], last = a.pop();
    if (a.length && last) {
      let i = 0;
      while (true) {
        const left = i * 2 + 1, right = left + 1;
        if (left >= a.length) break;
        const child = right < a.length && a[right].priority < a[left].priority ? right : left;
        if (a[child].priority >= last.priority) break;
        a[i] = a[child]; i = child;
      }
      a[i] = last;
    }
    return first;
  }
  get size() { return this.items.length; }
}

/**
 * Graph format:
 * nodes: [{id, latitude, longitude, accessibilityTags?}]
 * edges: [{from, to, distanceMeters, oneWay?, accessible?}]
 * Distances must be physical meters. Missing graph data means no real route can be calculated.
 */
export function buildPedestrianGraph(nodes, edges, { accessibility = false } = {}) {
  const nodeMap = new Map();
  const adjacency = new Map();
  for (const node of nodes) {
    if (!node?.id || nodeMap.has(node.id)) throw new TypeError("Every route node needs a unique id");
    const lat = Number(node.latitude), lon = Number(node.longitude);
    if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) {
      throw new RangeError("Invalid route-node coordinate");
    }
    nodeMap.set(node.id, node);
    adjacency.set(node.id, []);
  }
  for (const edge of edges) {
    if (!nodeMap.has(edge.from) || !nodeMap.has(edge.to) || edge.from === edge.to) throw new TypeError("Invalid route edge");
    if (accessibility && edge.accessible === false) continue;
    const weight = Number(edge.distanceMeters);
    if (!Number.isFinite(weight) || weight <= 0) throw new RangeError("Pedestrian edge distance must be positive meters");
    adjacency.get(edge.from).push({ to: edge.to, distanceMeters: weight });
    if (edge.oneWay !== true) adjacency.get(edge.to).push({ to: edge.from, distanceMeters: weight });
  }
  return { nodes: nodeMap, adjacency };
}

export function shortestPedestrianPath(graph, startId, goalId, { algorithm = "astar" } = {}) {
  if (!graph?.nodes?.has(startId) || !graph.nodes.has(goalId)) throw new TypeError("Unknown route endpoint");
  if (!["astar", "dijkstra"].includes(algorithm)) throw new TypeError("Unknown route algorithm");
  if (startId === goalId) return { nodeIds: [startId], distanceMeters: 0, visitedNodes: 0 };
  const heuristic = algorithm === "astar"
    ? (id) => haversineDistanceMeters(
        { latitude: graph.nodes.get(id).latitude, longitude: graph.nodes.get(id).longitude },
        { latitude: graph.nodes.get(goalId).latitude, longitude: graph.nodes.get(goalId).longitude }
      )
    : () => 0;
  const queue = new PriorityQueue(), previous = new Map(), costs = new Map([[startId, 0]]), visited = new Set();
  queue.push({ id: startId, priority: heuristic(startId) });
  while (queue.size) {
    const current = queue.pop().id;
    if (visited.has(current)) continue;
    visited.add(current);
    if (current === goalId) {
      const nodeIds = [goalId]; let cursor = goalId;
      while (previous.has(cursor)) { cursor = previous.get(cursor); nodeIds.push(cursor); }
      return { nodeIds: nodeIds.reverse(), distanceMeters: costs.get(goalId), visitedNodes: visited.size };
    }
    for (const edge of graph.adjacency.get(current) ?? []) {
      const nextCost = costs.get(current) + edge.distanceMeters;
      if (nextCost < (costs.get(edge.to) ?? Infinity)) {
        costs.set(edge.to, nextCost);
        previous.set(edge.to, current);
        queue.push({ id: edge.to, priority: nextCost + heuristic(edge.to) });
      }
    }
  }
  return null;
}

/** Straight-line estimates are not walking directions. */
export function estimateStraightLineDistanceMeters(from, to) {
  return haversineDistanceMeters(from, to);
}
