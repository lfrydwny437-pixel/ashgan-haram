import { haversineDistanceMeters } from "./geo.js";

/**
 * Creates a logical directory network from published public Mawkib pins and shared service tags.
 * This is NOT Bluetooth/Wi-Fi/LoRa device mesh communication.
 */
export function buildMawkibNetwork(mawkibs, { maxDistanceMeters = 2500, minimumSharedServices = 1 } = {}) {
  const nodes = mawkibs.filter((m) => m.status === "published" && m.verificationStatus === "verified")
    .map((m) => {
      if (!m.id || !Number.isFinite(m.latitude) || !Number.isFinite(m.longitude)) throw new TypeError("Published Mawkib requires a public location");
      return { id: m.id, nameFa: m.nameFa, latitude: m.latitude, longitude: m.longitude, serviceTags: [...new Set(m.serviceTags ?? [])] };
    });
  const edges = [];
  for (let i = 0; i < nodes.length; i++) for (let j = i + 1; j < nodes.length; j++) {
    const a = nodes[i], b = nodes[j];
    const distanceMeters = haversineDistanceMeters(a, b);
    if (distanceMeters > maxDistanceMeters) continue;
    const sharedServices = a.serviceTags.filter((tag) => b.serviceTags.includes(tag));
    if (sharedServices.length < minimumSharedServices) continue;
    edges.push({ from: a.id, to: b.id, distanceMeters: Math.round(distanceMeters), sharedServices });
  }
  return { nodes, edges, kind: "logical-mawkib-directory-network" };
}

export function connectedMawkibClusters(network) {
  const adjacency = new Map(network.nodes.map((node) => [node.id, []]));
  for (const edge of network.edges) {
    adjacency.get(edge.from)?.push(edge.to);
    adjacency.get(edge.to)?.push(edge.from);
  }
  const visited = new Set(), result = [];
  for (const node of network.nodes) {
    if (visited.has(node.id)) continue;
    const stack = [node.id], cluster = [];
    visited.add(node.id);
    while (stack.length) {
      const current = stack.pop();
      cluster.push(current);
      for (const next of adjacency.get(current) ?? []) if (!visited.has(next)) {
        visited.add(next); stack.push(next);
      }
    }
    result.push(cluster);
  }
  return result;
}
