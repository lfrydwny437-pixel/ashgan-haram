import test from "node:test";
import assert from "node:assert/strict";
import { haversineDistanceMeters, initialBearingDegrees, qiblaBearingDegrees, normalizePersianSearchText } from "../geo.js";
import { buildPedestrianGraph, shortestPedestrianPath } from "../routing.js";
import { normalizeSearchKey, searchServicePoints } from "../persian-search.js";
import { buildMawkibNetwork, connectedMawkibClusters } from "../mawkib-network.js";

test("geodesic distance test vector matches approximately", () => {
  const d = haversineDistanceMeters({latitude:0,longitude:0},{latitude:0,longitude:1});
  assert.ok(Math.abs(d - 111195) < 150);
});
test("bearing is measured clockwise from true north", () => {
  assert.ok(Math.abs(initialBearingDegrees({latitude:0,longitude:0},{latitude:1,longitude:0})) < 0.01);
  assert.ok(Math.abs(initialBearingDegrees({latitude:0,longitude:0},{latitude:0,longitude:1}) - 90) < 0.01);
});
test("Qibla bearing is a finite true-north bearing", () => {
  const angle = qiblaBearingDegrees({latitude:32.616,longitude:44.032});
  assert.ok(Number.isFinite(angle) && angle >= 0 && angle < 360);
});
test("search normalization does not throw on common Arabic/Persian variants", () => {
  assert.equal(normalizePersianSearchText("كربلاء ي"), "کربلاء ی");
  assert.equal(normalizeSearchKey("ي ك ١٢۳"), "ی ک ۱۲۳");
});
test("service search returns normalized matches", () => {
  const results = searchServicePoints([{id:"x",nameFa:"موکب آب‌رسانی",serviceTags:["آب"]}], "موکب اب");
  assert.equal(results[0].point.id, "x");
});
test("A* pedestrian route uses a real graph and reports no route when disconnected", () => {
  const graph = buildPedestrianGraph([
    {id:"a",latitude:0,longitude:0},{id:"b",latitude:0,longitude:0.001},
    {id:"c",latitude:0.001,longitude:0.001},{id:"z",latitude:2,longitude:2}
  ],[
    {from:"a",to:"b",distanceMeters:120},{from:"b",to:"c",distanceMeters:120},{from:"a",to:"c",distanceMeters:300}
  ]);
  assert.deepEqual(shortestPedestrianPath(graph,"a","c").nodeIds,["a","b","c"]);
  assert.equal(shortestPedestrianPath(graph,"a","z"),null);
});
test("Mawkib graph only contains verified published public records", () => {
  const rows=[
    {id:"a",nameFa:"آب",publicationStatus:"published",verificationStatus:"verified",latitude:32.6,longitude:44,serviceTags:["water"]},
    {id:"b",nameFa:"آب و غذا",publicationStatus:"published",verificationStatus:"pending",latitude:32.601,longitude:44,serviceTags:["water","food"]},
    {id:"c",nameFa:"نمونه",publicationStatus:"draft",verificationStatus:"pending",latitude:32.602,longitude:44,serviceTags:["water"]}
  ];
  const graph=buildMawkibNetwork(rows,{maxDistanceMeters:500});
  assert.deepEqual(graph.nodes.map(n=>n.id),["a","b"]);
  assert.equal(graph.nodes.find((n)=>n.id==="b").verificationStatus,"pending");
  assert.deepEqual(connectedMawkibClusters(graph),[["a","b"]]);
});
