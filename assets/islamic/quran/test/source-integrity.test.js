import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "..");

async function json(path) {
  return JSON.parse(await readFile(resolve(root, path), "utf8"));
}

test("Tanzil Quran snapshot contains 6,236 verses and no missing chapter", async () => {
  const [text, surahs, structure] = await Promise.all([
    json("arabic-uthmani.json"), json("surahs.json"), json("structure.json")
  ]);
  assert.equal(text.edition.source, "https://tanzil.net");
  assert.equal(text.edition.license, "CC-BY-3.0");
  assert.equal(text.verses.length, 6236);
  assert.equal(surahs.surahs.length, 114);
  assert.equal(structure.totals.surahs, 114);
  assert.equal(structure.totals.ayahs, 6236);
  for (let number = 1; number <= 114; number++) {
    assert.ok(surahs.surahs.some((surah) => surah.number === number), `missing surah ${number}`);
  }
});

test("all Arabic verse identifiers are unique and ordered by surah/ayah", async () => {
  const data = await json("arabic-uthmani.json");
  const seen = new Set();
  let previousSurah = 0, previousAyah = 0;
  for (const verse of data.verses) {
    const id = `${verse.sura}:${verse.aya}`;
    assert.ok(!seen.has(id), `duplicate verse ${id}`);
    assert.equal(typeof verse.text, "string");
    assert.ok(verse.text.length > 0, `empty verse ${id}`);
    assert.ok(verse.sura >= previousSurah, "surahs must be ordered");
    if (verse.sura === previousSurah) assert.ok(verse.aya > previousAyah, "ayahs must be ordered");
    if (verse.sura !== previousSurah) previousAyah = 0;
    previousSurah = verse.sura;
    previousAyah = verse.aya;
    seen.add(id);
  }
});
