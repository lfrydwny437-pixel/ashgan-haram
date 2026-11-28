import { haversineMeters, type GeoPoint } from "../geo/haversine";

export interface PublicMawkibForNetwork extends GeoPoint {
  id: string;
  name: string;
  publicationStatus: "draft" | "pending_review" | "published" | "rejected";
  verificationStatus: "pending" | "verified" | "rejected";
  serviceTags: readonly string[];
}

export interface MawkibNetworkEdge {
  sourceId: string;
  targetId: string;
  distanceMeters: number;
  sharedServices: string[];
}

export interface MawkibNetwork {
  nodes: Array<Pick<PublicMawkibForNetwork, "id" | "name" | "verificationStatus">>;
  edges: MawkibNetworkEdge[];
}

/**
 * Builds an informational network between published Mawkibs that share services
 * and are near each other. This is a database-backed relationship graph,
 * not Bluetooth/Wi-Fi mesh and not a live capacity/availability signal.
 */
export function buildMawkibNetwork(
  records: readonly PublicMawkibForNetwork[],
  maxDistanceMeters = 2_000,
): MawkibNetwork {
  if (!Number.isFinite(maxDistanceMeters) || maxDistanceMeters <= 0) {
    throw new RangeError("maxDistanceMeters must be a positive number");
  }

  const published = records.filter((record) => record.publicationStatus === "published");
  const nodes = published.map(({ id, name, verificationStatus }) => ({ id, name, verificationStatus }));
  const edges: MawkibNetworkEdge[] = [];

  for (let i = 0; i < published.length; i += 1) {
    const left = published[i]!;
    const leftServices = new Set(left.serviceTags.map((tag) => tag.trim().toLocaleLowerCase("fa")).filter(Boolean));

    for (let j = i + 1; j < published.length; j += 1) {
      const right = published[j]!;
      const distance = haversineMeters(left, right);
      if (distance > maxDistanceMeters) continue;

      const sharedServices = [...new Set(
        right.serviceTags
          .map((tag) => tag.trim().toLocaleLowerCase("fa"))
          .filter((tag) => tag && leftServices.has(tag)),
      )].sort();

      if (sharedServices.length === 0) continue;

      const [sourceId, targetId] = left.id < right.id ? [left.id, right.id] : [right.id, left.id];
      edges.push({
        sourceId,
        targetId,
        distanceMeters: Math.round(distance),
        sharedServices,
      });
    }
  }

  edges.sort((a, b) => a.distanceMeters - b.distanceMeters || a.sourceId.localeCompare(b.sourceId));
  return { nodes, edges };
}
