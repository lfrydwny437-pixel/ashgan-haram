import { haversineDistanceMeters } from "./geo.js";

function normalizedTag(tag) {
  return String(tag ?? "").trim().toLocaleLowerCase("fa");
}

/**
 * Builds an informational network from published Mawkib records, nearby public
 * locations and shared service tags. "Published" controls public visibility;
 * verificationStatus remains a separate badge/state and is never auto-upgraded.
 * This is a logical database relationship graph, NOT Bluetooth/Wi-Fi/LoRa mesh.
 */
export function buildMawkibNetwork(mawkibs, { maxDistanceMeters = 2500, minimumSharedServices = 1 } = {}) {
  if (!Array.isArray(mawkibs)) throw new TypeError("Mawkibs must be an array");
  if (!Number.isFinite(maxDistanceMeters) || maxDistanceMeters <= 0) throw new RangeError("maxDistanceMeters must be positive");
  if (!Number.isInteger(minimumSharedServices) || minimumSharedServices < 1) throw new RangeError("minimumSharedServices must be a positive integer");

  const nodes = mawkibs
    .filter((m) => (m.publicationStatus ?? m.status) === "published")
    .map((m) => {
      if (!m.id || !Number.isFinite(m.latitude) || !Number.isFinite(m.longitude)) {
        throw new TypeError("Published Mawkib requires a confirmed public location");
      }
      return {
        id: m.id,
        nameFa: m.nameFa ?? m.name ?? "",
        latitude: m.latitude,
        longitude: m.longitude,
        verificationStatus: m.verificationStatus ?? "pending",
        serviceTags: [...new Set((m.serviceTags ?? []).map(normalizedTag).filter(Boolean))]
      };
    });

  const edges = [];
  for (let i = 0; i < nodes.length; i++) {
    for (let j = i + 1; j < nodes.length; j++) {
      const a = nodes[i];
      const b = nodes[j];
      const distanceMeters = haversineDistanceMeters(a, b);
      if (distanceMeters > maxDistanceMeters) continue;
      const sharedServices = a.serviceTags.filter((tag) => b.serviceTags.includes(tag)).sort();
      if (sharedServices.length < minimumSharedServices) continue;
      const [from, to] = a.id < b.id ? [a.id, b.id] : [b.id, a.id];
      edges.push({ from, to, distanceMeters: Math.round(distanceMeters), sharedServices });
    }
  }
  edges.sort((a, b) => a.distanceMeters - b.distanceMeters || a.from.localeCompare(b.from));
  return { nodes, edges, kind: "logical-mawkib-directory-network" };
}

export function connectedMawkibClusters(network) {
  const adjacency = new Map(network.nodes.map((node) => [node.id, []]));
  for (const edge of network.edges) {
    adjacency.get(edge.from)?.push(edge.to);
    adjacency.get(edge.to)?.push(edge.from);
  }
  const visited = new Set();
  const result = [];
  for (const node of network.nodes) {
    if (visited.has(node.id)) continue;
    const stack = [node.id];
    const cluster = [];
    visited.add(node.id);
    while (stack.length) {
      const current = stack.pop();
      cluster.push(current);
      for (const next of adjacency.get(current) ?? []) {
        if (!visited.has(next)) {
          visited.add(next);
          stack.push(next);
        }
      }
    }
    result.push(cluster);
  }
  return result;
}
