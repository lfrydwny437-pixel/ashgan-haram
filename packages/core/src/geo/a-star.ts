import { haversineMeters, type GeoPoint } from "./haversine";

export interface PedestrianNode extends GeoPoint {
  id: string;
}

export interface PedestrianEdge {
  from: string;
  to: string;
  weightMeters: number;
  /** Set false when a verified source marks this segment unavailable. */
  enabled?: boolean;
}

export interface PedestrianGraph {
  nodes: readonly PedestrianNode[];
  edges: readonly PedestrianEdge[];
}

export interface PedestrianPath {
  nodeIds: string[];
  costMeters: number;
  algorithm: "astar" | "dijkstra";
}

interface QueueEntry {
  id: string;
  priority: number;
}

class MinPriorityQueue {
  private readonly items: QueueEntry[] = [];

  get size(): number {
    return this.items.length;
  }

  push(item: QueueEntry): void {
    this.items.push(item);
    let index = this.items.length - 1;
    while (index > 0) {
      const parent = Math.floor((index - 1) / 2);
      if (this.items[parent]!.priority <= this.items[index]!.priority) break;
      [this.items[parent], this.items[index]] = [this.items[index]!, this.items[parent]!];
      index = parent;
    }
  }

  pop(): QueueEntry | undefined {
    if (this.items.length === 0) return undefined;
    const first = this.items[0]!;
    const last = this.items.pop()!;
    if (this.items.length > 0) {
      this.items[0] = last;
      let index = 0;
      while (true) {
        const left = index * 2 + 1;
        const right = left + 1;
        let smallest = index;
        if (left < this.items.length && this.items[left]!.priority < this.items[smallest]!.priority) {
          smallest = left;
        }
        if (right < this.items.length && this.items[right]!.priority < this.items[smallest]!.priority) {
          smallest = right;
        }
        if (smallest === index) break;
        [this.items[index], this.items[smallest]] = [this.items[smallest]!, this.items[index]!];
        index = smallest;
      }
    }
    return first;
  }
}

/**
 * Find a route through a supplied, trusted pedestrian graph.
 * Edges are directed; add a reverse edge for two-way paths.
 * If an edge weight is shorter than its straight-line segment, use Dijkstra
 * (zero heuristic) so A* cannot return a non-optimal route.
 */
export function findPedestrianPath(
  graph: PedestrianGraph,
  startId: string,
  goalId: string,
): PedestrianPath | null {
  const nodes = new Map<string, PedestrianNode>();
  for (const node of graph.nodes) {
    if (!node.id || nodes.has(node.id)) throw new Error("Graph node IDs must be unique and non-empty");
    // Reuse the geo validator.
    haversineMeters(node, node);
    nodes.set(node.id, node);
  }

  const start = nodes.get(startId);
  const goal = nodes.get(goalId);
  if (!start || !goal) throw new Error("Start and goal must exist in the pedestrian graph");
  if (startId === goalId) return { nodeIds: [startId], costMeters: 0, algorithm: "astar" };

  const adjacency = new Map<string, Array<{ id: string; weight: number }>>();
  for (const id of nodes.keys()) adjacency.set(id, []);

  let heuristicIsSafe = true;
  for (const edge of graph.edges) {
    if (edge.enabled === false) continue;
    const from = nodes.get(edge.from);
    const to = nodes.get(edge.to);
    if (!from || !to) throw new Error("Every edge endpoint must exist in the graph");
    if (!Number.isFinite(edge.weightMeters) || edge.weightMeters < 0) {
      throw new RangeError("Edge weights must be finite and non-negative");
    }
    if (edge.weightMeters + 0.5 < haversineMeters(from, to)) heuristicIsSafe = false;
    adjacency.get(edge.from)!.push({ id: edge.to, weight: edge.weightMeters });
  }

  const heuristic = (id: string) => (heuristicIsSafe ? haversineMeters(nodes.get(id)!, goal) : 0);
  const queue = new MinPriorityQueue();
  const cameFrom = new Map<string, string>();
  const costSoFar = new Map<string, number>([[startId, 0]]);
  queue.push({ id: startId, priority: heuristic(startId) });

  while (queue.size > 0) {
    const current = queue.pop()!;
    const currentCost = costSoFar.get(current.id);
    if (currentCost === undefined) continue;

    // Ignore stale queue entries after a better path has been discovered.
    if (current.priority > currentCost + heuristic(current.id) + 1e-7) continue;

    if (current.id === goalId) {
      const path = [goalId];
      let cursor = goalId;
      while (cursor !== startId) {
        const previous = cameFrom.get(cursor);
        if (!previous) return null;
        path.push(previous);
        cursor = previous;
      }
      path.reverse();
      return {
        nodeIds: path,
        costMeters: currentCost,
        algorithm: heuristicIsSafe ? "astar" : "dijkstra",
      };
    }

    for (const edge of adjacency.get(current.id) ?? []) {
      const nextCost = currentCost + edge.weight;
      const knownCost = costSoFar.get(edge.id);
      if (knownCost === undefined || nextCost < knownCost) {
        costSoFar.set(edge.id, nextCost);
        cameFrom.set(edge.id, current.id);
        queue.push({ id: edge.id, priority: nextCost + heuristic(edge.id) });
      }
    }
  }

  return null;
}
