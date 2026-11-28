import test from "node:test";
import assert from "node:assert/strict";
import { getArabicSurah, validateTranslationPair, createQuranReader } from "../quran-reader.js";

const arabicDataset = {
  edition: { id: "ara-quranuthmani", source: "https://tanzil.net", license: "CC-BY-3.0" },
  verses: [
    { sura: 1, aya: 1, text: "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ" },
    { sura: 1, aya: 2, text: "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ" },
    { sura: 2, aya: 1, text: "الٓمٓ" }
  ]
};

test("getArabicSurah keeps canonical Arabic verbatim and selects the requested chapter", () => {
  const chapter = getArabicSurah(arabicDataset, 1);
  assert.equal(chapter.id, 1);
  assert.equal(chapter.verses.length, 2);
  assert.equal(chapter.verses[0].text, arabicDataset.verses[0].text);
  assert.equal(chapter.verses[0].id, "1:1");
});

test("getArabicSurah rejects unknown chapter and malformed source", () => {
  assert.throws(() => getArabicSurah(arabicDataset, 115), RangeError);
  assert.throws(() => getArabicSurah({}, 1), TypeError);
});

test("Arabic and Persian chapters must have identical ordered verse IDs", () => {
  const arabic = { id: 1, verses: [{id:"1:1",text:"عربي"}] };
  const persian = { id: 1, verses: [{id:"1:1",text:"فارسی"}] };
  assert.equal(validateTranslationPair(arabic, persian, 1), true);
  assert.throws(() => validateTranslationPair(arabic, {id:1,verses:[{id:"1:2",text:"ترجمه"}]}, 1));
  assert.throws(() => validateTranslationPair(arabic, persian, 7));
});

test("reader downloads one translation chapter, validates it, and then serves it offline", async () => {
  const saved = new Map();
  const store = {
    getChapter: async (id) => saved.get(id),
    putChapter: async (record) => saved.set(record.id, record)
  };
  let fetchCount = 0;
  const fetchImpl = async (url) => {
    fetchCount += 1;
    assert.match(url, /translations\/persian-ih\/chapters\/1\.json$/);
    return {
      ok: true,
      json: async () => ({ id:1, verses:[
        {id:"1:1",text:"به نام خداوند بخشنده مهربان"},
        {id:"1:2",text:"ستایش مخصوص خداوند پروردگار جهانیان"}
      ] })
    };
  };
  const reader = createQuranReader({
    loadArabicDataset: async () => arabicDataset,
    fetchImpl,
    store,
    surahs: [{number:1,ayahCount:2}],
    expectedAyahCount: 3
  });
  const first = await reader.getSurah(1);
  assert.equal(first.origin, "downloaded");
  assert.equal(first.arabic.verses.length, 2);
  const second = await reader.getSurah(1);
  assert.equal(second.origin, "indexeddb");
  assert.equal(fetchCount, 1);
});

test("reader never stores a Persian chapter if Arabic/Persian verse ids disagree", async () => {
  const saved = new Map();
  const store = { getChapter: async () => undefined, putChapter: async (r) => saved.set(r.id,r) };
  const reader = createQuranReader({
    loadArabicDataset: async () => arabicDataset,
    fetchImpl: async () => ({ok:true,json:async()=>({id:1,verses:[{id:"1:2",text:"ترجمه نادرست"}]})}),
    store,
    surahs: [{number:1,ayahCount:2}],
    expectedAyahCount: 3
  });
  await assert.rejects(reader.getSurah(1));
  assert.equal(saved.size, 0);
});

test("reader reports network failure instead of pretending a chapter is offline-ready", async () => {
  const store = { getChapter: async () => undefined, putChapter: async () => { throw new Error("must not write"); } };
  const reader = createQuranReader({
    loadArabicDataset: async () => arabicDataset,
    fetchImpl: async () => ({ok:false,status:503}),
    store,
    surahs: [{number:1,ayahCount:2}],
    expectedAyahCount: 3
  });
  await assert.rejects(reader.getSurah(1), /ترجمه فارسی دریافت نشد/);
});
